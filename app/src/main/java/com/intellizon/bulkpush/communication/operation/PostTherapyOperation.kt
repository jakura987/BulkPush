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
import com.intellizon.bulkpush.transport.communication.error.CommunicateError
import com.intellizon.bulkpush.utils.ByteUtil
import io.reactivex.Observable
import io.reactivex.ObservableTransformer
import io.reactivex.Single

private typealias Transfer = CommunicateBundle<TherapyDetailDto>

internal class FrameTimeout(val stage: String, val waitedMs: Int, cause: Throwable) : Exception(cause)

/** 一代单方案发送。普通推送和推送并保存仅主命令不同。 */
open class PostTherapyOperation :
    Device.Operation<TherapyDetailDto, PostTherapyResult>() {
    open val cmd: Byte = THERAPY.CMD
    private val coder = TherapyCoderV1()

    private companion object {
        const val WRITE_TIMEOUT_MS = 200
        const val ACK_TIMEOUT_MS = 500
        const val SAVE_GRACE_MS = 1200 - ACK_TIMEOUT_MS
        const val PAGE_BYTES = 29
    }

    override fun execution(): ObservableTransformer<Transfer, PostTherapyResult> =
        ObservableTransformer { upstream -> upstream.concatMapSingle { transfer ->
            val detail = transfer.data.therapyDetail
            val device = transfer.communicator.boundDevice()
            val mode = TherapyParamMode.create(detail.mode, detail.subMode)
            val channels = channelsOf(detail)

            // concatMapSingle 只在上一个包的应答完成后才启动下一次写入。
            val frames = buildList {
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
                    add("名称第${page + 1}包" to SDU.create(cmd, THERAPY.TYPE_NAME, payload))
                }
                add("基础参数" to SDU.create(cmd, THERAPY.TYPE_BASIC, coder.encodeBasicSettings(detail)))
                for (channel in channels) {
                    val label = "通道${'A' + (channel.channelName - 1)}"
                    add("${label}参数" to SDU.create(cmd, THERAPY.TYPE_CHANNEL, coder.encodeChannel(mode, channel)))
                    add("${label}部位描述" to description(channel))
                }
            }
            Observable.fromIterable(frames)
                .concatMapSingle { (stage, frame) ->
                    val type = frame.pdu.commandType
                    val lastSave = cmd == THERAPY.CMD_SAVE && frame === frames.last().second
                    transfer.communicator.write(frame, WRITE_TIMEOUT_MS).flatMap {
                        // 仅延长最后一帧的应答等待，绝不重新写入或跳过确认。
                        val ack = transfer.communicator.waitResult(cmd, type, ACK_TIMEOUT_MS)
                        ack.onErrorResumeNext { error ->
                            if (lastSave && error is CommunicateError.Timeout) {
                                transfer.communicator.waitResult(cmd, type, SAVE_GRACE_MS)
                            } else Single.error(error)
                        }.onErrorResumeNext { error ->
                            val waited = ACK_TIMEOUT_MS + if (lastSave) SAVE_GRACE_MS else 0
                            Single.error(if (error is CommunicateError.Timeout) FrameTimeout(stage, waited, error) else error)
                        }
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
        return transfer.communicator.write(SDU.create(command, type, payload), WRITE_TIMEOUT_MS)
            .flatMap { transfer.communicator.waitResult(command, type, 1000) }
            .map { response ->
                response.requireSuccess()
                val bytes = response.pdu.data
                transfer.data.clockCount = ByteUtil.getIntFromBytesLittleEndian(bytes[3], bytes[2], bytes[1], bytes[0])
                transfer
            }
    }
}
