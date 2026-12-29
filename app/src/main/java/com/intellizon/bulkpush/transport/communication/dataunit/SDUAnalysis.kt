package com.intellizon.bulkpush.transport.communication.dataunit

import androidx.annotation.VisibleForTesting
import timber.log.Timber
import javax.inject.Inject

/**
 * 通信协议解释.
 */

class SDUAnalysis @Inject internal constructor() {
    private val stopWatch: Stopwatch

    /**通讯状态指标*/
    var currentState: Int
        @VisibleForTesting private set

    /**数据域接收指标*/
    private var index: Byte = 0
    private val sdu: SDU

    /********************************************************************************************************
     * 通讯超时：字节流传输模式下，每一帧数据应当连续收发，如果同一帧内相邻两个字节超时，则状态机恢复初始状态，
     * 如此可以快速恢复帧同步
     * 特别说明：超时时间应当在应用程序的Timer中断中实现，以毫秒为单位
     * 修改说明：从sdu_sync状态到sdu_received，正常的帧，也要小于[.TIME_OUT]ms, 否则就是要重新同步，这样可以提高性能
     * @param b 单个byte
     */
    fun analyze(b: Byte): Int {
        //超时管理
        if (frameTimeOut()) { /*如果超时，复位状态机*/
            currentState = STATUS_SYNC
        }
        frameTimeReset()
        when (currentState) {
            STATUS_SYNC -> {
                if (b == SDU.SYNC_FLAG) {
                    sdu.sync = b
                    sdu.checksum = 0
                    currentState = STATUS_SYNC_SUB
                }
            }

            STATUS_SYNC_SUB -> {
                if (b == SDU.SYNC_FLAG2) {
                    sdu.subSync = b
                    sdu.checksum = 0
                    currentState = STATUS_DATASIZE
                } else {
                    currentState = STATUS_SYNC
                }
            }

            STATUS_DATASIZE -> {
                val length: Int = (b.toInt() and 0xff)

                // length check, if it's a invalid length, will cause exception.
                // drop the packet .return to sync state
                if (length > SDU.PDU_DATA_SIZE || length < 2) {
                    currentState = STATUS_SYNC
                } else {
                    sdu.pdu.length = length
                    sdu.pdu.data = ByteArray(length - 2)
                    sdu.checksum = (sdu.checksum + length.toByte()).toByte()
                    currentState = STATUS_COMMAND
                }
            }

            STATUS_COMMAND -> {
                sdu.pdu.command = b
                sdu.checksum = (sdu.checksum + b).toByte()
                currentState = STATUS_COMMAND_TYPE
            }

            STATUS_COMMAND_TYPE -> {
                sdu.pdu.commandType = b
                sdu.checksum = (sdu.checksum + b).toByte()
                index = 0
                currentState = if (sdu.pdu.dataSize > 0) STATUS_DATA else STATUS_CHECKSUM
            }


            STATUS_DATA -> {
                //safety check: index check,should less than array.size
                if (index >= sdu.pdu.data.size) {
                    // should never run into this block, bug occurs
                    Timber.e("should never run into this block, bug occurs,dataSize is ${sdu.pdu.dataSize} index is $index")
                    currentState = STATUS_SYNC
                    return currentState
                }

                sdu.pdu.data[(index++).toInt()] = b

                sdu.checksum = (sdu.checksum + b).toByte()
                if (index >= sdu.pdu.dataSize) {
                    /*数据域接收完成设置状态为求和校验*/
                    currentState = STATUS_CHECKSUM
                }
            }

            STATUS_CHECKSUM -> {
                currentState = if (sdu.checksum == b) {
                    Timber.d("数据包checksum校验通过")
                    STATUS_RECEIVED
                } else {
                    Timber.d("数据包checksum校验不通过，不处理错误数据")
                    STATUS_SYNC
                }
                sdu.checksum = b /*以上两语句次序不要调整*/
                frameTimeStop()
            }

            STATUS_RECEIVED -> {}
            else -> currentState = STATUS_SYNC
        }
        return currentState
    }

    private fun frameTimeStop() {
        stopWatch.stop()
    }

    /**
     * copy current sdu to the dst sdu.
     *
     * @param sdu the reference of the sdu
     * @return true  or false . true:success false:fail
     */
    fun getSDU(sdu: SDU): Boolean {
        return if (currentState == STATUS_RECEIVED) {
            this.sdu.copyTo(sdu)
            currentState = STATUS_SYNC
            true
        } else false
    }

    fun reset() {
        currentState = STATUS_SYNC
    }

    private fun frameTimeReset() {
        stopWatch.reset()
        stopWatch.start()
    }

    private fun frameTimeOut(): Boolean {
        return stopWatch.elapsedTime >= TIME_OUT
    }

    /**
     * 时间段记录
     */
    private class Stopwatch {
        //优化性能，我们只需要精度能毫秒级，无需纳秒的精度
        private var startTime: Long = 0
        private var stopTime: Long = 0
        private var running = false
        fun start(): Stopwatch {
            startTime = System.currentTimeMillis()
            running = true
            return this
        }

        fun reset(): Stopwatch {
            return stop()
        }

        fun stop(): Stopwatch {
            stopTime = System.currentTimeMillis()
            running = false
            return this
        }

        //elapsed time in milliseconds
        val elapsedTime: Long
            get() {
                val elapsed: Long = if (running) {
                    System.currentTimeMillis() - startTime
                } else {
                    stopTime - startTime
                }
                return elapsed
            }

        companion object {
            /**
             * Creates (and starts) a new stopwatch using [System.nanoTime]
             * as its time source.
             */
            fun createStarted(): Stopwatch {
                return Stopwatch().start()
            }
        }
    }

    companion object {
        const val STATUS_SYNC = 0 //同步字 SDU
        const val STATUS_SYNC_SUB = 1 //同步字 SDU2

        const val STATUS_CHECKSUM = 2 //尾部校验和 SDU
        const val STATUS_DATASIZE = 3 //数据长度.PDU
        const val STATUS_COMMAND = 4 //命令参数.PDU
        const val STATUS_COMMAND_TYPE = 5 //命令类型.PDU
        const val STATUS_DATA = 6 //数据. PDU
        const val STATUS_RECEIVED = 0x80 //接收到的返回数据.
        private const val TIME_OUT = 1000
    }

    init {
        currentState = STATUS_SYNC
        sdu = SDU.create()
        stopWatch = Stopwatch.createStarted()
    }
}
