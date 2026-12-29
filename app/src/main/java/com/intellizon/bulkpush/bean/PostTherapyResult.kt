package com.intellizon.bulkpush.bean

/**
 * Classname: PostTherapyResult </p>
 * Description: TODO </p>
 * Created by Lenovo on 2025/4/2.
 */
data class PostTherapyResult constructor(
    val success: Boolean,
    val deviceName:String,
    val pushThrillEvaluateClock:Int? = null,
    val pushThrillEvaluateRecordId:Long? = null
)
