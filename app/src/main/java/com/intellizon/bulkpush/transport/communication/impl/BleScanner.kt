package com.intellizon.bulkpush.transport.communication.impl

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import com.jakewharton.rxrelay2.BehaviorRelay
import com.jakewharton.rxrelay2.PublishRelay
import com.uber.rxcentralble.ConnectionError
import com.uber.rxcentralble.ParsedAdvertisement
import com.uber.rxcentralble.RxCentralLogger
import com.uber.rxcentralble.ScanData
import com.uber.rxcentralble.Scanner
import com.uber.rxcentralble.core.CoreParsedAdvertisement
import com.uber.rxcentralble.core.scanners.LollipopScanData
import io.reactivex.Observable
import io.reactivex.disposables.Disposable
import io.reactivex.subjects.CompletableSubject
import java.util.ArrayDeque
import java.util.Queue
import java.util.concurrent.TimeUnit

/**
 * Classname: BleScanner </p>
 * Description: TODO </p>
 * Created by Lenovo on 2025/1/23.
 */
class BleScanner @JvmOverloads constructor(
    private val parsedAdDataFactory: ParsedAdvertisement.Factory = CoreParsedAdvertisement.Factory(),
    maxScanDurationMs: Long = ANDROID_7_MAX_SCAN_DURATION_MS,
    pauseIntervalMs: Long = PAUSE_INTERVAL_MS
) :
    Scanner {
    private val scanCallback: ScanCallback
    private val scanModeMap: MutableMap<Long, Int> = HashMap()
    private val maxScanDurationMs: Long
    private val pauseIntervalMs: Long
    private val scanTimestamps: Queue<Long?> = ArrayDeque(5)
    private val scanModeRelay = BehaviorRelay.createDefault(ScanSettings.SCAN_MODE_OPPORTUNISTIC)
    private val scanDataRelay = PublishRelay.create<ScanData>()
    private val sharedScanData: Observable<ScanData>

    private val syncRoot = Any()

    private var errorSubject: CompletableSubject

    init {
        this.scanCallback = getScanCallback()
        this.maxScanDurationMs = maxScanDurationMs
        this.pauseIntervalMs = pauseIntervalMs

        this.errorSubject = CompletableSubject.create()
        this.sharedScanData = scanModeRelay
            .switchMap { nextScanMode: Int ->
                Observable.fromCallable { this.calculateDelay() }
                    .switchMap { delay: Long? ->
                        Observable.timer(
                            delay!!, TimeUnit.MILLISECONDS
                        )
                    }
                    .map { proceed: Long? -> nextScanMode }
            }
            .distinctUntilChanged()
            .switchMap { nextScanMode: Int ->
                Observable.concat( // Start a (potentially delayed) throttled scan.
                    throttledScan(scanDataRelay, nextScanMode),  // Repeat pause followed by throttle scan.
                    intervalScan(scanDataRelay, nextScanMode)
                )
            }
            .doFinally { this.cleanup() }
            .share()
    }

    override fun scan(): Observable<ScanData> {
        return scan(Scanner.DEFAULT_SCAN_MODE)
    }

    override fun scan(scanMode: Int): Observable<ScanData> {
        val timestamp = System.currentTimeMillis()

        return Observable.merge(sharedScanData, getErrorSubject().toObservable())
            .doOnSubscribe { d: Disposable? ->
                checkForFasterScanMode(
                    timestamp,
                    scanMode
                )
            }
            .doFinally { checkForSlowerScanMode(timestamp) }
    }

    // On Android 7, scans that go longer than 30 minutes are converted to opportunistic scans.
    // Work around this by ensuring a scan operation has a max duration of 29 minutes.
    private fun throttledScan(scanData: Observable<ScanData>, scanMode: Int): Observable<ScanData> {
        return scanData
            .takeUntil(Observable.timer(maxScanDurationMs, TimeUnit.MILLISECONDS))
            .doOnSubscribe { d: Disposable? ->
                startScan(
                    scanMode
                )
            }
            .doFinally {
                scanTimestamps.add(System.currentTimeMillis())
                stopScan()
            }
    }

    private fun intervalScan(scanData: Observable<ScanData>, scanMode: Int): Observable<ScanData> {
        val totalInterval = maxScanDurationMs + pauseIntervalMs
        return Observable.interval(0, totalInterval, TimeUnit.MILLISECONDS) // paused
            .switchMap { t1: Long? ->
                Observable.timer(
                    pauseIntervalMs,
                    TimeUnit.MILLISECONDS
                )
            } // scanning
            .switchMap { t2: Long? ->
                throttledScan(
                    scanData,
                    scanMode
                )
            }
    }

    @SuppressLint("MissingPermission")
    private fun startScan(scanMode: Int) {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter != null && adapter.isEnabled) {
            // Add a dummy filter to avoid Android 8.1+ enforcement of filters during background isScanning.
            val filters: MutableList<ScanFilter> = ArrayList()
            val scanFilterBuilder = ScanFilter.Builder()
            filters.add(scanFilterBuilder.build())

            val settingsBuilder = ScanSettings.Builder()
            settingsBuilder.setScanMode(scanMode)

            val bleScanner = adapter.bluetoothLeScanner
            if (bleScanner != null) {
                bleScanner.startScan(filters, settingsBuilder.build(), scanCallback)
            } else {
                if (RxCentralLogger.isError()) {
                    RxCentralLogger.error("startScan - BluetoothLeScanner is null!")
                }

                getErrorSubject().onError(ConnectionError(ConnectionError.Code.SCAN_FAILED))
            }
        } else {
            if (RxCentralLogger.isError()) {
                if (adapter == null) {
                    RxCentralLogger.error("startScan - Default Bluetooth Adapter is null!")
                } else {
                    RxCentralLogger.error("startScan - Bluetooth Adapter is disabled.")
                }
            }

            getErrorSubject().onError(ConnectionError(ConnectionError.Code.SCAN_FAILED))
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        try {
            val adapter = BluetoothAdapter.getDefaultAdapter()
            if (adapter != null && adapter.isEnabled) {
                val bleScanner = adapter.bluetoothLeScanner
                if (bleScanner != null) {
                    RxCentralLogger.debug("call stopScan ${hashCode()}")
                    bleScanner.stopScan(scanCallback)
                } else if (RxCentralLogger.isError()) {
                    RxCentralLogger.error("stopScan - BluetoothLeScanner is null!")
                }
            } else if (RxCentralLogger.isError()) {
                if (adapter == null) {
                    RxCentralLogger.error("stopScan - Default Bluetooth Adapter is null!")
                } else {
                    RxCentralLogger.error("stopScan - Bluetooth Adapter is disabled.")
                }
            }
        } catch (e:Exception) {
            RxCentralLogger.error("stopScan - ${e.message}")
        }
    }

    private fun calculateDelay(): Long {
        val currentTime = System.currentTimeMillis()

        // Remove all timestamps from the queue that are outside the 30 second scan window.
        while ((scanTimestamps.peek() != null)
            && (currentTime - scanTimestamps.peek()!! > SCAN_WINDOW_MS)
        ) {
            scanTimestamps.remove()
        }

        // If we have 4 timestamps inside the 30 second scan window, return a delay such that
        // the the next scan would occur outisde that 30 second window.
        return if (scanTimestamps.size == 4) {
            SCAN_WINDOW_MS - (currentTime - scanTimestamps.peek()!!)
        } else {
            0
        }
    }

    private fun getErrorSubject(): CompletableSubject {
        synchronized(syncRoot) {
            if (errorSubject.hasThrowable()) {
                errorSubject = CompletableSubject.create()
            }
            return errorSubject
        }
    }

    private fun cleanup() {
        scanModeRelay.accept(ScanSettings.SCAN_MODE_OPPORTUNISTIC)
        scanModeMap.clear()
    }

    private fun checkForFasterScanMode(timestamp: Long, scanMode: Int) {
        if (scanModeRelay.value!! < scanMode) {
            scanModeMap[timestamp] = scanMode
            scanModeRelay.accept(scanMode)
        }
    }

    private fun checkForSlowerScanMode(timestamp: Long) {
        if (scanModeMap.containsKey(timestamp)) {
            scanModeMap.remove(timestamp)
            var fastestLatency = -1
            for (latency in scanModeMap.values) {
                if (latency > fastestLatency) {
                    fastestLatency = latency
                }
            }

            if (scanModeRelay.value!! > fastestLatency) {
                scanModeRelay.accept(fastestLatency)
            }
        }
    }

    private fun getScanCallback(): ScanCallback {
        return object : ScanCallback() {
            override fun onScanResult(callbackType: Int, scanResult: ScanResult) {
                if (RxCentralLogger.isDebug()) {
                    RxCentralLogger.debug(
                        "onScanResult - BD_ADDR: " + scanResult.device.address
                                + " | RSSI: " + scanResult.rssi
                    )
                }

                handleScanData(scanResult)
            }

            override fun onScanFailed(errorCode: Int) {
                if (RxCentralLogger.isError()) {
                    RxCentralLogger.error("onScanFailed - Error Code: $errorCode")
                }

                getErrorSubject().onError(ConnectionError(ConnectionError.Code.SCAN_FAILED))
            }

            override fun onBatchScanResults(results: List<ScanResult>) {
                for (scanResult in results) {
                    if (RxCentralLogger.isDebug()) {
                        RxCentralLogger.debug(
                            "onBatchScanResults - BD_ADDR: "
                                    + scanResult.device.address + " | RSSI: " + scanResult.rssi
                        )
                    }

                    handleScanData(scanResult)
                }
            }

            private fun handleScanData(scanResult: ScanResult) {
                var parsedAdvertisement: ParsedAdvertisement? = null
                if (scanResult.scanRecord != null) {
                    parsedAdvertisement = parsedAdDataFactory.produce(scanResult.scanRecord!!.bytes)
                }

                val scanData: ScanData = LollipopScanData(scanResult, parsedAdvertisement)
                scanDataRelay.accept(scanData)
            }
        }
    }

    companion object {
        const val ANDROID_7_MAX_SCAN_DURATION_MS: Long = (29 * 60 * 1000 // 29 minutes
                ).toLong()
        const val PAUSE_INTERVAL_MS: Long = (10 * 1000 // 10 seconds
                ).toLong()
        const val SCAN_WINDOW_MS: Long = (30 * 1000 // 30 seconds
                ).toLong()
    }
}
