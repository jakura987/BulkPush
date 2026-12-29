package com.intellizon.bulkpush.bean

import com.intellizon.bulkpush.entity.TherapyDetail

/**
 * Classname: TherapyDetailDto </p>
 * Description: TODO </p>
 * Created by Lenovo on 2025/4/2.
 */
data class TherapyDetailDto(val therapyDetail: TherapyDetail, val thrillEvaluatePatientId: Long? = null) {
    var clockCount: Int? = null
}
