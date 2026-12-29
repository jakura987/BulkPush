package com.intellizon.bulkpush.communication.operation

import com.intellizon.bulkpush.bean.PostTherapyResult
import com.intellizon.bulkpush.bean.TherapyDetailDto
import com.intellizon.bulkpush.communication.protocol.ICHospitalProtocol
import com.intellizon.bulkpush.communication.protocol.ICHospitalProtocol.THERAPY
import com.intellizon.bulkpush.communication.protocol.v1.TherapyCoderV1
import com.intellizon.bulkpush.compact.TherapyCompact
import com.intellizon.bulkpush.entity.ChannelDetail
import com.intellizon.bulkpush.entity.ChannelName
import com.intellizon.bulkpush.entity.TherapyDetail
import com.intellizon.bulkpush.entity.TherapyParamMode
import com.intellizon.bulkpush.transport.communication.CommunicateBundle
import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.intellizon.bulkpush.utils.ByteUtil
import io.reactivex.Observable
import io.reactivex.ObservableTransformer
import io.reactivex.Single

private typealias Transfer = CommunicateBundle<TherapyDetailDto>

/** 一代单方案发送。普通推送和推送并保存仅主命令不同。 */
open class PostTherapyOperation :
    Device.Operation<TherapyDetailDto, PostTherapyResult>() {
    open val cmd: Byte = THERAPY.CMD
    private val coder = TherapyCoderV1()

    private companion object {
        const val TIMEOUT_MS = 200
        const val PAGE_BYTES = 29
    }

    override fun execution(): ObservableTransformer<Transfer, PostTherapyResult> =
        ObservableTransformer { upstream -> upstream.concatMapSingle { transfer ->
            val detail = transfer.data.therapyDetail
            val device = transfer.communicator.boundDevice()
            val mode = TherapyParamMode.create(detail.mode, detail.subMode)
            val channels = channelsOf(detail)

            // concatMapSingle 只在上一个包的应答完成后才启动下一次写入。
            val frames = sequence {
                val name = coder.encodeName(detail)
                val length = name[0].toInt() and 0xff
                val pages = maxOf(1, (length + PAGE_BYTES - 1) / PAGE_BYTES)
                repeat(pages) { page ->
                    val payload = ByteArray(32)
                    payload[0] = 1
                    payload[1] = name[0]
                    payload[2] = page.toByte()
                    val start = 1 + page * PAGE_BYTES
                    name.copyInto(payload, 3, start, minOf(start + PAGE_BYTES, name.size))
                    yield(SDU.create(cmd, THERAPY.TYPE_NAME, payload))
                }
                yield(SDU.create(cmd, THERAPY.TYPE_BASIC, coder.encodeBasicSettings(detail)))
                for (channel in channels) {
                    yield(SDU.create(cmd, THERAPY.TYPE_CHANNEL, coder.encodeChannel(mode, channel)))
                    yield(description(channel))
                }
            }
            Observable.fromIterable(frames.asIterable())
                .concatMapSingle { frame ->
                    transfer.communicator.write(frame, TIMEOUT_MS).flatMap {
                        transfer.communicator.waitResult(cmd, frame.pdu.commandType, TIMEOUT_MS)
                    }
                }
                .ignoreElements()
                .andThen(Single.defer {
                    if (mode == TherapyParamMode.OTHER_TPAS) {
                        sendThrillEvaluateUserId(transfer)
                    } else Single.just(transfer)
                })
                .map { PostTherapyResult(true, device?.name().orEmpty(), it.data.clockCount) }
        } }

    private fun channelsOf(detail: TherapyDetail) = buildList {
        if (detail.hasChannelA) add(detail.getByChannel(ChannelName.CHANNEL_A))
        if (TherapyCompact.hasChannelB(detail)) add(TherapyCompact.getChannel(detail, ChannelName.CHANNEL_B))
        if (detail.hasChannelC) add(detail.getByChannel(ChannelName.CHANNEL_C))
        if (detail.hasChannelD) add(detail.getByChannel(ChannelName.CHANNEL_D))
    }

    private fun description(channel: ChannelDetail): SDU {
        val header = byteArrayOf(1, channel.channelName.toByte())
        val text = channel.partDescription.orEmpty()
        val index = ChannelBodyPartRepository.getIndexByDescription(text) ?: 0
        return SDU.create(cmd, THERAPY.TYPE_CHANNEL_DESC, header + index.toByte())
    }

    private fun sendThrillEvaluateUserId(transfer: Transfer): Single<Transfer> {
        val user = transfer.data.thrillEvaluatePatientId ?: 0
        val payload = ByteUtil.convertIntToBytesBigEndian(user.toInt() and 0xff)
        val command = ICHospitalProtocol.THRILL.CMD
        val type = ICHospitalProtocol.THRILL.TYPE_SET_USER
        return transfer.communicator.write(SDU.create(command, type, payload), TIMEOUT_MS)
            .flatMap { transfer.communicator.waitResult(command, type, 1000) }
            .map { response ->
                response.requireSuccess()
                val bytes = response.pdu.data
                transfer.data.clockCount = ByteUtil.getIntFromBytesLittleEndian(bytes[3], bytes[2], bytes[1], bytes[0])
                transfer
            }
    }
}
