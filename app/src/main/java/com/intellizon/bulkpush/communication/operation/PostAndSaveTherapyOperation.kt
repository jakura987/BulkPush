package com.intellizon.bulkpush.communication.operation

import com.intellizon.bulkpush.communication.protocol.ICHospitalProtocol

/**
 * Classname: PostAndSaveTherapyOperation </p>
 * Description: TODO </p>
 * Created by Lenovo on 2025/4/14.
 */
class PostAndSaveTherapyOperation : PostTherapyOperation() {
    override val cmd: Byte = ICHospitalProtocol.THERAPY.CMD_SAVE
}
