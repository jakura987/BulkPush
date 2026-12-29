package com.intellizon.bulkpush.exception

/**
 * Classname: ParamaterError </p>

 * Created by Lenovo on 2024/10/25.
 */
class ParameterError(
    cause: Throwable,
) : Exception("参数处理错误", cause)
