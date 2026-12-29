package com.intellizon.bulkpush.transport.bt

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import com.uber.rxcentralble.ScanData
import dagger.hilt.android.qualifiers.ApplicationContext

/**
 * Classname: BluetoothNames </p>

 * Created by Leobert on 2024/8/9.
 */
data class BluetoothNames(
    val scanRecordName: String,
    val deviceName: String,
    val adDataName: String
) {

}

data class BtName(val deviceName: String) {

    fun buildTag(prefix:String): String {
        return "$prefix - $deviceName"
    }
    override fun toString(): String {
        return deviceName
    }
}

@SuppressLint("MissingPermission")
fun ScanData.bluetoothNames(@ApplicationContext context: Context): BluetoothNames {
    return BluetoothNames(
        this.scanResult?.scanRecord?.deviceName ?: "",
        if (context.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            this.bluetoothDevice?.name ?: ""
        } else {
            ""
        },
        this.parsedAdvertisement?.name ?: ""
    )
}

private fun Context.hasPermission(permission: String): Boolean {
    return ActivityCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}
