package com.intellizon.bulkpush.transport.communication.dataunit


/**
 * [length] : size of data + 2 _command and commandType_
 *
 * order when serialization:
 * 1. dataSize
 * 2. command
 * 3. commandType
 * 4. data
 *
 * <p><b>Classname:</b> PDU </p>
 * Created by leobert on 2021/12/23.
 */

class PDU constructor(
    command: Byte = 0,
    commandType: Byte = 0,
    data: ByteArray
) {
    companion object {
        val EMPTY_DATA: ByteArray = ByteArray(0)
    }

    var command: Byte = 0
        internal set

    var commandType: Byte = 0
        internal set

    /**
     * it's value equals to [data].size + 2, include command and commandType
     *
     * also see [dataSize]
     * */
    var length: Int = 0
        internal set

    var data: ByteArray
        internal set


    init {
        this.command = command
        this.commandType = commandType
        this.length = data.size + 2
        this.data = data
    }

    /**
     * the length of [data], equals to [length] - 2
     * */
    val dataSize: Int
        get() = length - 2

    /**
     * 把当前PDU拷贝到目标PDU
     *
     * @param pDU 目标PDU
     */
    fun copyTo(pDU: PDU) {
        pDU.command = command
        pDU.commandType = commandType
        if (pDU.length != length) {
            pDU.length = length
        }
        if (pDU.data.size != data.size) {
            //保障严格一致，否则后续业务都需要考虑dataSize 和data.size 可能不等
            pDU.data = ByteArray(data.size)
        }
        System.arraycopy(data, 0, pDU.data, 0, data.size)
    }

    /**
     * 判断两个PDU是否相同
     *
     * @param other 另外一个PDU对象
     * @return 相同返回true，否则返回false
     */
    fun isSame(other: PDU): Boolean {
        if (command != other.command ||
            commandType != other.commandType ||
            length != other.length
        ) {
            return false
        }
        val len = dataSize
        for (i in 0 until len) {
            if (data[i] != other.data[i]) {
                return false
            }
        }
        return true
    }
}
