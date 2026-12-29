package com.intellizon.bulkpush.bluetooth

import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.error.OnConnectionError
import javax.inject.Inject
import timber.log.Timber

class OnDeviceConnectionErrorHandler @Inject constructor() : OnConnectionError {
    override fun onError(device: Device, error: Throwable) {
        Timber.w(error, "子机连接失败")
    }
}
