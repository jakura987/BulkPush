package com.intellizon.bulkpush.transport.communication.impl

import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.ICommunicationManager
import com.intellizon.bulkpush.transport.communication.IDevicesManager
import com.intellizon.bulkpush.transport.communication.ISelfManager
import javax.inject.Inject

/**
 * Classname: CommunicationManager </p>
 * Description: the implementation for upper-business-layer to enter communication, e.g. XXXXUserCases </p>
 *
 * Created by Lenovo on 2024/8/21.
 */
class CommunicationManager @Inject constructor(
    val selfManager: ISelfManager,
    private val devicesManager: IDevicesManager
) : ICommunicationManager {

    override fun start() {
        devicesManager.startManager()
    }

    override fun terminate() {
        devicesManager.terminate()
    }

    override fun fetchDevice(strategy: Comparator<Device>): Device? {
        return devicesManager.fetchDevice(strategy)
    }

    override fun fetchDevice(strategy: (Collection<Device>) -> Device?): Device? {
        return devicesManager.fetchDevice(strategy)
    }

}
