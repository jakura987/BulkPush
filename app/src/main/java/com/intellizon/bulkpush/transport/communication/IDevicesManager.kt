package com.intellizon.bulkpush.transport.communication

/**
 * Classname: IDevicesManager </p>
 * Created by Lenovo on 2024/8/21.
 */
interface IDevicesManager {

//    /**
//     * start to connect all devices
//     * */
//    fun startConnectAll()

    /**
     * start scan target devices and connect them
     * */
    fun startManager()

    fun terminate()

    fun fetchDevice(strategy: Comparator<Device>): Device?

    fun fetchDevice(strategy: (Collection<Device>)->Device?): Device?
}
