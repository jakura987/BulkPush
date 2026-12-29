package com.intellizon.bulkpush.communication.protocol.v1

import com.intellizon.bulkpush.communication.protocol.AbsTherapyCoder
import com.intellizon.bulkpush.compact.TherapyCompact
import com.intellizon.bulkpush.entity.ChannelDetail
import com.intellizon.bulkpush.entity.ChannelName
import com.intellizon.bulkpush.entity.TherapyDetail
import com.intellizon.bulkpush.entity.TherapyMode
import com.intellizon.bulkpush.entity.TherapyParamMode
import com.intellizon.bulkpush.exception.ParameterError
import com.intellizon.bulkpush.utils.unsignedInt

/**
 * Classname: TherapyCoderV1 </p>
 * Created by Lenovo on 2024/10/22.
 */
class TherapyCoderV1 : AbsTherapyCoder() {

    companion object {
        val INSTANCE = TherapyCoderV1()
        const val VERSION  = 1
    }

    override val basicSettingLength: Int = 5

    override val channelLength: Int = 21

    private val lmFreqChannelCoderV1: IChannelCoderV1 = LMFreqChannelCoderV1()
//    @TODO("ti已经不符合V1的编码，可以直接移除")
//    private val tiChannelCoderV1: IChannelCoderV1 = TiChannelCoderV1()
    private val tpasChannelCoderV1: IChannelCoderV1 = TpasChannelCoderV1()
    private val tensChannelCoderV1: IChannelCoderV1 = TensChannelCoderV1()
    private val onwardsChannelCoderV1: IChannelCoderV1 = OnwardsChannelCoderV1()


    override fun encodeName(therapyDetail: TherapyDetail): ByteArray {
        val data = therapyDetail.name.toByteArray(Charsets.UTF_8).apply {
            if (size > maxNameBytes) {
                throw IllegalArgumentException("Name too long")
            }
        }
        return byteArrayOf(data.size.and(0xff).toByte()) + data
    }

    override fun encodeBasicSettings(therapyDetail: TherapyDetail): ByteArray {
        val paramMode = TherapyParamMode.create(therapyDetail.mode, therapyDetail.subMode).toByte()
        return byteArrayOf(
            // 00
            0x01,
            // 01
            paramMode,
            // 02
            encodeFlag(paramMode, therapyDetail),
            // 03
            therapyDetail.frequencyShift.and(0xff).toByte(),
            // 04
            0x00, // 震颤参数，不使用
        )
    }

    private fun encodeFlag(paramMode: Byte, therapyDetail: TherapyDetail): Byte {
        if (paramMode == TherapyParamMode.OTHER_TPAS.toByte() || paramMode == TherapyParamMode.OTHER_ONWARD.toByte()) {
            return (0b0001.or(0b0010)).toByte()
        }

        return 0x00.run {
            if (therapyDetail.hasChannelA) {
                this.or(0b0001)
            } else {
                this
            }
        }.run {
            if (therapyDetail.hasChannelB) {
                this.or(0b0010)
            } else {
                this
            }
        }.run {
            if (therapyDetail.hasChannelC) {
                this.or(0b0100)
            } else {
                this
            }
        }.run {
            if (therapyDetail.hasChannelD) {
                this.or(0b1000)
            } else {
                this
            }
        }.and(0xff).toByte()
    }

    private fun getChannelCoder(@TherapyParamMode mode: Int): IChannelCoderV1 {
        return when (mode) {
            TherapyParamMode.BASIC_TEST, TherapyParamMode.LOW_FREQ, TherapyParamMode.MIDDLE_FREQ -> lmFreqChannelCoderV1
            TherapyParamMode.OTHER_TPAS -> tpasChannelCoderV1
//            TherapyParamMode.OTHER_TI -> tiChannelCoderV1
            TherapyParamMode.OTHER_TENS -> tensChannelCoderV1
            TherapyParamMode.OTHER_ONWARD -> onwardsChannelCoderV1
            else -> throw IllegalArgumentException("模式不支持 ${javaClass.name}  TherapyParamMode: $mode")
        }
    }

    override fun encodeChannel(mode: Int, channelDetail: ChannelDetail): ByteArray {
        return getChannelCoder(mode).encodeChannel(channelDetail)
    }


    override fun decodeChannel(@TherapyMode mode: Int, bytes: ByteArray, bodyPart: String): ChannelDetail {
        return getChannelCoder(mode).decodeChannel(bytes)
    }


    override fun encode(therapyDetail: TherapyDetail): ByteArray {
        var ret = encodeName(therapyDetail) + encodeBasicSettings(therapyDetail)

        val paramMode = TherapyParamMode.create(therapyDetail.mode, therapyDetail.subMode)

        if (therapyDetail.hasChannelA) {
            ret += encodeChannel(paramMode, therapyDetail.channelA)
        }
        if (TherapyCompact.hasChannelB(therapyDetail)) {
            ret += encodeChannel(paramMode, TherapyCompact.getChannel(therapyDetail, ChannelName.CHANNEL_B))
        }
        if (therapyDetail.hasChannelC) {
            ret += encodeChannel(paramMode, therapyDetail.channelC)
        }
        if (therapyDetail.hasChannelD) {
            ret += encodeChannel(paramMode, therapyDetail.channelD)
        }
        return ret
    }

    override fun decode(bytes: ByteArray, reference: TherapyDetail?): TherapyDetail {
        try {
            val nameLength = bytes[0].toInt()
            val nameBytes = bytes.sliceArray(1..nameLength)
            val name = String(nameBytes, Charsets.UTF_8)
            val basicSettings = bytes.sliceArray(nameLength + 1..nameLength + 5)
            val hasA = basicSettings[2].unsignedInt().and(0b0001) != 0
            val hasB = basicSettings[2].unsignedInt().and(0b0010) != 0
            val hasC = basicSettings[2].unsignedInt().and(0b0100) != 0
            val hasD = basicSettings[2].unsignedInt().and(0b1000) != 0

            val paramMode = basicSettings[1].toInt()
            val (stimMode, subMode) = TherapyParamMode.parse(paramMode)
            val therapy = TherapyDetail(
                name = name,
                mode = stimMode,
                subMode = subMode,
                hasChannelA = hasA,
                hasChannelB = hasB,
                hasChannelC = hasC,
                hasChannelD = hasD,
                frequencyShift = basicSettings[3].toInt(),
            )

            var currentIndex = nameLength + 6

            if (hasA) {
                val channelA = decodeChannel(
                    mode = paramMode,
                    bytes = bytes.sliceArray(currentIndex..<currentIndex + channelLength),
                    bodyPart = reference?.channelA?.partDescription ?: ChannelDetail.DEFAULT_BODY_PART
                )
                therapy.channelA = channelA
                currentIndex += channelLength
            }
            if (hasB) {
                val channelB = decodeChannel(
                    mode = paramMode,
                    bytes = bytes.sliceArray(currentIndex..<currentIndex + channelLength),
                    bodyPart = reference?.channelB?.partDescription ?: ChannelDetail.DEFAULT_BODY_PART
                )
                therapy.channelB = channelB
                currentIndex += channelLength
            }
            if (hasC) {
                val channelC = decodeChannel(
                    mode = paramMode, bytes = bytes.sliceArray(currentIndex..<currentIndex + channelLength),
                    bodyPart = reference?.channelC?.partDescription ?: ChannelDetail.DEFAULT_BODY_PART
                )
                therapy.channelC = channelC
                currentIndex += channelLength
            }
            if (hasD) {
                val channelD = decodeChannel(
                    mode = paramMode, bytes = bytes.sliceArray(currentIndex..<currentIndex + channelLength),
                    bodyPart = reference?.channelD?.partDescription ?: ChannelDetail.DEFAULT_BODY_PART
                )
                therapy.channelD = channelD
                currentIndex += channelLength
            }

            return therapy
        } catch (e: Exception) {
            throw ParameterError(e)
        }
    }

    override val versionCode: Int = VERSION
}
