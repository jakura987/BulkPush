package com.intellizon.bulkpush

import android.bluetooth.BluetoothManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.intellizon.bulkpush.bluetooth.ForceWriteWithoutResponseCorePeripheral
import com.intellizon.bulkpush.transport.bt.di.IPeripheralConnectionComponent
import com.intellizon.bulkpush.transport.communication.AbsDeviceCommunicator
import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.DeviceInfo
import com.intellizon.bulkpush.transport.communication.impl.PeripheralDevice
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PeripheralDisconnectTest {
    @Test fun idleRemoteDisconnectDoesNotCreateCommunicatorAfterRelease() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val address = "02:00:00:00:00:01"
        val remote = context.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(address)
        var disconnects = 0
        val peripheral = object : ForceWriteWithoutResponseCorePeripheral(remote, context) {
            override fun disconnect() { disconnects++ }
        }
        val factory = object : AbsDeviceCommunicator.Factory() {
            override fun create(device: Device): AbsDeviceCommunicator =
                error("no such component: $address")
        }
        val device = PeripheralDevice(
            DeviceInfo("test", address, remote, peripheral, 23),
            communicatorFactory = factory,
            component = object : IPeripheralConnectionComponent {}
        )
        device.updateStatus { it.connected = true }
        // 模拟主线程收到断开状态时立即再次调用 release 中的 disconnect。
        val subscription = device.status().connectedState().filter { !it }.subscribe { device.disconnect() }
        try {
            device.disconnect()
            device.disconnect()
            assertFalse(device.canCommunicate())
            assertEquals(1, disconnects)
            assertEquals("子机尚未连接或已断开", runCatching { device.communicator() }.exceptionOrNull()?.message)
        } finally {
            subscription.dispose()
        }
    }
}
