package com.intellizon.bulkpush.transport.communication.dataunit

import com.intellizon.bulkpush.transport.communication.ByteUtil
import kotlin.properties.Delegates
import kotlin.reflect.KProperty


class SDU private constructor(sync: Byte = SYNC_FLAG, subSync: Byte = SYNC_FLAG2, pdu: PDU) {

    companion object {
        /**
         * 串行通讯同步字
         */
        const val SYNC_FLAG: Byte = 0x5A

        /**
         * 串行通讯同步字
         * 0b11000101
         */
        const val SYNC_FLAG2: Byte = 0xA5.toByte()

        const val PDU_DATA_SIZE = 150

        // 错误回包的类型最高位置 1，匹配请求时忽略该位，原始帧保留错误标志。
        internal fun replyKey(command: Byte, type: Byte) =
            ByteUtil.getIntFromBytesBigEndian(command, (type.toInt() and 0x7f).toByte())

        private fun checksum(pdu: PDU): Byte {
            var sum: Byte = pdu.length.toByte()
            sum = (sum + pdu.command).toByte()
            sum = (sum + pdu.commandType).toByte()

            for (i in 0 until pdu.dataSize) {
                sum = (sum + pdu.data[i]).toByte()
            }
            return sum
        }


        /**
         * @return 生成一个子机应答传输指令
         */
        fun create(): SDU {
            val sdu = SDU(pdu =PDU(data = PDU.EMPTY_DATA))
            sdu.checksum = checksum(sdu.pdu)
            return sdu
        }

        fun create(
            command: Byte = 0,
            commandType: Byte = 0,
            data: ByteArray
        ): SDU {
            val pdu = PDU(command = command, commandType = commandType, data = data)
            val sdu = SDU(pdu = pdu)
            sdu.checksum = checksum(sdu.pdu)
            return sdu
        }

    }

    /**
     * 指令头的同步字1
     */
    var sync: Byte = 0
        internal set

    /**
     * 指令头的同步字2
     */
    var subSync: Byte = 0
        internal set

    /**
     * 指令验证位
     */
    var checksum: Byte = 0
        internal set

    val composeCmd:Int
        get() = replyKey(pdu.command, pdu.commandType)

    /**
     * 指令内容
     */
    var pdu: PDU by Delegates.observable(pdu) { _: KProperty<*>, _: PDU, newValue: PDU ->
        this.checksum = checksum(newValue)
    }
        internal set

    init {
        this.sync = sync
        this.subSync = subSync
        this.pdu = pdu
        this.checksum = checksum(pdu)
    }


    fun copyTo(sdu: SDU) {
        sdu.sync = sync
        sdu.subSync = subSync
        pdu.copyTo(sdu.pdu)
        sdu.checksum = checksum
    }

    fun toBytes(): ByteArray {
        val result = ByteArray(pdu.length + 4)
        result[0] = sync
        result[1] = subSync
        result[2] = pdu.length.toByte()
        result[3] = pdu.command
        result[4] = pdu.commandType

        if (pdu.length > 0) {
            for (i in 0 until pdu.dataSize) {
                result[5 + i] = pdu.data[i]
            }
        }
        //最后一位为校验和
        result[result.size - 1] = checksum
        return result
    }

    fun isSame(other: SDU): Boolean {
        return pdu.isSame(other.pdu)
    }

    override fun toString(): String {
        return "SDU(${ByteUtil.bytesToHex(toBytes())})"
    }


}
