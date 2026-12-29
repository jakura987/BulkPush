package com.intellizon.bulkpush.transport.communication.msg

import com.intellizon.bulkpush.transport.communication.dataunit.Packet
import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import timber.log.Timber
import java.util.concurrent.Executor

/**
 * Created by leobert
 */
interface MsgListener {
    fun onMsgReceived(cmd: Byte, sduPacket: Packet<SDU>)

    class Listeners constructor(private val executor: Executor) {
        private val listeners: MutableSet<MsgListener> = HashSet()

        fun register(listener: MsgListener) {
            synchronized(this@Listeners) {
                listeners.add(listener)
            }
        }

        fun clear() {
            synchronized(this@Listeners) {
                listeners.clear()
            }
        }

        fun unregister(listener: MsgListener): Boolean {
            synchronized(this@Listeners) {
                return listeners.remove(listener)
            }
        }

        fun onMsgReceived(cmd: Byte, sduPacket: Packet<SDU>) {
            executor.execute {
                synchronized(this@Listeners) {
                    for (listener in listeners) {
                        try {
                            listener.onMsgReceived(cmd, sduPacket)
                        } catch (e: Exception) {
                            Timber.tag("MsgListener").e(e, "onMsgReceived Listener invoke error")
                        }
                    }
                }
            }
        }
    }
}
