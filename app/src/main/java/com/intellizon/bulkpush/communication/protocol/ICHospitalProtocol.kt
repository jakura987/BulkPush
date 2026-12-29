package com.intellizon.bulkpush.communication.protocol

import com.intellizon.bulkpush.bean.PostTherapyResult
import com.intellizon.bulkpush.bean.TherapyDetailDto
import com.intellizon.bulkpush.transport.communication.ICommunicationProtocol
import io.reactivex.Single

interface ICHospitalProtocol : ICommunicationProtocol {
    object THERAPY {
        const val CMD: Byte = 0x20
        const val CMD_SAVE: Byte = 0x22
        const val TYPE_NAME: Byte = 0x10
        const val TYPE_BASIC: Byte = 0x11
        const val TYPE_CHANNEL: Byte = 0x12
        const val TYPE_CHANNEL_DESC: Byte = 0x13
    }

    object THRILL {
        const val CMD: Byte = 0x40
        const val TYPE_SET_USER: Byte = 0x10
    }

    object Visitor : ICommunicationProtocol.Visitor<ICHospitalProtocol>(ICHospitalProtocol::class.java)

    fun postTherapy(dto: TherapyDetailDto): Single<PostTherapyResult>
    fun saveTherapy(dto: TherapyDetailDto): Single<PostTherapyResult>
}
