package com.intellizon.bulkpush.therapy

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.intellizon.bulkpush.entity.ChannelDetail
import com.intellizon.bulkpush.entity.ChannelName
import com.intellizon.bulkpush.entity.TherapyDetail
import com.intellizon.bulkpush.entity.TherapyMode

@Keep
internal class MiddleFreqTherapyDto(
    val index: Int,
    val mode: Int,
    val name: String,
    val departments: List<String>?,
    val channels: List<Channel>
) {
    @Keep
    class Channel(
        val waveform: Int?,
        @SerializedName("frequency_type") val frequencyType: Int?,
        @SerializedName("frequency_min") val frequencyMin: Int?,
        @SerializedName("frequency_max") val frequencyMax: Int?,
        @SerializedName("total_time") val totalTime: Int?,
        @SerializedName("sustain_time") val sustainTime: Int?,
        @SerializedName("rest_time") val restTime: Int?,
        @SerializedName("body_part") val bodyPart: String
    ) {
        fun toChannelDetail(number: Int) = ChannelDetail(
            therapyId = 0,
            channelName = number,
            waveform = requireNotNull(waveform),
            frequencyType = requireNotNull(frequencyType),
            frequencyMin = requireNotNull(frequencyMin),
            frequencyMax = requireNotNull(frequencyMax),
            totalTime = requireNotNull(totalTime),
            sustainTime = requireNotNull(sustainTime),
            restTime = restTime,
            partDescription = requireNotNull(bodyPart)
        )
    }

    fun toTherapyDetail(): TherapyDetail {
        require(index > 0 && mode == TherapyMode.MIDDLE && name.isNotBlank() && channels.size in 1..4)
        return TherapyDetail(
            name = name,
            mode = mode,
            hasChannelA = true,
            hasChannelB = channels.size > 1,
            hasChannelC = channels.size > 2,
            hasChannelD = channels.size > 3,
            isBuildIn = true
        ).apply {
            channelA = channels[0].toChannelDetail(ChannelName.CHANNEL_A)
            if (hasChannelB) channelB = channels[1].toChannelDetail(ChannelName.CHANNEL_B)
            if (hasChannelC) channelC = channels[2].toChannelDetail(ChannelName.CHANNEL_C)
            if (hasChannelD) channelD = channels[3].toChannelDetail(ChannelName.CHANNEL_D)
        }
    }
}
