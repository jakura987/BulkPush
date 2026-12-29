package com.intellizon.bulkpush.transport.communication.error

import com.intellizon.bulkpush.transport.communication.dataunit.SDU

/**
 * Classname: CommunicateError </p>
 * Created by Lenovo on 2024/10/23.
 */
open class CommunicateError: Exception() {

    class Timeout(val cmd: Byte,val cmdType: Byte, val timeoutMs: Int): CommunicateError() {
        override fun toString(): String {
            return "TTTT Timeout: cmd=$cmd, cmdType=$cmdType, timeoutMs=$timeoutMs"
        }
    }

    class BusinessFail(val cmd: Byte, val cmdType: Byte, val response: SDU): CommunicateError() {
        override fun toString(): String {
            return "TTTT BusinessFail: cmd=$cmd, cmdType=$cmdType, response=$response"
        }
    }
}
