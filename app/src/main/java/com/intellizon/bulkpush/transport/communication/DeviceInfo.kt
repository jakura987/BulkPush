package com.intellizon.bulkpush.transport.communication

import android.bluetooth.BluetoothDevice
import com.uber.rxcentralble.Peripheral
import com.uber.rxcentralble.ScanData

/**
 * Classname: DeviceInfo </p>
 * Created by Lenovo on 2024/8/23.
 */
data class DeviceInfo constructor(
    val name: String,
    val address: String,
    val device: BluetoothDevice,
    val peripheral: Peripheral,
    val mtuRequest: Int
) {
    constructor(
        name: String,
        address: String,
        scanData: ScanData,
        peripheral: Peripheral,
        mtuRequest: Int
    ) : this(name, address, scanData.bluetoothDevice, peripheral, mtuRequest)
}
