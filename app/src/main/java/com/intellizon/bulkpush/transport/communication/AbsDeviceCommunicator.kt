package com.intellizon.bulkpush.transport.communication

import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.intellizon.bulkpush.transport.communication.impl.communicator.SerialCommunicator
import com.intellizon.bulkpush.transport.communication.msg.MsgListener
import com.uber.rxcentralble.Irrelevant
import io.reactivex.Single
import timber.log.Timber

/**
 * Classname: AbsDeviceCommunicator </p>
 * Description: abstract communicator for different design-based product  </p>
 * Created by Lenovo on 2024/8/21.
 */
abstract class AbsDeviceCommunicator {

    abstract class Factory {
        abstract fun create(device: Device): AbsDeviceCommunicator
    }

    data class Job<I, T>(val op: Device.Operation<I, T>, val i: I) {

        var invokeOutside: (() -> Unit)? = null

        fun execute(communicator: SerialCommunicator) {
            op.execute(communicator, i)
        }
    }

    internal abstract fun insertJobsAtHead(jobs: List<Job<*, *>>)

    /**
     * handle a operation.
     * attention that: the execution order is associated with the order of the subscription rather than the order of method invoke!
     * */
    abstract fun <I, T> handle(operation: Device.Operation<I, T>, input: I): Single<T>

    abstract fun <I, T> handle(job: Job<I, T>): Single<T>


    abstract fun write(data: SDU, timeoutMs: Int): Single<Irrelevant>

    abstract fun waitResult(cmd: Byte, cmdType: Byte, timeoutMs: Int): Single<SDU>

    abstract fun feedReceivedData(data: ByteArray)

    abstract fun setDevice(device: Device)

    abstract fun boundDevice(): Device?

    abstract fun closeIfNoMorePendingOperation()

    open fun register(listener: MsgListener) {
        Timber.e("register MsgListener not implement:${this.javaClass.name}")
    }

    open fun unregister(listener: MsgListener): Boolean {
        Timber.e("unregister MsgListener not implement:${this.javaClass.name}")
        return false
    }

    abstract fun shutdown()
}
