package com.intellizon.bulkpush.therapy

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.intellizon.bulkpush.entity.ChannelDetail
import com.intellizon.bulkpush.entity.ChannelName
import com.intellizon.bulkpush.entity.FrequencyType
import com.intellizon.bulkpush.entity.TherapyDetail
import com.intellizon.bulkpush.entity.TherapyMode

/**
 * 低频治疗方案核心数据类
 * @param index 序号
 * @param mode 治疗模式（使用TherapyMode中的常量）
 * @param name 方案名称
 * @param channels 频道列表，每个频道包含波形、频率、宽度、刺激时间、休息时间、上升时间、下降时间、总时间、治疗部位
 */
@Keep
data class LowFreqTherapyDto(
    @SerializedName("index")
    val index: Int,

    @SerializedName("mode")
    val mode: Int,

    @SerializedName("name")
    val name: String,
    val departments: List<String>?,

    @SerializedName("channels")
    val channels: ArrayList<LFChannelDto>,
) {
    /**
     * @param waveform 波形类型（使用Waveform中的常量）
     * @param frequency 频率参数（原始字符串）
     * @param width 波宽（单位μs）
     * @param stimulationTime 刺激时间（秒）
     * @param restTime 休息时间（秒）
     * @param riseTime 波升时间（秒）
     * @param fallTime 波降时间（秒）
     * @param totalTime 总治疗时间（分钟）
     * @param bodyPart 治疗部位描述
     * */
    @Keep
    data class LFChannelDto(
        @SerializedName("waveform")
        val waveform: Int,

        @SerializedName("frequency")
        val frequency: Int,

        @SerializedName("width")
        val width: Int,

        @SerializedName("stimulation_time")
        val stimulationTime: Int?,

        @SerializedName("rest_time")
        val restTime: Int?,

        @SerializedName("rise_time")
        val riseTime: Int?,

        @SerializedName("fall_time")
        val fallTime: Int?,

        @SerializedName("total_time")
        val totalTime: Int,

        @SerializedName("body_part")
        val bodyPart: String
    )
}

fun LowFreqTherapyDto.toTherapyDetail(): TherapyDetail {
    val ret = TherapyDetail(
        name = this.name,
        mode = TherapyMode.LOW_FREQUENCY,
        hasChannelA = channels.size > 0,
        hasChannelB = channels.size > 1,
        hasChannelC = channels.size > 2,
        hasChannelD = channels.size > 3,
        //isBuildIn = false
        isBuildIn = true
    )
    if (channels.size > 0) {
        ret.channelA = channels[0].toChannelDetail(ChannelName.CHANNEL_A)
    }
    if (channels.size > 1) {
        ret.channelB = channels[1].toChannelDetail(ChannelName.CHANNEL_B)
    }
    if (channels.size > 2) {
        ret.channelC = channels[2].toChannelDetail(ChannelName.CHANNEL_C)
    }
    if (channels.size > 3) {
        ret.channelD = channels[3].toChannelDetail(ChannelName.CHANNEL_D)
    }
    return ret
}

fun LowFreqTherapyDto.LFChannelDto.toChannelDetail(@ChannelName channelName: Int): ChannelDetail {
    return ChannelDetail(
        therapyId = 0,
        channelName = channelName,
        waveform = waveform,
        width = width,
        frequencyType = FrequencyType.CONSTANT_FREQUENCY,
        frequencyMin = frequency,
        frequencyMax = frequency,
        riseTime = riseTime?.times(1000), //单位 ms
        fallTime = fallTime?.times(1000), //单位 ms
        restTime = restTime,
        sustainTime = stimulationTime,
        totalTime = totalTime,
        partDescription = bodyPart
    )
}
