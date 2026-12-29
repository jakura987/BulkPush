package com.intellizon.bulkpush.transport.communication.impl

import android.bluetooth.BluetoothManager
import androidx.annotation.RequiresPermission
import com.intellizon.bulkpush.transport.communication.ISelfManager
import javax.inject.Inject

/**
 * Classname: SelfManager </p>

 * Created by Lenovo on 2024/8/23.
 */
class SelfManager @Inject constructor(
    private val bluetoothManager: BluetoothManager
) : ISelfManager {


    @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
    override fun getSelfName(): String {
        return bluetoothManager.adapter.name
    }
}
