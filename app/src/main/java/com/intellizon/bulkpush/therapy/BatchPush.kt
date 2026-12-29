package com.intellizon.bulkpush.therapy

import com.intellizon.bulkpush.bean.PostTherapyResult
import com.intellizon.bulkpush.communication.operation.FrameTimeout
import com.intellizon.bulkpush.bluetooth.ConnectionQueue.Row
import com.intellizon.bulkpush.transport.communication.error.CommunicateError
import io.reactivex.Scheduler
import io.reactivex.Single
import io.reactivex.disposables.Disposable
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

internal fun List<Plan>.wholeDepartment(name: String, saved: Set<String>? = null) =
    filter { if (saved == null) name in it.departments else it.code in saved }

internal data class BatchStatus(val title: String, val message: String, val busy: Boolean)

/** 只在主线程推进。当前方案收到完整应答后才进入下一个方案。 */
internal class BatchPush(
    private val label: String,
    private val plans: List<Plan>,
    targets: List<Row>,
    private val scheduler: Scheduler,
    private val send: (String, Plan) -> Single<PostTherapyResult>,
    private val publish: (BatchStatus) -> Unit
) {
    private val devices = targets.distinctBy { it.address }
    private val results = mutableListOf<String>()
    private val disconnected = mutableSetOf<String>()
    private var confirmed = 0
    private var index = 0
    private var task: Disposable? = null
    private var finished = false
    private val current get() = devices[results.size]
    private val total = devices.size * plans.size

    fun start() {
        require(plans.isNotEmpty() && devices.isNotEmpty())
        next()
    }

    private fun next() {
        while (results.size < devices.size && current.address in disconnected) {
            record("已断开，未发送")
        }
        if (results.size == devices.size) return finish()
        val device = current
        val plan = plans[index]
        val step = "子机 ${results.size + 1}/${devices.size}    ${device.name}  ${device.address}"
        publish(BatchStatus("${label} · 推送中", "$step\n方案 ${index + 1}/${plans.size}    ${plan.code}  ${plan.detail.name}\n\n已确认 $confirmed / $total", true))
        val ready = if (index == 0) Single.just(0L) else Single.timer(2, TimeUnit.SECONDS, scheduler)
        task = ready.flatMap { send(device.address, plan) }.observeOn(scheduler)
            .subscribe({ result ->
                if (!result.success) return@subscribe fail("未确认保存")
                confirmed++
                index++
                if (index == plans.size) record("全部确认")
                next()
            }, { error ->
                fail(when (error) {
                    is TargetUnavailable -> "已断开，未发送"
                    is FrameTimeout -> "${error.stage}等待应答超时（${error.waitedMs} ms）"
                    is CommunicateError.Timeout -> "等待应答超时（${error.timeoutMs} ms）"
                    is TimeoutException -> "等待应答超时（单方案总时限）"
                    is CommunicateError.BusinessFail -> "子机返回错误"
                    else -> "通信失败"
                })
            })
    }

    private fun fail(reason: String) {
        record("${plans[index].code} $reason，已停止该机后续推送")
        next()
    }

    private fun record(reason: String) {
        results.add("${current.name}  ${current.address}\n已确认 $index/${plans.size} · $reason")
        index = 0
    }

    fun disconnected(address: String) {
        if (finished) return
        disconnected.add(address)
        if (address == current.address) {
            task?.dispose()
            fail("连接中断")
        }
    }

    fun stop(reason: String) {
        if (finished) return
        task?.dispose()
        record("${plans[index].code} $reason")
        while (results.size < devices.size) record("未发送")
        finish()
    }

    private fun finish() {
        finished = true
        val title = if (confirmed == total) "全部推送完成" else "推送未全部完成"
        val summary = "$label · 已确认 $confirmed / $total" +
            (if (confirmed < total) "\n应答未确认的方案可能已保存，请先核对子机，避免重复推送。" else "")
        publish(BatchStatus(title, summary + "\n\n" + results.joinToString("\n\n"), false))
    }
}
