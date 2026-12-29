package com.intellizon.bulkpush.transport.communication.impl.communicator.serial

import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import java.util.concurrent.TimeUnit

/** 每台子机串行发送。清理、接收和读取必须使用同一个命令键。 */
internal class SDUReceiveQueue(
    private val minTimeout: Int,
    private val onMessage: (SDU) -> Unit
) : AutoCloseable {
    private val replies = mutableMapOf<Int, SDU>()
    private val lock = Object()
    private var closed = false

    fun dequeueSdu(command: Byte, commandType: Byte, timeoutMs: Int): SDU? {
        val key = SDU.replyKey(command, commandType)
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(maxOf(minTimeout, timeoutMs).toLong())
        synchronized(lock) {
            while (!closed) {
                // 通知可能早于写入回调，先取已到的应答，再等待剩余时间。
                replies.remove(key)?.let { return it }
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0) return null
                try {
                    TimeUnit.NANOSECONDS.timedWait(lock, remaining)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return null
                }
            }
            return null
        }
    }

    fun enqueueSduList(dataList: List<SDU>) {
        synchronized(lock) {
            if (closed) return
            for (sdu in dataList) {
                val copy = SDU.create()
                sdu.copyTo(copy)
                replies[sdu.composeCmd] = copy
                onMessage(sdu)
            }
            lock.notifyAll()
        }
    }

    fun clearDataByCmd(cmd: Int) {
        synchronized(lock) { replies.remove(cmd) }
    }

    fun reset() {
        synchronized(lock) {
            replies.clear()
            lock.notifyAll()
        }
    }

    override fun close() {
        synchronized(lock) {
            closed = true
            reset()
        }
    }
}
