package com.intellizon.bulkpush.transport.communication

/**
 * Classname: ICommunicationManager </p>
 * Created by Lenovo on 2024/8/21.
 */
interface ICommunicationManager {

    /**
     * start the manager, then it will scan devices and connect them. The control logic is implemented in the subclass
     * */
    fun start()

    /**
     * terminate the manager, then it will stop supervisor and the connect operation
     * */
    fun terminate()


    /**
     * fetch the device in current devices pool.
     *
     * also see [AssociatedDeviceList], it's the build-in device pool
     * */
    fun fetchDevice(strategy: Comparator<Device>): Device?

    fun fetchDevice(strategy: (Collection<Device>)->Device?): Device?

}
