package com.intellizon.bulkpush.communication.protocol.v1

import com.intellizon.bulkpush.communication.protocol.AbsTherapyCoder.Companion.channelFlag
import com.intellizon.bulkpush.entity.ChannelDetail
import com.intellizon.bulkpush.utils.unsignedInt

/**
 * Classname: TpasChannelCoderV1 </p>
 * Description: 震颤 通道序列化和反序列化 </p>
 * Created by Lenovo on 2025/3/25.
 */
class TpasChannelCoderV1:IChannelCoderV1 {
    /**
     *数据段  	byte    C-震颤
     *方案编号	0       方案编号+通道标识
     *波形	    1       0x00双向方波
     *电流强度	2       电流强度整数部分
     *	        3       电流强度小数部分，1位有效数字
     *脉宽	    4       0x00不适用
     *	        5
     *脉宽间隔	6       脉宽间隔值，步长1us，业务值50
     *频率类型	7       0x00
     *频率 最小值	8       业务值150
     *	        9
     *频率 最大值	10      业务值150
     *	        11
     *时间A	    12      0x00 （不适用参数）
     *	        13
     *时间B	    14      0x00 （不适用参数）
     *	        15
     *工作时间	16      0x00
     *	        17
     *休息时间	18      0x00
     *	        19
     *治疗时间	20      [1,99]
     *
     * */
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
        0x00,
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

        // ================== 新增：固定写死 ==================
        // 21 脉宽(负) 高8位：固定 300us = 0x012C
        0x01,
        // 22 脉宽(负) 低8位
        0x2C,
        // 23 时区 高8位：固定 50us = 0x0032
        0x00,
        // 24 时区 低8位
        0x32,

    )

    override fun decodeChannel(bytes: ByteArray): ChannelDetail = ChannelDetail(
        channelName = bytes[0].unsignedInt().channelFlag(),
        waveform = bytes[1].unsignedInt(),
        presetIntensity = bytes[2].unsignedInt(),
        width = bytes[4].unsignedInt().shl(8).or(bytes[5].unsignedInt()),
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
