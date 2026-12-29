package com.intellizon.bulkpush.transport.communication

import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import io.reactivex.Observable

/**
 * Classname: ICommunicationProtocol </p>
 * Description: the interface for upper-business-layer to communicate with device via business api </p>
 * Created by Lenovo on 2024/8/21.
 */
interface ICommunicationProtocol {

    open class Visitor<T : ICommunicationProtocol>(private val targetClz: Class<T>) {
        open fun visit(element: ICommunicationProtocol): T? {
            val hit = targetClz.isAssignableFrom(element.javaClass)

            if (hit) {
                val ret = targetClz.cast(element)
                onHit(ret!!)
                return ret
            } else {
                onMissed()
                return null
            }
        }

        open fun onHit(element: T) {
        }

        open fun onMissed() {
        }
    }

    fun setCommunicator(communicator: AbsDeviceCommunicator)

    fun <T : ICommunicationProtocol> accept(visitor: Visitor<T>): T?

    fun registerCommandCallback(cmd: Byte, cmdType: Byte): Observable<CommunicateBundle<SDU>>

}
