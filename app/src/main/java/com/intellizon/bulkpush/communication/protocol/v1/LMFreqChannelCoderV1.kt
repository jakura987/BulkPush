package com.intellizon.bulkpush.communication.protocol.v1

import com.intellizon.bulkpush.communication.protocol.AbsTherapyCoder.Companion.channelFlag
import com.intellizon.bulkpush.entity.ChannelDetail
import com.intellizon.bulkpush.utils.unsignedInt

/**
 * Classname: LMFreqChannelCoderV1 </p>
 * Description: 低频、中频 通道序列化和反序列化 </p>
 * Created by Lenovo on 2025/3/25.
 */
class LMFreqChannelCoderV1:IChannelCoderV1 {
    override fun encodeChannel(channelDetail: ChannelDetail): ByteArray = byteArrayOf(
        // 00
        0x10.or(
            0x01.shl(channelDetail.channelName - 1)
        ).and(0xff).toByte(),
        // 01
        channelDetail.waveform.and(0xff).toByte(),
        // 02 电流强度整数部分
        channelDetail.presetIntensity?.and(0xff)?.toByte() ?: 0x00,
        // 03 电流强度小数部分
        0x00,
        // 04 脉宽高8位
        channelDetail.width?.ushr(8)?.and(0xff)?.toByte() ?: 0x00,
        // 05 脉宽低8位
        channelDetail.width?.and(0xff)?.toByte() ?: 0x00,
        // 06 脉宽间隔
        //0x00,
        (channelDetail.delayTime ?: 0).and(0xff).toByte(),
        // 07 频率类型
        channelDetail.frequencyType.and(0xff).toByte(), // 频率类型
        // 08 频率最小值 高8位
        channelDetail.frequencyMin?.ushr(8)?.and(0xff)?.toByte() ?: 0x00,
        // 09 频率最小值 低8位
        channelDetail.frequencyMin?.and(0xff)?.toByte() ?: 0x00,
        // 10 频率最大值 高8位
        channelDetail.frequencyMax?.ushr(8)?.and(0xff)?.toByte() ?: 0x00,
        // 11 频率最大值 低8位
        channelDetail.frequencyMax?.and(0xff)?.toByte() ?: 0x00,
        // 12 波升时间 高8位 ms
        channelDetail.riseTime?.ushr(8)?.and(0xff)?.toByte() ?: 0x00,
        // 13 波升时间 低8位 ms
        channelDetail.riseTime?.and(0xff)?.toByte() ?: 0x00,
        // 14 波降时间 高8位 ms
        channelDetail.fallTime?.ushr(8)?.and(0xff)?.toByte() ?: 0x00,
        // 15 波降时间 低8位 ms
        channelDetail.fallTime?.and(0xff)?.toByte() ?: 0x00,
        // 16 工作时间
        channelDetail.sustainTime?.and(0xff)?.toByte() ?: 0x00,
        // 17 预留
        0x00,
        // 18 休息时间
        channelDetail.restTime?.and(0xff)?.toByte() ?: 0x00,
        // 19 预留
        0x00,
        // 20 治疗时间
        channelDetail.totalTime?.and(0xff)?.toByte() ?: 0x00,
    )

    override fun decodeChannel(bytes: ByteArray): ChannelDetail = ChannelDetail(
        channelName = bytes[0].unsignedInt().channelFlag(),
        waveform = bytes[1].unsignedInt(),
        presetIntensity = bytes[2].unsignedInt(),
        width = bytes[4].unsignedInt().shl(8).or(bytes[5].unsignedInt()),
        delayTime = bytes[6].unsignedInt(),
        frequencyType = bytes[7].unsignedInt(),
        frequencyMin = bytes[8].unsignedInt().shl(8).or(bytes[9].unsignedInt()),
        frequencyMax = bytes[10].unsignedInt().shl(8).or(bytes[11].unsignedInt()),
        riseTime = bytes[12].unsignedInt().shl(8).or(bytes[13].unsignedInt()),
        fallTime = bytes[14].unsignedInt().shl(8).or(bytes[15].unsignedInt()),
        sustainTime = bytes[16].unsignedInt(),
        restTime = bytes[18].unsignedInt(),
        totalTime = bytes[20].unsignedInt(),
        therapyId = 0,
    )
}
