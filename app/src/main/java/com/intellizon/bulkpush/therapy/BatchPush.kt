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

internal data class BatchStatus(
    val title: String,
    val summary: String,
    val rows: String,
    val busy: Boolean,
    val confirmed: Int,
    val total: Int
)

/** 所有状态变更都在主线程。每台设备占用一个名额，直到该机完成或失败。 */
internal class BatchPush(
    private val label: String,
    private val plans: List<Plan>,
    targets: List<Row>,
    private val scheduler: Scheduler,
    private val send: (String, Plan) -> Single<PostTherapyResult>,
    private val publish: (BatchStatus) -> Unit
) {
    private companion object {
        const val MAX_PARALLEL = 8
    }

    private enum class Phase { QUEUED, SENDING, WAITING, DONE }

    private class Job(val device: Row) {
        var phase = Phase.QUEUED
        var confirmed = 0
        var task: Disposable? = null
        var result = ""

        fun finish(reason: String) {
            phase = Phase.DONE
            result = reason
            task?.dispose()
            task = null
        }
    }

    private val jobs = targets.distinctBy { it.address }.map { Job(it) }
    private val total = jobs.size * plans.size

    fun start() {
        require(plans.isNotEmpty() && jobs.isNotEmpty())
        advance()
    }

    private fun advance() {
        val active = jobs.count { it.phase == Phase.SENDING || it.phase == Phase.WAITING }
        jobs.filter { it.phase == Phase.QUEUED }.take(MAX_PARALLEL - active).forEach(::sendNext)
        render()
    }

    private fun sendNext(job: Job) {
        val plan = plans[job.confirmed]
        job.phase = Phase.SENDING
        job.task = Single.defer { send(job.device.address, plan) }
            .observeOn(scheduler)
            .subscribe({ result ->
                if (!result.success) return@subscribe fail(job, "未确认保存")
                job.confirmed++
                if (job.confirmed == plans.size) {
                    job.finish("全部确认")
                    advance()
                } else {
                    job.phase = Phase.WAITING
                    job.task = scheduler.scheduleDirect({
                        sendNext(job)
                        render()
                    }, 2, TimeUnit.SECONDS)
                    render()
                }
            }, { error ->
                fail(job, when (error) {
                    is TargetUnavailable -> "已断开，未发送"
                    is FrameTimeout -> "${error.stage}等待应答超时（${error.waitedMs} ms）"
                    is CommunicateError.Timeout -> "等待应答超时（${error.timeoutMs} ms）"
                    is TimeoutException -> "等待应答超时（单方案总时限）"
                    is CommunicateError.BusinessFail -> "子机返回错误"
                    else -> "通信失败"
                })
            })
    }

    private fun fail(job: Job, reason: String) {
        job.finish("${plans[job.confirmed].code} $reason，已停止该机后续推送")
        advance()
    }

    fun disconnected(address: String) {
        val job = jobs.find { it.device.address == address && it.phase != Phase.DONE } ?: return
        when (job.phase) {
            Phase.QUEUED -> job.finish("已断开，未发送")
            Phase.WAITING -> job.finish("连接中断，已停止后续推送")
            Phase.SENDING -> return fail(job, "连接中断")
            Phase.DONE -> return
        }
        advance()
    }

    fun stop(reason: String) {
        if (jobs.all { it.phase == Phase.DONE }) return
        for (job in jobs) {
            when (job.phase) {
                Phase.QUEUED -> job.finish("未发送")
                Phase.WAITING -> job.finish(reason)
                Phase.SENDING -> job.finish("${plans[job.confirmed].code} $reason")
                Phase.DONE -> Unit
            }
        }
        render()
    }

    private fun render() {
        val confirmed = jobs.sumOf { it.confirmed }
        val busy = jobs.any { it.phase != Phase.DONE }
        val title = when {
            busy -> "$label · 推送中"
            confirmed == total -> "全部推送完成"
            else -> "推送未全部完成"
        }
        val summary = if (busy) "已确认 $confirmed / $total" else "$label · 已确认 $confirmed / $total"
        val warning = if (!busy && confirmed < total)
            "\n应答未确认的方案可能已保存，请先核对子机，避免重复推送。" else ""
        val rows = jobs.joinToString("\n\n") { job ->
            val state = when (job.phase) {
                Phase.QUEUED -> "排队中"
                Phase.SENDING -> "推送中 · ${plans[job.confirmed].code} ${plans[job.confirmed].title}"
                Phase.WAITING -> "等待下一方案 · ${plans[job.confirmed].code}"
                Phase.DONE -> job.result
            }
            "${job.device.name}  ${job.device.address}\n已确认 ${job.confirmed}/${plans.size} · $state"
        }
        publish(BatchStatus(title, "$summary$warning", rows, busy, confirmed, total))
    }
}
