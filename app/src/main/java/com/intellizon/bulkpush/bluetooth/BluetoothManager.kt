package com.intellizon.bulkpush.bluetooth

import android.annotation.SuppressLint
import android.content.Context
import com.intellizon.bulkpush.bean.PostTherapyResult
import com.intellizon.bulkpush.bean.TherapyDetailDto
import com.intellizon.bulkpush.communication.protocol.ICHospitalProtocol
import com.intellizon.bulkpush.transport.bt.BTModuleManager
import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.DeviceInfo
import com.intellizon.bulkpush.transport.communication.di.MTU_SIZE
import com.intellizon.bulkpush.transport.communication.di.ScanTimeOut
import com.intellizon.bulkpush.transport.communication.impl.PeripheralDevice
import com.intellizon.bulkpush.transport.communication.impl.communicator.SerialCommunicator
import com.uber.rxcentralble.Peripheral
import com.uber.rxcentralble.ScanData
import com.uber.rxcentralble.ScanMatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import io.reactivex.Observable
import io.reactivex.ObservableTransformer
import io.reactivex.Single
import javax.inject.Inject
import javax.inject.Singleton

/** 调用方取得蓝牙权限后使用。只创建选中的设备，不启动一代主机的自动配对服务。 */
@Singleton
class BluetoothManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bluetooth: BTModuleManager,
    private val factory: Peripheral.Factory,
    private val communicator: SerialCommunicator.Factory,
    @MTU_SIZE private val mtu: Int,
    @ScanTimeOut private val scanTimeout: Long
) {
    @SuppressLint("MissingPermission")
    fun scan(namePrefix: String): Observable<ScanData> {
        require(namePrefix.isNotBlank())
        val matcher = ScanMatcher {
            ObservableTransformer<ScanData, ScanData> { stream ->
                stream.filter { matchesDevicePrefix(it.bluetoothDevice.name, namePrefix) }
            }
        }
        return bluetooth.scan(matcher, scanTimeout) { true }
    }

    /** 同一 MAC 地址共享连接，避免重复创建 GATT 和应答队列。 */
    private val devices = mutableMapOf<String, Device>()

    @Synchronized
    @SuppressLint("MissingPermission")
    fun deviceFor(scan: ScanData): Device {
        val remote = scan.bluetoothDevice
        return devices.getOrPut(remote.address) {
            val info = DeviceInfo(remote.name ?: remote.address, remote.address, scan,
                factory.produce(remote, context), mtu)
            PeripheralDevice(
                deviceInfo = info,
                communicatorFactory = communicator,
                component = bluetooth.computeComponentIfAbsent(scan)
            )
        }
    }

    /** 每次开始批量任务前取快照，所有通信就绪的子机均入选。 */
    @Synchronized
    fun connectedDevices(): List<Device> = devices.values.filter { it.canCommunicate() }

    @Synchronized
    fun release(address: String) {
        val device = devices.remove(address) ?: return
        try {
            device.disconnect()
        } catch (_: SecurityException) {
            // 蓝牙权限可能已经由系统撤销。
        } finally {
            bluetooth.removeComponent(address)
        }
    }

    @Synchronized
    fun releaseAll() = devices.keys.toList().forEach(::release)

    fun saveTherapy(device: Device, dto: TherapyDetailDto): Single<PostTherapyResult> = Single.defer {
        check(device.canCommunicate()) { "子机尚未连接" }
        val protocol = checkNotNull(device.protocol().accept(ICHospitalProtocol.Visitor)) {
            "子机协议不匹配"
        }
        protocol.saveTherapy(dto)
    }
}

internal fun matchesDevicePrefix(name: String?, prefix: String): Boolean =
    name?.startsWith(prefix, ignoreCase = true) == true
