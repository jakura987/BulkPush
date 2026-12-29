package com.intellizon.bulkpush.communication.impl.protocol

import com.intellizon.bulkpush.bean.TherapyDetailDto
import com.intellizon.bulkpush.communication.operation.PostAndSaveTherapyOperation
import com.intellizon.bulkpush.communication.operation.PostTherapyOperation
import com.intellizon.bulkpush.communication.protocol.ICHospitalProtocol
import com.intellizon.bulkpush.transport.communication.impl.AbsCommunicationProtocol
import java.util.concurrent.TimeUnit

class CommunicationProtocolV1 : AbsCommunicationProtocol(), ICHospitalProtocol {
    override fun postTherapy(dto: TherapyDetailDto) =
        communicator.handle(PostTherapyOperation(), dto).timeout(10, TimeUnit.SECONDS)

    override fun saveTherapy(dto: TherapyDetailDto) =
        communicator.handle(PostAndSaveTherapyOperation(), dto).timeout(10, TimeUnit.SECONDS)
}
