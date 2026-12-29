package com.intellizon.bulkpush.communication.operation

import com.intellizon.bulkpush.utils.unsignedInt
import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.intellizon.bulkpush.transport.communication.error.CommunicateError

/**
 * Classname: Ext </p>

 * Created by Lenovo on 2024/10/30.
 */
internal fun SDU.isSuccess(): Boolean {
    val ct = this.pdu.commandType.unsignedInt()
    return ct.and(0x7f) == ct
}

internal fun SDU.requireSuccess(): Boolean {
    val ct = this.pdu.commandType.unsignedInt()
    if (ct.and(0x7f) != ct) {
        throw CommunicateError.BusinessFail(pdu.command, pdu.commandType, this)
    }
    return true
}
