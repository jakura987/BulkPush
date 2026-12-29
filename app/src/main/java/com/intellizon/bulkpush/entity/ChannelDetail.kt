package com.intellizon.bulkpush.entity

import androidx.annotation.IntDef
import androidx.annotation.IntRange
import androidx.annotation.Keep
import java.io.Serializable

/**
 * Classname: ChannelDetail </p>
 *
 * Description: a row of one channel in [TherapyDetail]  </p>
 *
 * Created by Lenovo on 2024/8/19.
 */
@Keep
data class ChannelDetail constructor(
    val therapyId: Long,
    @field:ChannelName
    val channelName: Int,
    @field:Waveform
    var waveform: Int,
    @field:IntRange(from = 0, to = 100)
    val presetIntensity: Int? = null, // 0-100 MA

    @field:WidthRange(
        basic = IntRange(from = 10, to = 1000),
        symmetric_modulated = IntRange(from = 80, to = 1000),
        tens_modulated = IntRange(from = 80, to = 1000),
    )
    val width: Int? = null, // 10-1000 us

    @field:FrequencyType
    val frequencyType: Int,

    @field:FrequencyRange(
        symmetric = IntRange(from = 1, to = 250),
        tens = IntRange(from = 1, to = 100),
        modulation = IntRange(from = 0, to = 150),
        carrier = IntRange(from = 1000, to = 10_000)
    )
    val frequencyMin: Int? = null, // Hz

    @field:FrequencyRange(
        symmetric = IntRange(from = 1, to = 250),
        tens = IntRange(from = 1, to = 100),
        modulation = IntRange(from = 0, to = 150),
        carrier = IntRange(from = 1000, to = 10_000)
    )
    val frequencyMax: Int? = null, // Hz

    @field:IntRange(from = 0, to = 5000)
    @field:Milliseconds
    val riseTime: Int? = null, // 0-5s

    @field:IntRange(from = 0, to = 5000)
    @field:Milliseconds
    val fallTime: Int? = null, // 0-5s

    @field:IntRange(from = 0, to = 60)
    val restTime: Int? = null, // s

    @field:IntRange(from = 0, to = 60)
    val sustainTime: Int? = null, // s

    // ★ 新增：延时时间（落库）
    @field:IntRange(from = 0, to = 60)
    val delayTime: Int? = null, // s

    @field:IntRange(from = 1, to = 99)
    val totalTime: Int? = null, // 1-99 min

    val partDescription: String? = null, //治疗部位描述

    @field:SubModeInOther
    val subMode: Int? = null, // 其他类型的子类型，实际存储在Therapy级
    val tremorFrequency: Int? = null, // 震颤频率，实际存储在Therapy级
    val frequencyShift: Int? = null,  // 频差周期，实际存储在Therapy级

    val tiLoadFreq: Int? = null,  //ti 载波频率,todo 需要存储

    val customMark: Long? = null, // 仅用于外部标记，不存库
) : Serializable {
    constructor(
        therapyId: Long,
        channelName: Int,
        waveform: Int,
        presetIntensity: Int? = null, // 0-100 MA
        width: Int? = null, // 20-500 us
        frequencyType: Int,
        frequencyMin: Int? = null, // 0-160Hz
        frequencyMax: Int? = null, // 0-160Hz
        riseTime: Int? = null, // 0-10s unit ms
        fallTime: Int? = null, // 0-10s unit ms
        restTime: Int? = null, // 0-60s
        sustainTime: Int? = null, // 0-10s
        delayTime: Int? = null,   // ★ 新增
        totalTime: Int? = null, // 1-60 min
        partDescription: String? = null, //治疗部位描述
    ) :
            this(
                therapyId = therapyId,
                channelName = channelName,
                waveform = waveform,
                presetIntensity = presetIntensity,
                width = width,
                frequencyType = frequencyType,
                frequencyMin = frequencyMin,
                frequencyMax = frequencyMax,
                riseTime = riseTime,
                fallTime = fallTime,
                restTime = restTime,
                sustainTime = sustainTime,
                delayTime = delayTime,
                totalTime = totalTime,
                partDescription = partDescription.takeUnless { it.isNullOrEmpty() }?: DEFAULT_BODY_PART,
                subMode = null,
            )

    companion object {
        const val MASK_VO_INITIAL: Long = 0b00000001 shl 0
        const val MASK_VO_NEW: Long = 0b00000001 shl 1
        const val MASK_VO_CLEAR: Long = 0b00000001 shl 2

        const val DEFAULT_BODY_PART = "根据具体治疗情况及身体部位进行选择"

        fun createDefault(
            therapyId: Long,
            channelName: Int,
        ): ChannelDetail =
            ChannelDetail(
                therapyId = therapyId,
                channelName = channelName,
                waveform = Waveform.BIPHASIC_SQUARE,
                presetIntensity = 0,
                frequencyType = FrequencyType.CONSTANT_FREQUENCY,
            )
    }

    var rid: Long = 0
}

@IntDef(
    Waveform.BIPHASIC_SQUARE,
    Waveform.UNIPHASIC_SQUARE,
    Waveform.TRIANGLE,
    Waveform.SINE,
    Waveform.TENS,
)
annotation class Waveform {
    companion object {
        /**
         * 双相方波
         * */
        const val BIPHASIC_SQUARE: Int = 0x00

        /**
         * 单相方波
         * */
        const val UNIPHASIC_SQUARE: Int = 0x01

        /**
         * 三角波
         * */
        const val TRIANGLE: Int = 0x02

        /**
         * 正弦波
         * */
        const val SINE: Int = 0x03

        /**
         * TENS
         * */
        const val TENS: Int = 0x04

        fun from(value: Int): String =
            when (value) {
                BIPHASIC_SQUARE -> "双相方波"
                UNIPHASIC_SQUARE -> "单相方波"
                TRIANGLE -> "三角波"
                SINE -> "正弦波"
                TENS -> "不对称双相波"
                else -> "未知波形"
            }
    }
}

annotation class WidthRange(
    val basic: IntRange,
    //对称双相方波
    val symmetric_modulated: IntRange,
    //不对称双相波
    val tens_modulated: IntRange,
)

annotation class FrequencyRange(
    //对称双相方波
    val symmetric: IntRange,
    //不对称双相波
    val tens: IntRange,
    //调制频率
    val modulation: IntRange,
    //载波频率
    val carrier: IntRange
)

@IntDef(
    FrequencyType.CONSTANT_FREQUENCY,
    FrequencyType.VARIABLE_FREQUENCY,
    FrequencyType.ALTERNATING_FREQUENCY
)
annotation class FrequencyType {
    companion object {
        /**
         * 恒定频率
         * */
        const val CONSTANT_FREQUENCY: Int = 0b00

        /**
         * 变频刺激
         * */
        const val VARIABLE_FREQUENCY: Int = 0b01

        /**
         * 高低交替
         */
        const val ALTERNATING_FREQUENCY: Int = 0b10




    }
}

@IntDef(
    ChannelName.CHANNEL_A,
    ChannelName.CHANNEL_B,
    ChannelName.CHANNEL_C,
    ChannelName.CHANNEL_D,
)
annotation class ChannelName {
    companion object {
        const val CHANNEL_A: Int = 1
        const val CHANNEL_B: Int = 2
        const val CHANNEL_C: Int = 3
        const val CHANNEL_D: Int = 4

        fun from(value: Int): String =
            when (value) {
                CHANNEL_A -> "通道A"
                CHANNEL_B -> "通道B"
                CHANNEL_C -> "通道C"
                CHANNEL_D -> "通道D"
                else -> "未知通道"
            }
    }
}

annotation class Milliseconds


@IntDef(SubModeInOther.SUB_MODE_TPAS, SubModeInOther.SUB_MODE_TI, SubModeInOther.SUB_MODE_TENS, SubModeInOther.SUB_MODE_ONWARD)
annotation class SubModeInOther {
    companion object {
        /**
         * 其它-TPAS 震颤
         * */
        const val SUB_MODE_TPAS: Int = 0x00

        /**
         * 其他-TI 干扰波
         * */
        const val SUB_MODE_TI: Int = 0x01

        /**
         * 其它-TENS
         * */
        const val SUB_MODE_TENS: Int = 0x02

        /**
         * 其他-Onward
         */
        const val SUB_MODE_ONWARD: Int = 0x03

        fun toName(subMode: Int?): String = when (subMode) {
            SUB_MODE_TPAS -> "TPAS 模式"
            SUB_MODE_TI   -> "TI 模式"
            SUB_MODE_TENS -> "TENS 模式"
            SUB_MODE_ONWARD -> "Onward 模式"
            else          -> "未知子模式"
        }
    }
}
