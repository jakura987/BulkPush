package com.intellizon.bulkpush.transport.communication.impl

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import androidx.annotation.RequiresPermission
import com.intellizon.bulkpush.transport.bt.BTModuleManager
import com.intellizon.bulkpush.transport.bt.ConnectionHolder
import com.intellizon.bulkpush.transport.communication.AbsDeviceCommunicator
import com.intellizon.bulkpush.transport.communication.AssociatedDeviceList
import com.intellizon.bulkpush.transport.communication.Debuggable
import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.DeviceInfo
import com.intellizon.bulkpush.transport.communication.IDevicesManager
import com.intellizon.bulkpush.transport.communication.ScanDataFactory
import com.intellizon.bulkpush.transport.communication.di.MTU_SIZE
import com.intellizon.bulkpush.transport.communication.di.PERIPHERAL_REST_TIME
import com.intellizon.bulkpush.transport.communication.di.ScanRestTime
import com.intellizon.bulkpush.transport.communication.di.ScanTimeOut
import com.uber.rxcentralble.Peripheral
import com.uber.rxcentralble.ScanData
import dagger.hilt.android.qualifiers.ApplicationContext
import io.reactivex.Observable
import io.reactivex.disposables.Disposable
import io.reactivex.observers.DisposableObserver
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Named

/**
 * Classname: DevicesManager </p>

 * Created by Lenovo on 2024/8/21.
 */
class DevicesManager @Inject constructor(
    private val btModuleManager: BTModuleManager,

    @Named("root")
    private val communicatorFactory: AbsDeviceCommunicator.Factory,

    private val allDeviceList: AssociatedDeviceList,

    @ScanTimeOut
    private val scanTimeoutMs: Long,

    @ScanRestTime
    private val scanRestTime: Long,

    private val peripheralFactory: Peripheral.Factory,

    @ApplicationContext private val context: Context,

    @PERIPHERAL_REST_TIME
    private val peripheralRestTimeMs: Long,

    @MTU_SIZE
    private val mtu: Int,

    private val scanDataFactory: ScanDataFactory,
) : IDevicesManager {

    companion object {
        const val TAG = "DevicesManager"
    }

    private val lock: Any = Any()

    private var terminated = false

    private val disposeHolder: ConnectionHolder = ConnectionHolder()
    private var supervisor: Disposable? = null
    private var looper: Disposable? = null


    @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
    override fun startManager() {
        synchronized(lock) {
            terminated = false
        }

        scanAllThenEnsureLooper()

        supervisor = createSupervisor().subscribe { t ->
            if (!terminated && allDeviceList.notCompleted()) {
                Timber.tag(TAG).d("supervisor: not all device connected, start scan again")
                scanAllThenEnsureLooper()
            } else {
                Timber.tag(TAG).v("supervisor: loop triggered but ignore, terminated:${terminated} deviceFull:${allDeviceList.notCompleted()}")
            }
        }

//        supervisor = createSupervisor()
//            .subscribe(object : Consumer<Int> {
//                @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
//                override fun accept(t: Int?) {
//                    if (!terminated && allDeviceList.notCompleted()) {
//                        Timber.tag(TAG).d("supervisor: not all device connected, start scan again")
//                        scanAllThenEnsureLooper()
//                        supervisor = createSupervisor().subscribe(
//                            this, createErrorHandler()
//                        )
//                    }
//                }
//            }, createErrorHandler())

    }

    private fun createErrorHandler(): (Throwable) -> Unit = {
        Timber.tag(TAG).e(it, "startConnectAll supervisor error: ${it.message}")
    }

    //TODO：风险：部分设备30s内连续发起5次扫描会导致扫描不可用
    private fun createSupervisor(): Observable<Long> {
        return Observable.interval(
            scanTimeoutMs + scanRestTime,
            scanTimeoutMs + scanRestTime,
            TimeUnit.MILLISECONDS,
            Schedulers.computation()
        )
            .observeOn(Schedulers.io())
            .retryWhen { errors ->
                errors
                    .takeWhile { !terminated }
                    .flatMap { error ->
                        Timber.e("Supervisor error: ${error.message}. Retrying in ${scanRestTime}ms")
                        Observable.timer(scanRestTime, TimeUnit.MILLISECONDS)
                    }
            }
    }

    override fun terminate() {
        terminated = true
        looper?.dispose()
        supervisor?.dispose()
        disposeHolder.clear()
        allDeviceList.allDevices().forEach {
            it.disconnect()
            allDeviceList.remove(it)
            btModuleManager.removeComponent(it.address())
        }
    }

    override fun fetchDevice(strategy: Comparator<Device>): Device? {
        return allDeviceList.provide(strategy)
    }

    override fun fetchDevice(strategy: (Collection<Device>) -> Device?): Device? {
        val devices = allDeviceList.allDevices()
        Timber.d("all devices info: ${devices.joinToString { "${it.name()}, ${it.address()}, power:${it.powerAfter(0)}, connected: ${it.status().connected}\r\n" }}")
        return strategy(devices)
    }


    @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
    private fun scanAllThenEnsureLooper() {
        Timber.tag(TAG).d("start scanAllThenConnect")
        disposeHolder.clear()
        btModuleManager.scan(allDeviceList.scanMatcher(), scanTimeoutMs) {
            allDeviceList.notCompleted()
        }.mergeWith(notConnectedBoundedDevices())
            .distinct { it.bluetoothDevice.address }
            .takeWhile { allDeviceList.notCompleted() }
            .subscribeOn(Schedulers.io())
            .observeOn(Schedulers.io())
            .subscribe(object : DisposableObserver<ScanData>() {

                override fun onStart() {
                    deleteDirtyDevice()
                    super.onStart()
                    disposeHolder.add(this)
                }

                @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
                override fun onNext(it: ScanData) {
                    Timber.tag(TAG).d("scanned: $it , ${it.bluetoothDevice.address} ${it.bluetoothDevice.name}")
                    if (allDeviceList.contains(it.bluetoothDevice.name)) {
                        Timber.tag(TAG).v("already in device pool, ignore create&feed")
                    } else {
                        allDeviceList.feed(createDevice(it))
                        //立即启动连接
                        startLooper()
                    }
                }

                override fun onError(e: Throwable) {
                    Timber.tag(TAG).e(e, "scanned error: $e")
                    startLooper()
                    if (!isDisposed) {
                        dispose()
                    }
                }

                override fun onComplete() {
                    Timber.tag(TAG).d("scan completed")
                    startLooper()
                    if (!isDisposed) {
                        dispose()
                    }
                }

            })
    }

    @SuppressLint("MissingPermission")
    private fun notConnectedBoundedDevices(): Observable<ScanData> {
        return Observable.create { emitter ->
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager

            val connectedMacs = manager.getConnectedDevices(BluetoothProfile.GATT)?.map { it.address }?.toSet() ?: emptySet()
            val bounded = manager.adapter.bondedDevices ?: emptyList<BluetoothDevice>()
            val targets = bounded.filter { !connectedMacs.contains(it.address) }
                .filter(allDeviceList.deviceMatcher())

            targets.forEach {
                emitter.onNext(scanDataFactory.create(it))
            }
            emitter.onComplete()
        }
    }

    @SuppressLint("MissingPermission")
    private fun deleteDirtyDevice() {
        try {
            val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return
            bluetoothManager.getConnectedDevices(BluetoothProfile.GATT).filter {
                allDeviceList.filterTargetButNotInList(it)
            }.forEach {
                try {
                    Timber.d("dirty device: ${it.name}")
                    // 这种方式，不一定能断开，实测小米pad获得的clientIf是0，并不能真正操作,使用回调尝试之
                    // it.connectGatt(context, false, object : BluetoothGattCallback() {})?.disconnect()
                    it.connectGatt(context, false, object : BluetoothGattCallback() {
                        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
                            super.onConnectionStateChange(gatt, status, newState)
                            Timber.d("dirty device: ${it.name}, newState $newState, -- 0-disconnected、2-connected")
                            if (newState == BluetoothProfile.STATE_CONNECTED) {
                                gatt?.disconnect()
                                gatt?.close()
                            }
                        }
                    })
                } catch (e: Exception) {
                    Timber.v(e, "exception on deleteDirtyDevice item")
                }
            }
        } catch (e: Exception) {
            Timber.v(e, "exception on deleteDirtyDevice")
        }
    }

    private fun startLooper() {
        if (terminated) {
            Timber.tag(TAG).d("terminated, wont start looper")
            looper?.dispose()
            looper = null
            return
        }

        if (looper != null) {
            Timber.tag(TAG).v("looper already started ignore")
            return
        }

        looper = Observable.interval(peripheralRestTimeMs, TimeUnit.MILLISECONDS)
            .subscribeOn(Schedulers.io())
            .observeOn(Schedulers.io())
            .subscribe(
                /* onNext = */ { _ ->
//                    connectNextDevice(i)
                    connectAllNotConnected()
                },
                /* onError = */ {
                    Timber.tag(TAG).e(it, "loop error: ${it.message}")
                    looper = null
                    startLooper()
                },
                /* onComplete = */{
                    looper = null
                    startLooper()
                }
            )
    }


    private fun connectAllNotConnected() {
        Timber.tag(TAG).v("trigger connect all")
        allDeviceList.filterDevices { !it.status().connected }.forEach {
            connectDevice(it)
        }
    }

    /**
     * used in lopper, to trigger connect
     * */
    @Deprecated("since 1.0.4.8, 不再采用串联式连接")
    private fun connectNextDevice(i: Long? = null) {
        val device = allDeviceList.nextDeviceInQueue()
        if (i == null) {
            Timber.tag(TAG).v("connectNextDevice not in loop, device: ${device?.name()}")
        } else {
            Timber.tag(TAG).v("loop: $i, device: ${device?.name()}")
        }
        device?.let {
            connectDevice(it)
        }
    }

    @Deprecated("since 1.0.4.8, 不再采用串联式连接")
    private fun connectNextDevice2(beforeMac: String) {
        val d = allDeviceList.currentHeadInQueue()
        if (d?.address() == beforeMac) {
            Timber.tag(TAG).v("connectNextDevice not in loop,but address is the same, ignore fast connect")
            return
        }
        val device = allDeviceList.nextDeviceInQueue()

        if (Debuggable.logLooperInfo) {
            Timber.tag(TAG).v("connectNextDevice not in loop, device: ${device?.name()}")
        }

        device?.let {
            connectDevice(it)
        }
    }

    private fun connectDevice(device: Device) {
        if (allDeviceList.contains(device.name())) {
            device.connect()
        } else {
            Timber.tag(TAG).v("device not in list, ignore connect and remove: ${device.name()}")
            allDeviceList.remove(device)
            btModuleManager.removeComponent(device.address())
        }
    }

    @SuppressLint("CheckResult")
    @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
    private fun createDevice(scanData: ScanData): PeripheralDevice {
        Timber.tag(TAG).v("create device for: ${scanData.bluetoothDevice.name} ${scanData.bluetoothDevice.address}")
        return PeripheralDevice(
            deviceInfo = DeviceInfo(
                name = scanData.bluetoothDevice.name, address = scanData.bluetoothDevice.address, scanData = scanData,
                peripheral = peripheralFactory.produce(scanData.bluetoothDevice, context),
                mtuRequest = mtu
            ),
            communicatorFactory = communicatorFactory,
            component = btModuleManager.computeComponentIfAbsent(scanData),
            onCommunicateReady = {
//                Observable.just(1).delay(500, TimeUnit.MILLISECONDS)
//                    .map {
//                        it.apply {
//                            connectNextDevice2(scanData.bluetoothDevice.address)
//                        }
//                    }
//                    .subscribeOn(Schedulers.io())
//                    .observeOn(Schedulers.io())
//                    .subscribe({}, {}, {})
            },
            onDisconnected = { device ->
                Observable.just(device)
                    .map {
                        allDeviceList.remove(it)
                        //lifecycle management
                        btModuleManager.removeComponent(it.address())
                    }
                    .subscribeOn(Schedulers.io())
                    .observeOn(Schedulers.io())
                    .subscribe({}, {}, {})
            }
        )
    }
}
