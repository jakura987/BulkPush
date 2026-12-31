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

    @Test fun singlePlanStartsSelectedDevicesTogetherAndSkipsUnselectedPeers() {
        val plan = group.last()
        val first = SingleSubject.create<PostTherapyResult>()
        BatchPush(plan.detail.name, listOf(plan), listOf(devices[0], devices[2]), clock, { address, sent ->
            assertSame(plan, sent)
            calls.add(address)
            if (address == "A") first else Single.just(ok)
        }) { status = it }.start()
        clock.triggerActions()
        assertEquals(listOf("A", "C"), calls)
        assertTrue(status.busy)
        assertEquals(1, status.confirmed)
        first.onSuccess(ok)
        clock.triggerActions()
        assertEquals(listOf("A", "C"), calls)
        assertFalse(status.busy)
        assertTrue(status.summary.contains("2 / 2"))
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
        assertTrue(status.summary.contains("1 / 2"))
    }

    @Test fun slowDeviceDoesNotBlockAnotherAndEachKeepsPlanOrder() {
        val first = SingleSubject.create<PostTherapyResult>()
        runBatch { if (calls.size == 1) first else Single.just(ok) }
        clock.advanceTimeBy(1, TimeUnit.MINUTES)
        assertEquals(listOf("A-L001"), calls.filter { it.startsWith("A-") })
        assertEquals(group.map { "C-${it.code}" }, calls.filter { it.startsWith("C-") })
        assertEquals(30, status.confirmed)
        first.onSuccess(ok)
        clock.advanceTimeBy(1999, TimeUnit.MILLISECONDS)
        assertEquals(31, calls.size)
        clock.advanceTimeBy(1, TimeUnit.MILLISECONDS)
        assertEquals("A-L002", calls.last())
        clock.advanceTimeBy(3, TimeUnit.MINUTES)
        assertEquals(group.map { "A-${it.code}" }, calls.filter { it.startsWith("A-") })
        assertEquals(60, calls.size)
        assertFalse(status.busy)
        assertTrue(status.summary.contains("60 / 60"))
    }

    @Test fun timeoutStopsOnlyFailedDevice() {
        runBatch { if (calls.last() == "A-L002") Single.error(TimeoutException()) else Single.just(ok) }
        clock.advanceTimeBy(3, TimeUnit.MINUTES)
        assertEquals(2, calls.count { it.startsWith("A-") })
        assertEquals(30, calls.count { it.startsWith("C-") })
        assertTrue(status.rows.contains("L002 等待应答超时"))
        assertTrue(status.summary.contains("31 / 60"))
    }

    @Test fun disconnectedDeviceIsNotRetriedOrReplaced() {
        val batch = runBatch { Single.never() }
        batch.disconnected("C")
        batch.disconnected("A")
        clock.advanceTimeBy(3, TimeUnit.MINUTES)
        assertEquals(listOf("A-L001", "C-L001"), calls)
        assertFalse(status.busy)
        assertTrue(status.summary.contains("0 / 60"))
    }

    @Test fun stopCancelsPendingSends() {
        val batch = runBatch { Single.just(ok) }
        clock.triggerActions()
        batch.stop("已手动停止")
        clock.advanceTimeBy(3, TimeUnit.MINUTES)
        assertEquals(listOf("A-L001", "C-L001"), calls)
        assertFalse(status.busy)
        assertTrue(status.summary.contains("2 / 60"))
    }

    @Test fun onlyEightDevicesStartAndQueuedDisconnectNeverSends() {
        val peers = ('A'..'K').map { Row(it.toString(), "cc", State.READY) }
        val replies = peers.associate { it.address to SingleSubject.create<PostTherapyResult>() }
        val batch = BatchPush("测试", group.take(1), peers, clock, { address, _ ->
            calls.add(address)
            replies.getValue(address)
        }) { status = it }
        batch.start()
        assertEquals(peers.take(8).map { it.address }, calls)
        assertTrue(status.rows.contains("排队中"))
        batch.disconnected("I")
        assertEquals(8, calls.size)
        replies.getValue("B").onSuccess(ok)
        clock.triggerActions()
        assertEquals("J", calls.last())
        batch.disconnected("C")
        assertFalse(replies.getValue("C").hasObservers())
        assertEquals(peers.filterNot { it.address == "I" }.map { it.address }, calls)
        replies.values.forEach { it.onSuccess(ok) }
        clock.triggerActions()
        assertFalse(status.busy)
        assertEquals(9, status.confirmed)
        assertEquals(11, status.total)
    }

    @Test fun stopCancelsInFlightAndQueuedDevices() {
        val peers = ('A'..'J').map { Row(it.toString(), "cc", State.READY) }
        val pending = SingleSubject.create<PostTherapyResult>()
        val batch = BatchPush("测试", group, peers, clock, { address, _ ->
            calls.add(address)
            pending
        }) { status = it }
        batch.start()
        batch.stop("已手动停止")
        assertFalse(pending.hasObservers())
        pending.onSuccess(ok)
        clock.advanceTimeBy(2, TimeUnit.MINUTES)
        assertEquals(peers.take(8).map { it.address }, calls)
        assertEquals(0, status.confirmed)
        assertFalse(status.busy)
    }

    @Test fun disconnectWhileWaitingCancelsOnlyThatTimer() {
        val batch = runBatch { Single.just(ok) }
        clock.triggerActions()
        batch.disconnected("A")
        clock.advanceTimeBy(2, TimeUnit.MINUTES)
        assertEquals(1, calls.count { it.startsWith("A-") })
        assertEquals(31, status.confirmed)
        assertFalse(status.busy)
    }
}
