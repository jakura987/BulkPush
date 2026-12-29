package com.intellizon.bulkpush.transport.communication

import android.bluetooth.BluetoothDevice
import com.uber.rxcentralble.ScanData

/**
 * Classname: ScanDataFactory </p>
 * Description: TODO </p>
 * Created by Lenovo on 2025/1/16.
 */
interface ScanDataFactory {
    fun create(device: BluetoothDevice): ScanData
}
