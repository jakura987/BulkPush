package com.intellizon.bulkpush.bluetooth

import com.intellizon.bulkpush.bluetooth.ConnectionQueue.State
import org.junit.Assert.*
import org.junit.Test

class ConnectionQueueTest {
    private val queue = ConnectionQueue()

    @Test fun sameNameDifferentAddressesBothStayConnected() {
        queue.discover("A", "CC")
        queue.discover("B", "CC")
        queue.discover("A", "CC")
        assertEquals("A", queue.next())
        assertNull(queue.next())
        queue.update("A", State.READY)
        assertEquals("B", queue.next())
        queue.update("B", State.READY)
        queue.beginScan()
        queue.discover("A", "CC")
        assertNull(queue.next())
        assertEquals(listOf("A", "B"), queue.rows.filter { it.state == State.READY }.map { it.address })
    }

    @Test fun failedPeerDoesNotBlockOthersAndCanRetry() {
        queue.discover("A", "CC01")
        queue.discover("B", "CC02")
        queue.next()
        queue.update("A", State.FAILED)
        assertEquals("B", queue.next())
        queue.update("B", State.READY)
        queue.update("A", State.WAITING)
        assertEquals("A", queue.next())
        queue.update("A", State.READY)
        queue.update("B", State.DISCONNECTED)
        queue.beginScan()
        assertEquals("A", queue.rows.single().address)
        queue.discover("B", "CC02")
        assertEquals("B", queue.next())
    }

    @Test fun disconnectAllDropsWaitingAndIgnoresLateCallbacks() {
        queue.discover("A", "CC01")
        queue.discover("B", "CC02")
        queue.next()
        queue.clear()
        queue.update("A", State.READY)
        assertTrue(queue.rows.isEmpty())
        assertNull(queue.next())
    }
}
