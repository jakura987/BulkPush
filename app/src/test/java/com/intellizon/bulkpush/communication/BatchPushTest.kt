package com.intellizon.bulkpush.communication

import com.intellizon.bulkpush.bean.PostTherapyResult
import com.intellizon.bulkpush.bluetooth.ConnectionQueue.Row
import com.intellizon.bulkpush.bluetooth.ConnectionQueue.State
import com.intellizon.bulkpush.therapy.BatchPush
import com.intellizon.bulkpush.therapy.BatchStatus
import com.intellizon.bulkpush.therapy.readPlans
import com.intellizon.bulkpush.therapy.wholeDepartment
import io.reactivex.Single
import io.reactivex.schedulers.TestScheduler
import io.reactivex.subjects.SingleSubject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class BatchPushTest {
    private val clock = TestScheduler()
    private val group = readPlans { File("src/main/assets", it).bufferedReader() }.wholeDepartment("康复科")
    private val devices = listOf("A", "B", "C").map { Row(it, "cc", State.READY) }
    private val calls = mutableListOf<String>()
    private lateinit var status: BatchStatus
    private val ok = PostTherapyResult(true, "cc")

    private fun runBatch(response: (String) -> Single<PostTherapyResult>) =
        BatchPush("康复科", group, listOf(devices[0], devices[2], devices[0]), clock, { address, plan ->
            calls.add("$address-${plan.code}")
            response(address)
        }) { status = it }.also { it.start() }

    @Test fun singlePlanWaitsForEachSelectedDeviceAndSkipsUnselectedPeers() {
        val plan = group.last()
        val first = SingleSubject.create<PostTherapyResult>()
        BatchPush(plan.detail.name, listOf(plan), listOf(devices[0], devices[2]), clock, { address, sent ->
            assertSame(plan, sent)
            calls.add(address)
            if (address == "A") first else Single.just(ok)
        }) { status = it }.start()
        clock.triggerActions()
        assertEquals(listOf("A"), calls)
        first.onSuccess(ok)
        clock.triggerActions()
        assertEquals(listOf("A", "C"), calls)
        assertFalse(status.busy)
        assertTrue(status.message.contains("2 / 2"))
    }

    @Test fun singlePlanContinuesOnNextSelectedDeviceAfterDisconnect() {
        val plan = group.first()
        val batch = BatchPush(plan.detail.name, listOf(plan), devices.take(2), clock, { address, _ ->
            calls.add(address)
            if (address == "A") Single.never() else Single.just(ok)
        }) { status = it }
        batch.start()
        batch.disconnected("A")
        clock.triggerActions()
        assertEquals(listOf("A", "B"), calls)
        assertFalse(status.busy)
        assertTrue(status.message.contains("1 / 2"))
    }

    @Test fun wholeDepartmentIsSerialAndOnlySelectedAddressesReceiveIt() {
        val first = SingleSubject.create<PostTherapyResult>()
        runBatch { if (calls.size == 1) first else Single.just(ok) }
        clock.advanceTimeBy(1, TimeUnit.MINUTES)
        assertEquals(listOf("A-L001"), calls)
        first.onSuccess(ok)
        clock.advanceTimeBy(1999, TimeUnit.MILLISECONDS)
        assertEquals(1, calls.size)
        clock.advanceTimeBy(3, TimeUnit.MINUTES)
        assertEquals(30, group.size)
        assertEquals(8, group.count { !it.low })
        assertEquals(listOf("A", "C").flatMap { address -> group.map { "$address-${it.code}" } }, calls)
        assertFalse(status.busy)
        assertTrue(status.message.contains("60 / 60"))
    }

    @Test fun timeoutStopsOnlyFailedDevice() {
        runBatch { if (calls.size == 2) Single.error(TimeoutException()) else Single.just(ok) }
        clock.advanceTimeBy(3, TimeUnit.MINUTES)
        assertEquals(2, calls.count { it.startsWith("A-") })
        assertEquals(30, calls.count { it.startsWith("C-") })
        assertTrue(status.message.contains("L002 等待应答超时"))
        assertTrue(status.message.contains("31 / 60"))
    }

    @Test fun disconnectedDeviceIsNotRetriedOrReplaced() {
        val batch = runBatch { Single.never() }
        batch.disconnected("C")
        batch.disconnected("A")
        clock.advanceTimeBy(3, TimeUnit.MINUTES)
        assertEquals(listOf("A-L001"), calls)
        assertFalse(status.busy)
        assertTrue(status.message.contains("0 / 60"))
    }

    @Test fun stopCancelsPendingSends() {
        val batch = runBatch { Single.just(ok) }
        clock.triggerActions()
        batch.stop("已手动停止")
        clock.advanceTimeBy(3, TimeUnit.MINUTES)
        assertEquals(listOf("A-L001"), calls)
        assertFalse(status.busy)
        assertTrue(status.message.contains("1 / 60"))
    }
}
