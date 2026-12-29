package com.intellizon.bulkpush.transport.communication

import androidx.annotation.IntRange
import com.jakewharton.rxrelay2.BehaviorRelay
import com.jakewharton.rxrelay2.Relay
import com.uber.rxcentralble.Optional
import io.reactivex.Observable
import io.reactivex.ObservableTransformer
import io.reactivex.Single

/**
 * Classname: Device </p>
 * Created by Lenovo on 2024/8/21.
 */
abstract class Device {

    fun interface OnCommunicateReady {
        fun onReady()
    }

    fun interface OnDisconnected {
        fun onDisconnected(device: Device)
    }

    data class FirmwareVersion(
        @IntRange(from = 0, to = 255) val x: Int,
        @IntRange(from = 0, to = 255) val y: Int,
        @IntRange(from = 0, to = 255) val z: Int,
        @IntRange(from = 0, to = 255) val b: Int
    ) {
        fun asCode(): Long {
            return (x.toLong() shl 24) + (y.toLong() shl 16) + (z.toLong() shl 8) + b.toLong()
        }

        fun fullVersion(): String {
            return "V$x.$y.$z.$b"
        }

        fun mainVersion(): String {
            return "V$x"
        }
    }

    data class Power(val value: Int, val timeStamp: Long)

    class Status(connected: Boolean, private var power: Power, private var firmwareVersion: FirmwareVersion = FirmwareVersion(0, 0, 0, 0)) {

        @Volatile
        var connected: Boolean = connected
            set(value) {
                field = value
                connectedStateRelay.accept(value)
            }

        private val connectedStateRelay: Relay<Boolean> = BehaviorRelay.createDefault(connected)

        fun connectedState(): Observable<Boolean> {
            return connectedStateRelay
        }

        fun setPower(value: Int) {
            power = Power(value, System.currentTimeMillis())
        }

        fun setPower(value: Int, time: Long) {
            power = Power(value, time)
        }

        fun getPowerAfter(time: Long): Power? {
            return if (power.timeStamp > time) power else null
        }

        fun getPowerValueAfter(time: Long): Int {
            return if (power.timeStamp > time) power.value else 0
        }

        fun setFirmwareVersion(x: Int, y: Int, z: Int, b: Int) {
            firmwareVersion = FirmwareVersion(x, y, z, b)
        }

        fun getFirmwareVersion(): FirmwareVersion {
            return firmwareVersion
        }

        fun getFirmwareVersionCode(): Long {
            return firmwareVersion.asCode()
        }

        fun setFirmwareVersion(code: Long) {
            firmwareVersion = FirmwareVersion((code shr 24).toInt(), (code shr 16).toInt(), (code shr 8).toInt(), code.toInt())
        }
    }

    abstract fun status(): Status

    abstract fun updateStatus(changes: (Status) -> Unit)

    /**
     * implement this interface to create a custom operation. e.g. PostTherapyOperation,
     * you may compose serialize、write、wait-ack（by such as listen notification）and parse result in a chain!
     * */
    abstract class Operation<I, R> {


        protected val inputRelay: Relay<Optional<CommunicateBundle<I>>> = BehaviorRelay.createDefault(Optional.empty())

        val result: Single<R> by lazy {
            inputRelay.filter { it.isPresent }.map { it.get() }
                .compose(execution())
                .share()
                .firstOrError()
        }

        protected abstract fun execution(): ObservableTransformer<CommunicateBundle<I>, R>

        fun execute(communicator: AbsDeviceCommunicator, input: I) {
            inputRelay.accept(Optional.of(CommunicateBundle(communicator, input)))
        }

        /**
         * Execute the operation upon subscription to returned result stream.
         * This allows for one-line execution and result subscription.
         *
         * @return the Single result.
         */
        fun executeWithResult(communicator: AbsDeviceCommunicator, input: I): Single<R> {
            return result.doOnSubscribe {
                inputRelay.accept(Optional.of(CommunicateBundle(communicator, input)))
            }
        }
    }

    @Deprecated("不再保留此设计，1.5.0移除")
    abstract fun keepConnected()

    abstract fun connect()

    abstract fun communicator(): AbsDeviceCommunicator

    abstract fun protocol(): ICommunicationProtocol

    abstract fun disconnect()

    abstract fun name(): String

    abstract fun address(): String

    abstract fun powerAfter(timeStamp: Long): Int

    abstract fun canCommunicate(): Boolean
}
