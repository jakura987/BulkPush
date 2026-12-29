package com.intellizon.bulkpush.transport.communication

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import androidx.annotation.RequiresPermission
import com.intellizon.bulkpush.transport.communication.di.ICommunicationComponent
import com.intellizon.bulkpush.transport.communication.di.SelfDevice
import com.uber.rxcentralble.ScanData
import com.uber.rxcentralble.ScanMatcher
import io.reactivex.Observable
import io.reactivex.ObservableTransformer
import timber.log.Timber
import java.util.Stack
import java.util.concurrent.Callable
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Classname: AssociatedDeviceList </p>
 * Created by Lenovo on 2024/8/23.
 */
class AssociatedDeviceList constructor(
    @SelfDevice
    private val nameProvider: Callable<String>,
    @SelfDevice val deviceCount: Int,
    private val appendFilter: AppendFilter
) {
    @Singleton
    class AppendFilter @Inject constructor() {

        var filter: (ScanData) -> Boolean = { true }

        fun filter(item: ScanData): Boolean {
            return this.filter.invoke(item)
        }
    }

    constructor(configuration: ICommunicationComponent.Configuration, appendFilter: AppendFilter) : this(
        { configuration.sn }, configuration.devicesCount, appendFilter
    )

    /**
     * key is [Device.name]
     * */
    private val deviceMap = mutableMapOf<String, Device>()

    private val deviceQueue: PriorityQueue<Device> = PriorityQueue()

    fun feed(device: Device) {
        synchronized(this) {
            deviceMap[device.name()] = device
            if (deviceQueue.list().find { it.address() == device.address() } == null) {
                deviceQueue.enqueue(device)
            }
        }
    }

    fun remove(device: Device) {
        synchronized(this) {
            deviceMap.remove(device.name())
            deviceQueue.remove(device)
            Timber.v("remove device: ${device.name()}")
        }
    }

    fun contains(key: String): Boolean {
        synchronized(this) {
            return deviceMap.containsKey(key)
        }
    }

    fun notCompleted(): Boolean {
        synchronized(this) {
            return deviceMap.size < deviceCount
        }
    }


    fun provide(comparator: Comparator<Device>): Device? {
        synchronized(this) {
            return deviceMap.values.sortedWith(comparator).lastOrNull()
        }
    }

    fun allDevices(): List<Device> {
        synchronized(this) {
            return deviceMap.values.toMutableList().distinctBy { it.address() }.toList()
        }
    }

    fun nextDeviceInQueue(): Device? {
        synchronized(this) {
            val ret = deviceQueue.dequeue()
            if (ret != null) {
                deviceQueue.enqueue(ret)
            }
            return ret
        }
    }

    fun currentHeadInQueue(): Device? {
        synchronized(this) {
            return deviceQueue.head()
        }
    }

    fun highestPriorityDevice(device: Device) {
        synchronized(this) {
            return deviceQueue.enqueuePriority(device)
        }
    }


    @RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
    fun scanMatcher(): ScanMatcher {
        return ScanMatcher {
            ObservableTransformer { scanDataStream: Observable<ScanData> ->
                scanDataStream.filter {
                    Timber.tag("AssociatedDeviceList").v("scanMatcher: ${it.bluetoothDevice.name}, selfName:${nameProvider.call()}")
                    val name = it.bluetoothDevice.name ?: return@filter false
                    !contains(name) && name.startsWith(nameProvider.call()) && appendFilter.filter(it)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun deviceMatcher(): (BluetoothDevice) -> Boolean {
        return {
            val name = it.name
            if (name.isNullOrEmpty()) {
                false
            } else {
                !contains(name) && name.startsWith(nameProvider.call())
            }
        }
    }

    fun getDevice(deviceInfo: DeviceInfo): Device? {
        synchronized(this) {
            return deviceMap[deviceInfo.name]
        }
    }

    fun filterDevices(predicate: (Device) -> Boolean): List<Device> {
        synchronized(this) {
            return deviceMap.values.filter(predicate)
        }
    }

    @SuppressLint("MissingPermission")
    fun filterTargetButNotInList(device: BluetoothDevice?): Boolean {
        if (device == null) return false

        synchronized(this) {
            val name = device.name ?: return false
            return !deviceMap.keys.contains(name) && name.startsWith(nameProvider.call())
        }
    }

    private class PriorityQueue<T> {
        private val normalQueue = ArrayDeque<T>()
        private val priorityStack = Stack<T>()

        fun enqueue(element: T) {
            synchronized(this) {
                if (normalQueue.contains(element)) {
                    Timber.e("重复添加device元素：${element}")
                } else {
                    normalQueue.addLast(element)
                }
            }
        }

        fun dequeue(): T? {
            synchronized(this) {
                if (priorityStack.isNotEmpty()) {
                    val item = priorityStack.pop()
                    normalQueue.remove(item)
                    return item
                }

                return normalQueue.removeFirstOrNull()
            }
        }

        fun enqueuePriority(element: T) {
            synchronized(this) {
                priorityStack.remove(element)
                priorityStack.push(element)
            }
        }

        fun remove(element: T) {
            synchronized(this) {
                priorityStack.remove(element)
                normalQueue.remove(element)
            }
        }

        fun list(): List<T> {
            return synchronized(this) {
                val list = mutableListOf<T>()
                list.addAll(priorityStack)
                list.addAll(normalQueue)
                list
            }
        }

        fun head(): T? {
            synchronized(this) {
                return if (!priorityStack.empty()) {
                    priorityStack.peek()
                } else {
                    normalQueue.firstOrNull()
                }
            }
        }
    }

}
