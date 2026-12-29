package com.intellizon.bulkpush.transport.communication.error

import com.intellizon.bulkpush.transport.communication.Device

/**
 * Classname: OnConnectionError </p>
 *
 * Description: the callback interface for client to handle connection error.
 *
 * Created by Lenovo on 2024/10/28.
 */
interface OnConnectionError {
    fun onError(device: Device, error: Throwable)
}
