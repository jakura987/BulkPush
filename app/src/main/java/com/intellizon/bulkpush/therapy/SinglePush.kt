package com.intellizon.bulkpush.therapy

import com.intellizon.bulkpush.bean.PostTherapyResult
import com.intellizon.bulkpush.bean.TherapyDetailDto
import io.reactivex.Single

/** 确认后只允许向所选地址发送。掉线时停止，不自动换机或重发。 */
internal fun <T> sendOne(
    address: String,
    plan: Plan,
    connected: () -> List<T>,
    addressOf: (T) -> String,
    save: (T, TherapyDetailDto) -> Single<PostTherapyResult>
): Single<PostTherapyResult> = Single.defer {
    val target = connected().singleOrNull { addressOf(it) == address }
        ?: return@defer Single.error(TargetUnavailable())
    save(target, TherapyDetailDto(plan.detail))
}

internal class TargetUnavailable : IllegalStateException("目标子机已断开")
