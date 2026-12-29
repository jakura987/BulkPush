package com.intellizon.bulkpush.transport.communication.impl

import com.intellizon.bulkpush.transport.communication.AbsDeviceCommunicator
import com.intellizon.bulkpush.transport.communication.CommunicateBundle
import com.intellizon.bulkpush.transport.communication.ICommunicationProtocol
import com.intellizon.bulkpush.transport.communication.dataunit.Packet
import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.intellizon.bulkpush.transport.communication.msg.MsgListener
import com.jakewharton.rxrelay2.PublishRelay
import io.reactivex.Observable

/**
 * Classname: AbsCommunicationProtocol </p>
 * Description:  the abstract layer for specified Communicator </p>
 * Created by Lenovo on 2024/8/27.
 */
abstract class AbsCommunicationProtocol : ICommunicationProtocol {

    private val receivedSDURelay = PublishRelay.create<SDU>()

    private val onMsgListener: MsgListener = object : MsgListener {
        override fun onMsgReceived(cmd: Byte, sduPacket: Packet<SDU>) {
            if (sduPacket.data != null) {
                receivedSDURelay.accept(sduPacket.data)
            }
        }
    }

    protected lateinit var communicator: AbsDeviceCommunicator
        private set

    override fun setCommunicator(communicator: AbsDeviceCommunicator) {
        if (::communicator.isInitialized) {
            this.communicator.unregister(onMsgListener)
        }
        this.communicator = communicator
        communicator.register(onMsgListener)
    }

    override fun <T : ICommunicationProtocol> accept(visitor: ICommunicationProtocol.Visitor<T>): T? {
        return visitor.visit(this)
    }

    override fun registerCommandCallback(cmd: Byte, cmdType: Byte): Observable<CommunicateBundle<SDU>> {
        return receivedSDURelay.filter {
            it.pdu.command == cmd && it.pdu.commandType == cmdType
        }.map { CommunicateBundle(communicator, it) }
    }

}
