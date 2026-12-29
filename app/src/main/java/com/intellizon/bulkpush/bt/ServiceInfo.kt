package com.intellizon.bulkpush.bt

import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Classname: ServiceInfo </p>
 * Description: TODO </p>
 * Created by Lenovo on 2024/12/17.
 */
@Singleton
class ServiceInfo @Inject constructor() {
    var serviceUUID: UUID = UUID.fromString("8653000A-43E6-47B7-9CB0-5FC21D4AE340")

    var customWriteUuid: UUID = UUID.fromString("8653000C-43E6-47B7-9CB0-5FC21D4AE340")

    var customListenUuid: UUID = UUID.fromString("8653000B-43E6-47B7-9CB0-5FC21D4AE340")
}
