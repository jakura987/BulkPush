package com.intellizon.bulkpush.compact

import com.intellizon.bulkpush.entity.ChannelDetail
import com.intellizon.bulkpush.entity.ChannelName
import com.intellizon.bulkpush.entity.TherapyDetail
import com.intellizon.bulkpush.entity.TherapyParamMode

/**
 * Classname: TherapyCompact </p>
 * Description: TODO </p>
 * Created by Lenovo on 2025/5/19.
 */
object TherapyCompact {
    fun hasChannelA(therapyDetail: TherapyDetail): Boolean {
        return therapyDetail.hasChannelA
    }

    fun hasChannelB(therapyDetail: TherapyDetail): Boolean {
        val paramMode = TherapyParamMode.create(therapyDetail.mode, therapyDetail.subMode)
        if (paramMode == TherapyParamMode.OTHER_TPAS || paramMode == TherapyParamMode.OTHER_TI || paramMode == TherapyParamMode.OTHER_ONWARD ) {
            //双通道方案
            return therapyDetail.hasChannelA
        }

        return therapyDetail.hasChannelB
    }

    fun hasChannelC(therapyDetail: TherapyDetail): Boolean {
        return therapyDetail.hasChannelC
    }

    fun hasChannelD(therapyDetail: TherapyDetail): Boolean {
        return therapyDetail.hasChannelD
    }

    fun getChannel(therapyDetail: TherapyDetail, channelName: Int): ChannelDetail {
        val paramMode = TherapyParamMode.create(therapyDetail.mode, therapyDetail.subMode)
        if (paramMode == TherapyParamMode.OTHER_TPAS && channelName == ChannelName.CHANNEL_B) {
            val channelA = therapyDetail.getByChannel(ChannelName.CHANNEL_A)
            val channelB = channelA.copy(channelName = ChannelName.CHANNEL_B)
            therapyDetail.channelB = channelB
        }

        if (paramMode == TherapyParamMode.OTHER_ONWARD && channelName == ChannelName.CHANNEL_B) {
            val channelA = therapyDetail.getByChannel(ChannelName.CHANNEL_A)
            val channelB = channelA.copy(channelName = ChannelName.CHANNEL_B)
            therapyDetail.channelB = channelB
        }

        return therapyDetail.getByChannel(channelName)
    }
}
