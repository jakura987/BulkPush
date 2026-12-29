package com.intellizon.bulkpush.transport.communication.impl

import com.intellizon.bulkpush.transport.bt.di.IPeripheralConnectionComponent
import com.intellizon.bulkpush.transport.communication.AbsDeviceCommunicator
import com.intellizon.bulkpush.transport.communication.Debuggable
import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.DeviceInfo
import com.intellizon.bulkpush.transport.communication.ICommunicationProtocol
import com.uber.rxcentralble.ConnectionError
import com.uber.rxcentralble.Irrelevant
import com.uber.rxcentralble.Peripheral
import com.uber.rxcentralble.PeripheralError
import com.uber.rxcentralble.core.operations.RegisterNotification
import com.uber.rxcentralble.core.operations.RequestMtu
import dagger.hilt.EntryPoints
import io.reactivex.Single
import io.reactivex.disposables.Disposable
import io.reactivex.observers.DisposableObserver
import io.reactivex.observers.DisposableSingleObserver
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * Classname: PeripheralDevice </p>
 * Created by Lenovo on 2024/8/21.
 */
class PeripheralDevice constructor(
    private var deviceInfo: DeviceInfo,
    private val status: Status = Status(false, Power(0, 0)),
    private val communicatorFactory: AbsDeviceCommunicator.Factory,
    private val component: IPeripheralConnectionComponent,
    private val onCommunicateReady: OnCommunicateReady? = null,
    private val onDisconnected: OnDisconnected? = null
) : Device() {

    private val lock = Any()

    private inline fun <reified T> Any.entryPoint(): T {
        return EntryPoints.get(this, T::class.java)
    }

    // 与连接状态共用锁。断开后组件可能已被移除，清理路径不能再调用工厂。
    private var activeCommunicator: AbsDeviceCommunicator? = null

    private fun connectedCommunicator(): AbsDeviceCommunicator? = synchronized(lock) {
        if (!status.connected) return@synchronized null
        activeCommunicator ?: communicatorFactory.create(this).also {
            it.setDevice(this)
            activeCommunicator = it
        }
    }

    private fun hilt() = component.entryPoint<IPeripheralConnectionComponent.IEntryPoint>()
    private fun connectManager() = hilt().getConnectionManager()

    private val connectScheduler by lazy {
        Schedulers.from(hilt().getConnectExecutor())
    }

    private val readerScheduler by lazy {
        Schedulers.from(hilt().getReaderExecutor())
    }

//    private var autoConnection: Disposable? = null

    private var connection: Disposable? = null
    private var disconnection: Disposable? = null

    private var registerNotification: Disposable? = null

    private var requestMtu: Disposable? = null

    override fun status(): Status {
        synchronized(lock) {
            return status
        }
    }

    override fun updateStatus(changes: (Status) -> Unit) {
        synchronized(lock) {
            changes(status)
        }
    }

    @Deprecated("需求上不需要此设计，另外此设计尚未完善")
    override fun keepConnected() {
    }

    private var onConnecting = false

    override fun connect() {

        synchronized(lock) {
            if (onConnecting) {
                Timber.tag("PeripheralDevice").d("${info()} already on connecting, ignore connect call. ${status.connected}")
                return
            }

            if (status.connected) {
                Timber.tag("PeripheralDevice").v("${info()} already connected, invoke job after connected")
                onConnecting = false
                onCommunicateReady?.onReady()
                // 考虑是否要保留该代码 -- 2025-1-13 不再保留断开设计
                // communicator().closeIfNoMorePendingOperation()
                return
            }
            onConnecting = true
        }
        connection?.dispose()

        startConnection()
    }

    private fun startConnection() {
        connection = connectManager().connect(deviceInfo.device, /*ConnectionManager.DEFAULT_CONNECTION_TIMEOUT*/ 5_000)
            .subscribeOn(connectScheduler)
            .observeOn(connectScheduler)
            .subscribeWith(object : DisposableObserver<Peripheral>() {
                override fun onStart() {
                    super.onStart()
                    addDisposableIntoHolder(this)
                }

                override fun onError(error: Throwable) {
                    log(error, "connect failed")
                    onErrorBeforeCommunicable(error)
                    dispose()
                }

                override fun onComplete() {
                }

                override fun onNext(it: Peripheral) {
                    Timber.tag("PeripheralDevice").i("${info()} connect $it, compare with the old: ${deviceInfo.peripheral}")
                    synchronized(lock) {
                        if (!onConnecting) {
                            it.disconnect()
                            return
                        }
                        deviceInfo = deviceInfo.copy(peripheral = it)
                    }
                    onConnected()

                    // attention this call will trigger do-finally
                    // dispose()
                }
            })
    }

    private fun observeDeviceDisconnected() {
        disconnection = deviceInfo.peripheral.connected()
            .skipWhile { !it } //only work after it is connected
            .distinctUntilChanged()
            .filter { !it } // when it is disconnected
            .map { Irrelevant.INSTANCE }
            .subscribeWith(object : DisposableObserver<Irrelevant>() {
                override fun onStart() {
                    super.onStart()
                    addDisposableIntoHolder(this)
                }

                override fun onNext(t: Irrelevant) {
                    Timber.tag("PeripheralDevice").d("${info()} disconnected, invoke job after disconnected")
                    onDisconnected?.onDisconnected(this@PeripheralDevice)
                    dispose()

                    disconnect()
                }

                override fun onError(e: Throwable) {
                    Timber.tag("PeripheralDevice").d("${info()} disconnected detection error, ${e.message}")
                    onDisconnected?.onDisconnected(this@PeripheralDevice)
                    dispose()

                    disconnect()
                }

                override fun onComplete() {
                }
            })
    }

    private fun onConnected() {
        hilt().getPeripheralManager().setPeripheral(deviceInfo.peripheral)
        observeDeviceDisconnected()
        Timber.tag("PeripheralDevice").d("onConnected ${name()} ${address()}")
        //request mtu
        requestMtu {
            registerCustomNotification()
        }

    }

    private fun requestMtu(onSuccess: () -> Unit) {
        if (deviceInfo.peripheral.maxWriteLength + Peripheral.MTU_OVERHEAD >= deviceInfo.mtuRequest) {
            onSuccess()
        } else {
            requestMtu = hilt().getPeripheralManager().queueOperation(RequestMtu(deviceInfo.mtuRequest, 2000))
                .retry(1)
                .subscribeOn(connectScheduler)
                .observeOn(connectScheduler)
                .subscribeWith(object : DisposableSingleObserver<Int>() {
                    override fun onStart() {
                        super.onStart()
                        addDisposableIntoHolder(this)
                    }

                    override fun onSuccess(it: Int) {
                        Timber.tag("PeripheralDevice").d("${info()} requestMtu ${deviceInfo.mtuRequest}, mtu: $it")
                        onSuccess()
                        dispose()
                        requestMtu = null
                    }

                    override fun onError(error: Throwable) {
                        log(error, "requestMtu failed")
                        onErrorBeforeCommunicable(error)
                    }
                })

        }
    }

    private fun registerCustomNotification() {
        registerNotification?.dispose()
        registerNotification = deviceInfo.peripheral.connected()
            .distinctUntilChanged()
            .filter { it } // after connected
            .delay(1, TimeUnit.SECONDS)
            .flatMapSingle { registerNotificationOp() }
            .retry(1)
            .subscribeOn(readerScheduler)
            .observeOn(readerScheduler)
            .subscribeWith(object : DisposableObserver<Irrelevant>() {

                override fun onStart() {
                    super.onStart()
                    addDisposableIntoHolder(this)
                }

                override fun onError(e: Throwable) {
                    log(e, "registerNotification failed")
                    onErrorBeforeCommunicable(e)
                    dispose()
                }

                override fun onComplete() {
                }

                override fun onNext(t: Irrelevant) {
                    Timber.tag("PeripheralDevice").i("${info()} register notification success")
                    synchronized(lock) {
                        if (!onConnecting) return
                        onConnecting = false
                        status.connected = true
                    }
                    onCommunicateReady?.onReady()
                }
            })
    }

    private fun onErrorBeforeCommunicable(e: Throwable) {
        disconnect()
        hilt().getOnConnectionErrorHandler().onError(this@PeripheralDevice, e)
    }

    private fun registerNotificationOp(): Single<Irrelevant> {
        Timber.tag("PeripheralDevice").d("${info()} registerCustomNotification ${this.hashCode()}")
        return hilt().getPeripheralManager()
            .queueOperation(
                RegisterNotification(
                    hilt().getCustomServiceUuid(),
                    hilt().getCustomListenUuid(),
                    { bytes ->
                        Timber.tag("PeripheralDevice").v("${deviceInfo.name} - receive Data")
                        bytes?.let {
                            try {
                                connectedCommunicator()?.feedReceivedData(it)
                            } catch (e: Exception) {
                                Timber.tag("PeripheralDevice").e(e, "${info()} feedReceivedData failed")
                            }
                        }
                        bytes
                    },
                    3000
                )
            ).subscribeOn(readerScheduler)
            .observeOn(readerScheduler)
    }

    override fun name(): String {
        return deviceInfo.name
    }

    override fun address(): String {
        return deviceInfo.address
    }

    override fun communicator(): AbsDeviceCommunicator =
        checkNotNull(connectedCommunicator()) { "子机尚未连接或已断开" }

    override fun protocol(): ICommunicationProtocol {
        val current = communicator()
        return hilt().getCommunicateProtocol().apply {
            setCommunicator(current)
        }
    }

    override fun powerAfter(timeStamp: Long): Int {
        synchronized(lock) {
            return status.getPowerValueAfter(timeStamp)
        }
    }

    override fun canCommunicate(): Boolean {
        return status.connected
    }

    override fun disconnect() {
        val closing = synchronized(lock) {
            if (!onConnecting && !status.connected) return
            onConnecting = false
            val existing = activeCommunicator
            activeCommunicator = null
            status.connected = false
            existing
        }
        disconnection?.dispose()
        disconnection = null
        registerNotification?.dispose()
        requestMtu?.dispose()
        connection?.dispose()

        registerNotification = null
        requestMtu = null
        connection = null

        try {
            deviceInfo.peripheral.disconnect()
        } finally {
            closing?.shutdown()
        }
    }

    override fun toString(): String {
        return "PeripheralDevice(deviceInfo=$deviceInfo)"
    }

    private fun info(): String {
        return "PeripheralDevice(${deviceInfo.name} ${deviceInfo.address} ,${hashCode()})"
    }

    private fun log(error: Throwable, info: String) {
        if (error is ConnectionError) {
            val cause = error.cause
            if (Debuggable.logConnectErrorDetail) {
                if (cause is PeripheralError) {
                    Timber.tag("PeripheralDevice").e("${info()} $info ${error.message}, ${cause.message}")
                } else {
                    Timber.tag("PeripheralDevice").e(error, "${info()} $info")
                }
            } else {
                Timber.tag("PeripheralDevice").e("${info()} $info")
            }
        } else {
            if (Debuggable.logConnectErrorDetail) {
                Timber.tag("PeripheralDevice").e(error, "${info()} $info")
            } else {
                Timber.tag("PeripheralDevice").e("${info()} $info,${error.message}")
            }
        }
    }

    private fun addDisposableIntoHolder(disposable: Disposable) {
        hilt().getConnectionHolder().add(disposable)
    }

}
