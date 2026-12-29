package com.intellizon.bulkpush.transport.communication.impl.communicator.serial

import com.intellizon.bulkpush.transport.bt.BtName
import com.intellizon.bulkpush.transport.communication.dataunit.Packet
import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.intellizon.bulkpush.transport.communication.dataunit.SDUParser
import com.intellizon.bulkpush.transport.communication.di.SDUTimeOutMsMin
import com.intellizon.bulkpush.transport.communication.msg.MsgListener
import timber.log.Timber
import java.util.concurrent.BlockingQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * 接收设备发送过来的指令.
 * 请注意， 读取方式是在线程中实现的，阻塞式的读取
 */
class SDUReceiver @Inject constructor(
    @SDUTimeOutMsMin minTimeout: Int,
    private val sduParser: SDUParser,
    private val btName: BtName
) : AutoCloseable {

    private val tag = btName.buildTag("SDUReceiver(${hashCode()}")

    private val packetQueue: BlockingQueue<Packet<ByteArray>> = LinkedBlockingQueue()


    private val running: AtomicBoolean = AtomicBoolean(true)

    private val executorService: ExecutorService = Executors.newSingleThreadExecutor {
        Thread(it, "T:SDUReceiver-${btName}}")
    }

    private val msgExecutorService: ExecutorService = Executors.newSingleThreadExecutor {
        Thread(it, "T:MsgSDUReceiver-${btName}}")
    }

    /**
     * a compose listener for all listeners, deliver
     * */
    val msgListeners: MsgListener.Listeners = MsgListener.Listeners(msgExecutorService)
    private val sduReceiveQueue = SDUReceiveQueue(minTimeout) { sdu ->
        msgListeners.onMsgReceived(sdu.pdu.command, Packet(sdu))
    }


    private val workerJob: Runnable = Runnable {
        if (!running.get()) {
            return@Runnable
        }
        while (running.get()) {
            try {
                //消费一个blocking队列阻塞.
                val packet = packetQueue.take()
                if (!running.get()) {
                    break
                }
                parseDataAndEnqueue(packet)
            } catch (e: InterruptedException) {
                Timber.tag(tag).d(e, "$btName worker be interrupted")
            } catch (e: Exception) {
                Timber.tag(tag).e(e, "$btName parseDataAndEnqueue error")
            }
        }
    }

    init {
        executorService.execute(workerJob)
    }

    private fun parseDataAndEnqueue(packet: Packet<ByteArray>) {
//        Timber.tag(tag)
//            .v("$btName parseDataAndEnqueue at thread: ${Thread.currentThread().name} -id ${Thread.currentThread().id}; ${hashCode()}")
        val data = packet.data ?: return
        val dataSize = data.size
        if (dataSize <= 0) {
            return
        }
        val readBuffer = data.copyOf(dataSize)
        val sduList = sduParser.parse(readBuffer)
        if (sduList.size > 0) {
            sduReceiveQueue.enqueueSduList(sduList)
        }
    }

    override fun close() {
        if (running.get()) {
            Timber.tag(tag).i("$btName close call")
            running.compareAndSet(true,false)
            sduReceiveQueue.close()
            executorService.shutdownNow()
            msgExecutorService.shutdownNow()
        }
    }

    /**
     * 获取接收到的数据
     * [timeOut] 超时，单位毫秒
     * @return 应答的指令
     */
    fun read(cmd: Byte, commandType: Byte, timeOut: Int): SDU? {
//        Timber.tag(tag).v("$btName read sdu at thread: ${Thread.currentThread().name} -id ${Thread.currentThread().id}; ${hashCode()}")
        return sduReceiveQueue.dequeueSdu(cmd, commandType, timeOut)
    }

    /**
     * 重置接收到的数据
     */
    fun reset() {
        sduParser.reset()
        sduReceiveQueue.reset()
    }

    /**
     * 重置对应指令接收到的数据
     */
    fun clearDataByCmd(cmd: Int) {
        sduReceiveQueue.clearDataByCmd(cmd)
    }

    /**
     * the entrance to feed data, if in classic mode, it will be invoked by the reader of BluetoothInputStream ,
     * if in ble mode, it will be invoked by the listener of Notification or reader of BluetoothGattCharacteristic
     * */
    fun onReceiveMsg(packet: Packet<ByteArray>) {
//        Timber.tag(tag).v("$btName onReceiveMsg at thread: ${Thread.currentThread().name} -id ${Thread.currentThread().id}; ${hashCode()}")
        try {
            packetQueue.put(packet)
        } catch (e: InterruptedException) {
            Timber.tag(tag).d(e, "$btName worker be interrupted")
        }
    }

    fun register(listener: MsgListener) {
        msgListeners.register(listener)
    }

    fun unregister(listener: MsgListener): Boolean {
        return msgListeners.unregister(listener)
    }

}
