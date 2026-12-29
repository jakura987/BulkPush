package com.intellizon.bulkpush.transport.bt

import android.annotation.SuppressLint
import com.intellizon.bulkpush.transport.bt.di.IPeripheralConnectionComponent
import com.intellizon.bulkpush.transport.communication.DeviceInfo
import com.intellizon.bulkpush.transport.communication.di.MTU_SIZE
import com.uber.rxcentralble.BluetoothDetector
import com.uber.rxcentralble.ConnectionError
import com.uber.rxcentralble.ConnectionManager
import com.uber.rxcentralble.Irrelevant
import com.uber.rxcentralble.ScanData
import com.uber.rxcentralble.ScanMatcher
import com.uber.rxcentralble.Scanner
import dagger.hilt.EntryPoints
import io.reactivex.Observable
import io.reactivex.ObservableTransformer
import io.reactivex.functions.Predicate
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Classname: BTModuleManager </p>
 * Created by Leobert on 2024/8/9.
 */
//@Singleton
@Singleton
class BTModuleManager @Inject constructor(
    private val detector: BluetoothDetector,
    private val scanner: Scanner,
    private val connectionComponentBuilder: IPeripheralConnectionComponent.Builder,
    @MTU_SIZE private val mtuSize: Int
) {

    companion object {
        const val TAG = "BTModuleManager"

        private inline fun <reified T> Any.entryPoint(): T {
            return EntryPoints.get(this, T::class.java)
        }
    }

    /**
     * key:bluetooth address
     * */
    private val connectionComponentSupplier: MutableMap<String, IPeripheralConnectionComponent> = java.util.concurrent.ConcurrentHashMap()


    private fun btEnabledWatcher(): Observable<Boolean> {
        return detector.enabled()
            .distinctUntilChanged()
            .filter { enabled -> enabled }
    }

    fun scan(scanMatcher: ScanMatcher, scanTimeoutMs: Long, predicate: Predicate<ScanData>): Observable<ScanData> {
        return btEnabledWatcher()
            .compose(scan(scanner, scanMatcher, scanTimeoutMs, predicate))
    }

    private fun scan(
        scanner: Scanner,
        scanMatcher: ScanMatcher,
        scanTimeoutMs: Long,
        predicate: Predicate<ScanData>
    ): ObservableTransformer<Boolean, ScanData> {
        return ObservableTransformer<Boolean, ScanData> { bluetoothEnabled: Observable<Boolean> ->
            bluetoothEnabled
                .switchMap { scanner.scan() }
                .compose(scanMatcher.match())
                .distinct { it.bluetoothDevice.address }
                .takeWhile(predicate)
                .take(scanTimeoutMs, TimeUnit.MILLISECONDS, Schedulers.computation())

        }
    }

    fun connect(scanData: ScanData) {
        val componentEntry = connectionComponentSupplier.computeIfAbsent(scanData.bluetoothDevice.address) {
            connectionComponentBuilder.feedScanData(scanData)
                .feedConnectionHolder(ConnectionHolder())
                .build()
        }.entryPoint<IPeripheralConnectionComponent.IEntryPoint>()

        val connection = componentEntry.getConnectionManager()
            .connect(scanData.bluetoothDevice, ConnectionManager.DEFAULT_CONNECTION_TIMEOUT)
            .retryWhen { errors ->

                errors.concatMap { error ->
                    if (error is ConnectionError) {
                        return@concatMap Observable.just(Irrelevant.INSTANCE)
                    }
                    return@concatMap Observable.error(error)
                }
            }.subscribe({ peripheral ->
                componentEntry.getPeripheralManager().setPeripheral(peripheral)


            }, { error ->
                Timber.tag(TAG).e("connect error $error")

                componentEntry.getConnectionHolder().clear()
            })

        componentEntry.getConnectionHolder().add(connection)

    }

    @SuppressLint("MissingPermission")
    fun connectTransformer(): ObservableTransformer<ScanData, DeviceInfo> {

        return ObservableTransformer<ScanData, DeviceInfo> { scanDataFlow: Observable<ScanData> ->
            scanDataFlow.concatMap { scanData: ScanData ->

                Timber.tag(TAG).d("start connect $scanData")

                val componentEntry = computeComponentIfAbsent(scanData).entryPoint<IPeripheralConnectionComponent.IEntryPoint>()

                componentEntry.getConnectionManager()
                    .connect(scanData.bluetoothDevice, ConnectionManager.DEFAULT_CONNECTION_TIMEOUT)
                    .retryWhen { errors ->
                        errors.concatMap { error ->
                            Timber.tag(TAG).e("connect error ${scanData.bluetoothDevice.name} ${error.message}")
                            // retry when it's a ConnectionError instance
                            if (error is ConnectionError) {
                                Observable.just(Irrelevant.INSTANCE)
                            } else {
                                Observable.error(error)
                            }
                        }
                    }.concatMap {
                        componentEntry.getPeripheralManager().setPeripheral(it)
                        Observable.just(DeviceInfo(scanData.bluetoothDevice.name, scanData.bluetoothDevice.address, scanData, it, mtuSize))
                    }
            }
        }
    }

    fun computeComponentIfAbsent(scanData: ScanData): IPeripheralConnectionComponent {
        return connectionComponentSupplier.computeIfAbsent(scanData.bluetoothDevice.address) {
            connectionComponentBuilder.feedScanData(scanData)
                .feedConnectionHolder(ConnectionHolder())
                .build()
        }
    }


    @Throws(IllegalArgumentException::class)
    fun fetchComponent(key: String): IPeripheralConnectionComponent {
        return connectionComponentSupplier[key] ?: throw IllegalArgumentException("no such component: $key")
    }

    fun removeComponent(key: String) {
        val component = connectionComponentSupplier.remove(key)
        component?.entryPoint<IPeripheralConnectionComponent.IEntryPoint>()?.getConnectionHolder()?.clear()
    }
}
