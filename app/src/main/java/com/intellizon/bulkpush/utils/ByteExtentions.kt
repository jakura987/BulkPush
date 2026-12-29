package com.intellizon.bulkpush.utils

/**
 * Classname: ByteExtentions </p>

 * Created by Lenovo on 2024/10/30.
 */
fun Byte.unsignedInt(): Int = ByteUtil.getUnSignedByte(this).toInt()
