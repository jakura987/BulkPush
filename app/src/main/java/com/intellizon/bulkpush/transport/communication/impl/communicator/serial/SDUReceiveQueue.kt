package com.intellizon.bulkpush.transport.communication.impl.communicator.serial

import com.intellizon.bulkpush.transport.bt.BtName
import com.intellizon.bulkpush.transport.communication.ByteUtil
import com.intellizon.bulkpush.transport.communication.dataunit.Packet
import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.intellizon.bulkpush.transport.communication.dataunit.Storage
import timber.log.Timber


internal class SDUReceiveQueue(
    private val minTimeout: Int,
    private val sduReceiver: SDUReceiver,
    private val btName: BtName
) : AutoCloseable {

    companion object {
        private const val TAG = "SDUReceiveQueue"
        private const val COMMAND_NUM = 0x80
    }

    //    private val receivedSDUs: Array<SDU> = Array(COMMAND_NUM) { SDU.create() }
    private val receivedSDUs = Storage<SDU>()


    //    private val receivedFlag: Array<Boolean> = Array(COMMAND_NUM) { false }
    private val receivedFlag = Storage<Boolean>()


    private val receivedLock = Object()
    var isClose: Boolean = false
        private set

    fun dequeueSdu(command: Byte, commandType: Byte, timeoutMs: Int): SDU? {
        try {
            // 锁定当前线程，等待接收线程把设备的应答入队列
            synchronized(receivedLock) {
                val timeout = if (timeoutMs > minTimeout) timeoutMs else minTimeout

                val commandInt = ByteUtil.byteToHexInt(command)
                val commandTypeInt = ByteUtil.byteToHexInt(commandType)
                val startTimestamp = System.currentTimeMillis()

                Timber.tag(TAG)
                    .i("$btName Waiting lock object for cmd:0x%02X type:0x%02X", commandInt, commandTypeInt)
                var liftedWaitingTime = timeoutMs.toLong()

                do {
                    // wait unit timeout or be notified when received
                    receivedLock.wait(liftedWaitingTime)
                    val currentTimestamp = System.currentTimeMillis()
                    val usedMilliseconds = currentTimestamp - startTimestamp

                    if (usedMilliseconds <= timeoutMs) {
                        if (receivedFlag.get(commandInt, commandTypeInt) == true) {
                            // 已收到，可以跳出循环进入处理
                            Timber.tag(TAG).i(
                                "$btName It takes %d milliseconds to wait for command:0x%02X 0x%02X within timeout:%d",
                                usedMilliseconds, commandInt, commandTypeInt, timeout
                            )
                            break
                        } else {
                            // 被其他输入信息打断，更新剩余等待时间,重新等待
                            liftedWaitingTime  = timeoutMs - usedMilliseconds
                        }
                    } else {
                        //已等待超时
                        Timber.tag(TAG).w(
                            "$btName Wait for command:0x%02X 0x%02X takes %d milliseconds exceeded timeout setting:%d",
                            commandInt, commandTypeInt, usedMilliseconds, timeout
                        )
                        break
                    }
                } while (liftedWaitingTime > 0L)

                // 尝试读取，有无应答
                return if (receivedFlag.get(commandInt, commandTypeInt) == true) {
                    SDU.create().also { sdu ->
                        receivedSDUs.get(commandInt, commandTypeInt)?.copyTo(sdu)
                        receivedFlag.set(commandInt, commandTypeInt, false)
                    }
                } else {
                    Timber.tag(TAG).w("$btName dequeueAck－获取应答数据时发现数据不存在。command:0x%02X 0x%02X", commandInt, commandTypeInt)
                    null
                }
            }
        } catch (e: InterruptedException) {
            Timber.tag(TAG).e(e, "$btName read failed.")
            return null
        }
    }

    /**
     * 收到的数据入列
     *
     * @param dataList 收到数据
     */
    fun enqueueSduList(dataList: ArrayList<SDU>) {
        synchronized(receivedLock) {
            for (sdu in dataList) {

                val commandInt = ByteUtil.byteToHexInt(sdu.pdu.command)

                // the original commandType is coerce in [0,0x7f], we will receive it in a success ack, it | 0x80 in a fail ack
                val commandTypeInt = ByteUtil.byteToHexInt(sdu.pdu.commandType).and(0x7F)

                receivedFlag.set(commandInt, commandTypeInt, true)
                receivedSDUs.set(commandInt, commandTypeInt, sdu)

                sduReceiver.msgListeners.onMsgReceived(sdu.pdu.command, Packet(sdu))
            }
            //注意，此处有一个潜在BUG风险，如果Client发送了指令A,未等待A的回复（实际情况下A有对应回复）又发送了指令B，并等待B的答复
            //那么A答复时，会notify,此时B的指令应答未必就绪，dequeueSdu就会出现BUG，那么dequeueSdu需要检查这种情况
            try {
                receivedLock.notify()
            } catch (ignore: Exception) {
                Timber.tag(TAG).v(ignore, "$btName")
            }
        }
    }

    /**
     * 重置接收器
     */
    fun reset() {
        synchronized(receivedLock) {
            // 先清除数据，防止先通知时间造成业务代码读到脏数据
            resetAllData()
            resetEvent()
        }
    }

    /**
     * 重置对应指令的接收器
     */
    fun clearDataByCmd(cmd: Int) {
        synchronized(receivedLock) {
            // 先清除数据，防止先通知时间造成业务代码读到脏数据
            receivedFlag[cmd] = false
        }
    }

    override fun close() {
        if (isClose) {
            return
        }
        Timber.tag(TAG).i("$btName close call")
        isClose = true
        reset()
    }

//    private fun hasFinished(ack: SDU): Boolean {
//        return isCrash(ack) || isEndAck(ack)
//    }
//
//    private fun isCrash(sdu: SDU): Boolean {
//        return sdu.pdu.length == 1
//    }
//
//    private fun isEndAck(sdu: SDU): Boolean {
//        return sdu.pdu.length == 0
//    }

    private fun resetAllData() {
        receivedFlag.reset()
    }

    private fun resetEvent() {
        synchronized(receivedLock) {
            receivedLock.notify()
        }
    }
}
