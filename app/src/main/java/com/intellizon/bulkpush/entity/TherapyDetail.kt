package com.intellizon.bulkpush.entity

import androidx.annotation.IntDef
import androidx.annotation.Keep
import com.google.gson.annotations.Until
import java.io.Serializable

/**
 * Classname: TherapyDetail </p>
 * Description:
 *
 * Created by Leobert on 2024/8/19.
 */
@Keep
data class TherapyDetail constructor(
    val name: String,
    @field:TherapyMode
    val mode: Int,

    /**
     * attention that: the mode won't be serialized in byte array,it should be parsed from [mode]
     * and encode information with [mode] when posting to stimulator.
     * */
    @field:SubModeInOther
    val subMode: Int = 0,

    /*
    * 震颤频率
    * */
    val tremorFrequency: Int = 0,

    val hasChannelA: Boolean = false,
    val hasChannelB: Boolean = false,
    val hasChannelC: Boolean = false,
    val hasChannelD: Boolean = false,
    val isDeleted: Boolean = false,
    /*
    * 频差周期
    * */
    val frequencyShift: Int = 0,
    val selectTimes: Int = 0,

    val isBuildIn: Boolean = false,
) : Serializable {
    var rid: Long = 0

    @Until(0.1)
    var channelA: ChannelDetail = ChannelDetail.createDefault(rid, ChannelName.CHANNEL_A)
        get() {
            return if (field.therapyId == rid) {
                field
            } else {
                field = field.copy(therapyId = rid)
                field
            }
        }

    @Until(0.1)
    var channelB: ChannelDetail = ChannelDetail.createDefault(rid, ChannelName.CHANNEL_B)
        get() {
            return if (field.therapyId == rid) {
                field
            } else {
                field = field.copy(therapyId = rid)
                field
            }
        }

    @Until(0.1)
    var channelC: ChannelDetail = ChannelDetail.createDefault(rid, ChannelName.CHANNEL_C)
        get() {
            return if (field.therapyId == rid) {
                field
            } else {
                field = field.copy(therapyId = rid)
                field
            }
        }

    @Until(0.1)
    var channelD: ChannelDetail = ChannelDetail.createDefault(rid, ChannelName.CHANNEL_D)
        get() {
            return if (field.therapyId == rid) {
                field
            } else {
                field = field.copy(therapyId = rid)
                field
            }
        }

    fun getByChannel(
        @ChannelName channel: Int,
    ): ChannelDetail =
        when (channel) {
            ChannelName.CHANNEL_A -> channelA
            ChannelName.CHANNEL_B -> channelB
            ChannelName.CHANNEL_C -> channelC
            ChannelName.CHANNEL_D -> channelD
            else -> throw IllegalArgumentException("unknown channel")
        }

    fun hasChannel(): Boolean = hasChannelA || hasChannelB || hasChannelC || hasChannelD

    fun maxTime(): Int =
        listOfNotNull(
            if (hasChannelA) channelA else null,
            if (hasChannelB) channelB else null,
            if (hasChannelC) channelC else null,
            if (hasChannelD) channelD else null,
        ).mapNotNull { it.totalTime }
            .maxOrNull() ?: 0

//     fun therapyHashCode(): Int {
//        var result = mode
//        result = 31 * result + subMode
//        result = 31 * result + tremorFrequency
//        result = 31 * result + hasChannelA.hashCode()
//        result = 31 * result + hasChannelB.hashCode()
//        result = 31 * result + hasChannelC.hashCode()
//        result = 31 * result + hasChannelD.hashCode()
//        result = 31 * result + isDeleted.hashCode()
//        result = 31 * result + frequencyShift
//        result = 31 * result + selectTimes
//        result = 31 * result + isBuildIn.hashCode()
//        result = 31 * result + rid.hashCode()
//        result = 31 * result + name.hashCode()
//        return result
//    }


}

@IntDef(
    TherapyMode.BASIC_TEST,
    TherapyMode.OTHER,
    TherapyMode.MIDDLE,
    TherapyMode.LOW_FREQUENCY,
)
annotation class TherapyMode {
    companion object {
        fun from(mode: Int): String =
            when (mode) {
//                NMES -> "NMES"
//                TENS -> "TENS"
                OTHER -> "其他"
                MIDDLE -> "中频"
                LOW_FREQUENCY -> "低频"
                else -> "UNKNOWN"
            }

        const val OTHER: Int = 0b0010
        const val MIDDLE: Int = 0b0011
        const val LOW_FREQUENCY: Int = 0b0100

        //非正常业务使用
        const val BASIC_TEST = 0xFF

        const val MODE_COUNT = 3

        val IN_USE = listOf(LOW_FREQUENCY, MIDDLE, OTHER)
    }
}

@IntDef(
    TherapyParamMode.MIDDLE_FREQ,
    TherapyParamMode.LOW_FREQ,
    TherapyParamMode.OTHER_TPAS,
    TherapyParamMode.OTHER_TI,
    TherapyParamMode.OTHER_TENS,
    TherapyParamMode.OTHER_ONWARD,
    TherapyParamMode.BASIC_TEST,
)
annotation class TherapyParamMode {
    companion object {
        const val MIDDLE_FREQ: Int = 0x03
        const val LOW_FREQ: Int = 0x04
        const val OTHER_TPAS: Int = 0x12
        const val OTHER_TI: Int = 0x22
        const val OTHER_TENS: Int = 0x32
        const val OTHER_ONWARD: Int = 0x42
        const val BASIC_TEST: Int = 0xFF

        @TherapyParamMode
        fun create(@TherapyMode mode: Int, @SubModeInOther subMode: Int): Int {
            return when (mode) {
                TherapyMode.MIDDLE -> MIDDLE_FREQ
                TherapyMode.LOW_FREQUENCY -> LOW_FREQ
                TherapyMode.OTHER -> when (subMode) {
                    SubModeInOther.SUB_MODE_TENS -> OTHER_TENS
                    SubModeInOther.SUB_MODE_TPAS -> OTHER_TPAS
                    SubModeInOther.SUB_MODE_TI -> OTHER_TI
                    SubModeInOther.SUB_MODE_ONWARD -> OTHER_ONWARD
                    else -> throw IllegalArgumentException("unknown sub mode")
                }

//                @SuppressLint("SwitchIntDef")
                TherapyMode.BASIC_TEST -> BASIC_TEST

                else -> throw IllegalArgumentException("unknown mode")
            }
        }

        fun parse(@TherapyParamMode mode: Int): Pair<Int, Int> {
            return when (mode) {
                MIDDLE_FREQ -> TherapyMode.MIDDLE to SubModeInOther.SUB_MODE_TPAS
                LOW_FREQ -> TherapyMode.LOW_FREQUENCY to SubModeInOther.SUB_MODE_TPAS
                OTHER_TPAS -> TherapyMode.OTHER to SubModeInOther.SUB_MODE_TPAS
                OTHER_TI -> TherapyMode.OTHER to SubModeInOther.SUB_MODE_TI
                OTHER_TENS -> TherapyMode.OTHER to SubModeInOther.SUB_MODE_TENS
                OTHER_ONWARD -> TherapyMode.OTHER to SubModeInOther.SUB_MODE_ONWARD
//                @SuppressLint("SwitchIntDef")
                BASIC_TEST -> TherapyMode.BASIC_TEST to 0x00
                else -> throw IllegalArgumentException("unknown mode")
            }
        }
    }
}
