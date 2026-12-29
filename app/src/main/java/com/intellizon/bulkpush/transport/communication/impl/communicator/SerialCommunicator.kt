package com.intellizon.bulkpush.transport.communication.impl.communicator

import com.intellizon.bulkpush.transport.bt.BTModuleManager
import com.intellizon.bulkpush.transport.bt.BtName
import com.intellizon.bulkpush.transport.bt.di.IPeripheralConnectionComponent
import com.intellizon.bulkpush.transport.communication.AbsDeviceCommunicator
import com.intellizon.bulkpush.transport.communication.ByteUtil
import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.dataunit.Packet
import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.intellizon.bulkpush.transport.communication.di.SerialCommunicate
import com.intellizon.bulkpush.transport.communication.di.UARTS_RX_CHAR_UUID
import com.intellizon.bulkpush.transport.communication.di.UARTS_SERVICE_UUID
import com.intellizon.bulkpush.transport.communication.error.CommunicateError
import com.intellizon.bulkpush.transport.communication.impl.communicator.serial.SDUReceiver
import com.intellizon.bulkpush.transport.communication.msg.MsgListener
import com.jakewharton.rxrelay2.BehaviorRelay
import com.uber.rxcentralble.Irrelevant
import com.uber.rxcentralble.PeripheralError
import com.uber.rxcentralble.PeripheralManager
import com.uber.rxcentralble.core.operations.Write
import dagger.hilt.EntryPoints
import io.reactivex.Flowable
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.disposables.Disposable
import io.reactivex.functions.BiFunction
import io.reactivex.observers.DisposableObserver
import io.reactivex.observers.DisposableSingleObserver
import io.reactivex.schedulers.Schedulers
import io.reactivex.subjects.SingleSubject
import timber.log.Timber
import java.util.ArrayDeque
import java.util.UUID
import java.util.concurrent.ExecutorService
import javax.inject.Inject

/**
 * Classname: SerialCommunicator </p>
 * Description: communicator based on Serialized-Data-Unit  </p>
 * Created by Lenovo on 2024/8/26.
 */
class SerialCommunicator @Inject constructor(
    private val peripheralManager: PeripheralManager,
    private val sduReceiver: SDUReceiver,
    @UARTS_SERVICE_UUID
    private val serviceUUID: UUID,
    @UARTS_RX_CHAR_UUID
    private val writeCharacteristicUUID: UUID,
    @SerialCommunicate private val executorService: ExecutorService,
    private val btName: BtName,
) : AbsDeviceCommunicator() {

    /**
     * actually, it's a provider of [SerialCommunicator],fetch instance in dagger component
     * */
    class Factory @Inject constructor(
        private val btModuleManager: BTModuleManager
    ) : AbsDeviceCommunicator.Factory() {

        private inline fun <reified T> Any.entryPoint(): T {
            return EntryPoints.get(this, T::class.java)
        }

        override fun create(device: Device): AbsDeviceCommunicator {
            //re-enter hilt space to create
            return btModuleManager.fetchComponent(device.address())
                .entryPoint<IPeripheralConnectionComponent.IEntryPoint>()
                .getCommunicator()

        }
    }

    private val tag = btName.buildTag("Serial-C(${hashCode()}")

    private var device: Device? = null

    private val operationQueue: ArrayDeque<Job<*, *>> = ArrayDeque()
    private val queueLock = Any()
    private var currentOperation: Job<*, *>? = null
    private val communicableRelay = BehaviorRelay.createDefault(false).apply {
        distinctUntilChanged()
            .filter { it }
            .map { Irrelevant.INSTANCE }
            .subscribeOn(Schedulers.from(executorService))
            .observeOn(Schedulers.from(executorService))
            .subscribe(object : DisposableObserver<Irrelevant>() {
                override fun onNext(onCommunicatable: Irrelevant) {
                    synchronized(queueLock) {
                        if (currentOperation == null) {
                            if (!operationQueue.isEmpty()) {
                                val job = operationQueue.remove()
                                currentOperation = job
                                Timber.tag(tag).v("currentOperation set to ${job}, operation is: ${job.op.javaClass.simpleName}")
                                job.execute(this@SerialCommunicator)
                            }
                        } else {
                            Timber.tag(tag).e("$tag currentOperation is not null, it should be null")
                        }
                    }
                }

                override fun onError(e: Throwable) {
                }

                override fun onComplete() {
                }

            })
    }

    override fun insertJobsAtHead(jobs: List<Job<*, *>>) {
        synchronized(queueLock) {
            jobs.reversed().forEach { job ->
                operationQueue.addFirst(job)
                job.invokeOutside = {
                    endOperation(device, job)
                }
            }
        }
    }

    override fun <I, T> handle(job: Job<I, T>): Single<T> {
        return handle(job.op, job.i)
    }


    override fun <I, T> handle(operation: Device.Operation<I, T>, input: I): Single<T> {
        val d = device ?: return Single.error(PeripheralError(PeripheralError.Code.DISCONNECTED))

        // when subscribe, if it can be communicated, then process it, otherwise, put it into queue
        // then listen to the status change.
        // if the chain of connection listening is broken, it should return a error and clear the operation!

        val subject = SingleSubject.create<T>()
        val pending = io.reactivex.disposables.CompositeDisposable()
        return subject.doOnSubscribe {
            pending.add(operation.result.subscribe({ subject.onSuccess(requireNotNull(it)) }, subject::onError))
            if (d.canCommunicate()) {
                Timber.tag(tag).v("can communicate, operate: ${operation.javaClass.simpleName}")
                processOperation(d, Job(operation, input))
            } else {
                Timber.tag(tag).v("wait communicate, enqueue: ${operation.javaClass.simpleName}")
                synchronized(queueLock) {
                    operationQueue.add(Job(operation, input))
                }
                d.connect()
                pending.add(d.status().connectedState().filter { it }
                    .firstOrError()
                    .subscribeWith(object : DisposableSingleObserver<Boolean>() {
                        override fun onSuccess(t: Boolean) {
                            communicableRelay.accept(true)
                            dispose()
                        }

                        override fun onError(e: Throwable) {
                            subject.onError(e)
                            dispose()
                        }
                    }))
            }
        }.doFinally {
            // 总超时或取消时，同时停止当前操作，再让队列继续。
            pending.dispose()
            endOperation(d, Job(operation, input))
        }

    }

    private fun <I, T> processOperation(device: Device, job: Job<I, T>) { // operation: Device.Operation<I, T>, input: I) {
        synchronized(queueLock) {
            if (currentOperation == null && device.canCommunicate()) {
                Timber.tag(tag).v("processOperation: ${job.op.javaClass.simpleName}")
                currentOperation = job
                job.execute(this@SerialCommunicator)
            } else {
                Timber.tag(tag).v("still on Operation, enqueueOperation: ${job.op.javaClass.simpleName}")
                operationQueue.add(job)
            }
        }
    }

    private fun <I, T> endOperation(device: Device?, job: Job<I, T>) {
        synchronized(queueLock) {
            operationQueue.remove(job) // should always be false!
            if (currentOperation == job) {
                currentOperation = null
                Timber.tag(tag).v("job finish: ${job.op.javaClass.simpleName},set currentOperation Null")

                if (!operationQueue.isEmpty() && device?.canCommunicate() == true) {
                    val first = operationQueue.remove()
                    currentOperation = first
                    first.execute(this@SerialCommunicator)
                }
            } else {
                Timber.tag(tag).v(
                    Throwable("debug location"),
                    "currentOperation is not the same as job. currentOperation:${currentOperation?.op?.javaClass?.simpleName} ${currentOperation}," +
                            " job:${job.op.javaClass.simpleName} $job"
                )
            }
        }
    }

    override fun waitResult(cmd: Byte, cmdType: Byte, timeoutMs: Int): Single<SDU> {
        return Single.create<SDU> { emitter ->

            val start = System.nanoTime()
            val sdu = sduReceiver.read(cmd, cmdType, timeoutMs)
            if (sdu != null && com.intellizon.bulkpush.BuildConfig.DEBUG) {
                android.util.Log.d("BulkPushAck", "reply cmd=%02X/%02X elapsed=%dms".format(
                    cmd, sdu.pdu.commandType, (System.nanoTime() - start) / 1_000_000))
            }
            if (sdu == null) {
                if (com.intellizon.bulkpush.BuildConfig.DEBUG && !emitter.isDisposed) {
                    android.util.Log.w("BulkPushAck", "timeout cmd=%02X/%02X wait=%dms".format(cmd, cmdType, timeoutMs))
                }
                emitter.tryOnError(CommunicateError.Timeout(cmd, cmdType, timeoutMs))
            } else if (sdu.pdu.commandType != cmdType) {
                emitter.tryOnError(CommunicateError.BusinessFail(cmd, cmdType, sdu))
            } else {
                Timber.tag(tag)
                    .i("$btName TTTT: received ${ByteUtil.byteToHex(cmd)} ${ByteUtil.byteToHex(cmdType)} - ${ByteUtil.bytesToHex(sdu.toBytes())}")
                emitter.onSuccess(sdu)
            }

        }.subscribeOn(Schedulers.from(executorService))
            .observeOn(Schedulers.from(executorService))
    }

    override fun feedReceivedData(data: ByteArray) {
//        Timber.tag(tag).v("$btName feedReceivedData at thread: ${Thread.currentThread().name} -id ${Thread.currentThread().id}")
        Timber.tag(tag).i("$btName feedReceivedData: ${ByteUtil.bytesToHex(data)}")
        sduReceiver.onReceiveMsg(Packet(data = data))
    }

    private var sharedConnectedState: Disposable? = null
    override fun setDevice(device: Device) {
        this.device = device
        sharedConnectedState?.dispose()
        device.status().connectedState()
            .subscribe(object : DisposableObserver<Boolean>() {
                override fun onStart() {
                    sharedConnectedState = this
                }

                override fun onNext(t: Boolean) {
                    communicableRelay.accept(t)
                }

                override fun onError(e: Throwable) {
                    dispose()
                }

                override fun onComplete() {
                }
            })
    }

    override fun boundDevice(): Device? {
        return device
    }

    override fun closeIfNoMorePendingOperation() {
        synchronized(lock = queueLock) {
            if (operationQueue.isEmpty() && currentOperation == null) {
                device?.disconnect()
            }
        }
    }

    override fun write(data: SDU, timeoutMs: Int): Single<Irrelevant> {
        sduReceiver.clearDataByCmd(data.composeCmd)

        return peripheralManager.queueOperation(Write(serviceUUID, writeCharacteristicUUID, data.toBytes(), timeoutMs))
//            .retry(4)
            .doOnError { Timber.tag(tag).i(it, "$btName write failed: ${ByteUtil.bytesToHex(data.toBytes())}") }
            .retryWhen { errors ->
                errors.zipWith(Flowable.range(1, 4)) { error, retryCount -> retryCount }
                    .doOnNext { retryCount ->
                        Timber.tag(tag).d("$btName write retrying ($retryCount/4)...")
                    }
            }
            .doOnError { error ->
                Timber.tag(tag).i("$btName write failed after all retries: ${error.message}")
            }
            .doOnSuccess { Timber.tag(tag).i("$btName write success ${ByteUtil.bytesToHex(data.toBytes())}") }
    }

    override fun register(listener: MsgListener) {
        sduReceiver.register(listener)
    }

    override fun unregister(listener: MsgListener): Boolean {
        return sduReceiver.unregister(listener)
    }

    override fun shutdown() {
        sharedConnectedState?.dispose()
        sduReceiver.close()
    }
}
