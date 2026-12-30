package com.intellizon.bulkpush.communication

import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.intellizon.bulkpush.transport.communication.impl.communicator.serial.SDUReceiveQueue
import org.junit.Assert.*
import org.junit.Test

class ReplyQueueTest {
    private val queue = SDUReceiveQueue(0) {}
    private val ack = SDU.create(0x22, 0x13, byteArrayOf(1))
    private val other = SDU.create(0x22, 0x12, byteArrayOf(2))

    @Test(timeout = 1500) fun replyBeforeWaitIsConsumedImmediatelyAndOnce() {
        queue.enqueueSduList(listOf(ack))
        assertArrayEquals(ack.toBytes(), queue.dequeueSdu(0x22, 0x13, 5000)?.toBytes())
        assertNull(queue.dequeueSdu(0x22, 0x13, 1))
    }

    @Test fun clearingBeforeWriteDropsOnlyMatchingOldReply() {
        queue.enqueueSduList(listOf(ack, other))
        queue.clearDataByCmd(ack.composeCmd)
        assertNull(queue.dequeueSdu(0x22, 0x13, 1))
        assertNotNull(queue.dequeueSdu(0x22, 0x12, 1))
    }

    @Test fun errorFlagIsPreservedAndDoesNotMatchOtherCommand() {
        queue.enqueueSduList(listOf(SDU.create(0x22, 0x93.toByte(), byteArrayOf())))
        assertNull(queue.dequeueSdu(0x20, 0x13, 1))
        assertEquals(0x93.toByte(), queue.dequeueSdu(0x22, 0x13, 1)?.pdu?.commandType)
    }

    @Test fun sameCommandOnDifferentDevicesKeepsIndependentReplies() {
        val second = SDUReceiveQueue(0) {}
        val reply = SDU.create(0x22, 0x13, byteArrayOf(9))
        second.enqueueSduList(listOf(reply))
        queue.clearDataByCmd(ack.composeCmd)
        queue.enqueueSduList(listOf(ack))
        assertArrayEquals(ack.toBytes(), queue.dequeueSdu(0x22, 0x13, 1)?.toBytes())
        assertArrayEquals(reply.toBytes(), second.dequeueSdu(0x22, 0x13, 1)?.toBytes())
    }
}
