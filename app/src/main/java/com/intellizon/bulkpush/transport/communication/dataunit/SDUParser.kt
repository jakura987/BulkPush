package com.intellizon.bulkpush.transport.communication.dataunit

import com.intellizon.bulkpush.transport.bt.BtName
import com.intellizon.bulkpush.transport.communication.ByteUtil
import timber.log.Timber
import java.util.Arrays
import javax.inject.Inject


class SDUParser @Inject constructor(
    private val fsm: SDUAnalysis,
    private val btName: BtName
) {

    /**
     * 根据传入命令构建相应的数据SDU.
     *
     * @param buffer 5A810600E1
     * @return 0200000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000
     */
    fun parse(buffer: ByteArray): ArrayList<SDU> {
        val result = ArrayList<SDU>()
        for ((index, b) in buffer.withIndex()) {
            //计算超时.并计算未尾的CheckSUM.
            fsm.analyze(b)
            //  接收到的返回数据.
            if (fsm.currentState == SDUAnalysis.STATUS_RECEIVED) {
                val sdu = SDU.create()
                //copy the sdu from fsm to sduBuffer[index]
                Arrays.fill(sdu.pdu.data, 0x00.toByte())
                fsm.getSDU(sdu)
                result.add(sdu)
                Timber.tag(TAG).i(
                    "$btName Current Command:0x%02X%n Bytes in buffer[%d]:%s",
                    sdu.pdu.command, buffer.size,
                    ByteUtil.bytesToHex(buffer)
                )
            } else if (index == buffer.size - 1) {
                Timber.tag(TAG).d(
                    "$btName Current FSM State is:%d, byte: %s",
                    fsm.currentState, ByteUtil.byteToHex(b)
                )
            }
        }
        return result
    }

    fun reset() {
        fsm.reset()
    }

    companion object {
        const val TAG = "StreamSDUParser"
    }
}
