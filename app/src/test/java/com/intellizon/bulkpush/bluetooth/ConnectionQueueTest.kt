package com.intellizon.bulkpush.bluetooth

import com.intellizon.bulkpush.bluetooth.ConnectionQueue.State
import org.junit.Assert.*
import org.junit.Test

class ConnectionQueueTest {
    private val queue = ConnectionQueue()

    @Test fun prefixIsCaseInsensitiveAndOnlyMatchesTheStart() {
        for (name in listOf("cc001", "CC001", "Cc001", "cC001")) {
            assertTrue(matchesDevicePrefix(name, "cc"))
        }
        assertTrue(matchesDevicePrefix("cc001", "CC"))
        assertFalse(matchesDevicePrefix("XCC001", "cc"))
        assertFalse(matchesDevicePrefix(null, "cc"))
    }

    @Test fun eightPeersConnectTwoAtATimeAndStayOnline() {
        val addresses = (1..8).map { it.toString() }
        addresses.forEach { queue.discover(it, "CC" + it) }
        assertEquals("1", queue.next())
        assertEquals("2", queue.next())
        for (i in 1..6) {
            assertEquals(2, queue.rows.count { it.state == State.CONNECTING })
            assertNull(queue.next())
            queue.update(i.toString(), State.READY)
            assertEquals((i + 2).toString(), queue.next())
        }
        queue.update("7", State.READY)
        queue.update("8", State.READY)
        assertNull(queue.next())
        assertEquals(8, queue.rows.count { it.state == State.READY })
    }

    @Test fun sameNameDifferentAddressesBothStayConnected() {
        queue.discover("A", "CC")
        queue.discover("B", "CC")
        queue.discover("A", "CC")
        assertEquals("A", queue.next())
        assertEquals("B", queue.next())
        assertNull(queue.next())
        queue.update("A", State.READY)
        queue.update("B", State.READY)
        queue.beginScan()
        queue.discover("A", "CC")
        assertNull(queue.next())
        assertEquals(listOf("A", "B"), queue.rows.filter { it.state == State.READY }.map { it.address })
    }

    @Test fun failureAndCancellationEachFreeOneSlot() {
        listOf("A", "B", "C", "D").forEach { queue.discover(it, "cc" + it) }
        assertEquals("A", queue.next())
        assertEquals("B", queue.next())
        queue.update("B", State.FAILED)
        assertEquals("C", queue.next())
        assertNull(queue.next())
        queue.update("A", State.DISCONNECTED)
        assertEquals("D", queue.next())
        assertEquals(2, queue.rows.count { it.state == State.CONNECTING })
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
