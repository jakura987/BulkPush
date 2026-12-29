package com.intellizon.bulkpush.bluetooth

import com.intellizon.bulkpush.transport.communication.impl.BleScanner
import com.uber.rxcentralble.Scanner
import com.uber.rxcentralble.core.CoreParsedAdvertisement
import com.uber.rxcentralble.core.scanners.ThrottledLollipopScanner

/**
 * Classname: AppBtScannerFactory </p>

 * Created by Lenovo on 2024/10/28.
 */
class AppBtScannerFactory constructor(
    private val scanner: BleScanner
) : Scanner.Factory {
    override fun produce(): Scanner = scanner
}
