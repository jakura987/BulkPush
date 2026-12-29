package com.intellizon.bulkpush.transport.communication.impl

import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanResult
import com.intellizon.bulkpush.transport.communication.ScanDataFactory
import com.uber.rxcentralble.ScanData
import com.uber.rxcentralble.core.scanners.LollipopScanData

/**
 * Classname: LollipopScanDataFactory </p>
 * Created by Lenovo on 2025/1/16.
 */
class LollipopScanDataFactory: ScanDataFactory {
    override fun create(device: BluetoothDevice): ScanData {
        val mockScanResult = ScanResult(
            device,
            null,
            0,
            System.nanoTime()
        )

        return LollipopScanData(
            mockScanResult,null
        )
    }
}
