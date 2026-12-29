package com.intellizon.bulkpush.communication

import com.intellizon.bulkpush.bean.TherapyDetailDto
import com.intellizon.bulkpush.communication.impl.protocol.CommunicationProtocolV1
import com.intellizon.bulkpush.communication.operation.ChannelBodyPartRepository
import com.intellizon.bulkpush.entity.TherapyDetail
import com.intellizon.bulkpush.entity.TherapyMode
import com.intellizon.bulkpush.transport.communication.AbsDeviceCommunicator
import com.intellizon.bulkpush.transport.communication.Device
import com.intellizon.bulkpush.transport.communication.dataunit.SDU
import com.uber.rxcentralble.Irrelevant
import io.reactivex.Single
import io.reactivex.subjects.SingleSubject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeoutException

class ProtocolTest {
    private val link = FakeLink()
    private val protocol = CommunicationProtocolV1().apply {
        setCommunicator(link)
    }
    private val detail = TherapyDetail("测试", TherapyMode.LOW_FREQUENCY, hasChannelA = true)

    @Test fun saveUsesGenerationOneFramesAndDelay() {
        detail.channelA = detail.channelA.copy(delayTime = 7,
            partDescription = ChannelBodyPartRepository.channelBodyPartMap.getValue(38))
        protocol.saveTherapy(TherapyDetailDto(detail)).test().assertValue { it.success }
        assertEquals(listOf(16, 17, 18, 19), link.types)
        assertTrue(link.frames.all { it.pdu.command.toInt() == 0x22 })
        assertArrayEquals(byteArrayOf(1, 4, 1, 0, 0), link.frames[1].pdu.data)
        assertEquals(21, link.frames[2].pdu.data.size)
        assertEquals(7, link.frames[2].pdu.data[6].toInt())
        assertArrayEquals(byteArrayOf(1, 1, 38), link.frames[3].pdu.data)
    }

    @Test fun longNameWaitsForEachPageAndStopsOnError() {
        val pending = SingleSubject.create<SDU>()
        link.reply = { pending }
        val result = protocol.saveTherapy(TherapyDetailDto(detail.copy(name = "测".repeat(11)))).test()
        result.assertNotComplete()
        assertEquals(listOf(16), link.types)
        link.reply = { Single.error(TimeoutException()) }
        pending.onSuccess(link.frames.first())
        result.assertError(TimeoutException::class.java)
        assertEquals(listOf(16, 16), link.types)
        assertArrayEquals(byteArrayOf(1, 33, 1), link.frames.last().pdu.data.copyOf(3))
        assertEquals(32, link.frames.last().pdu.data.size)
    }

    @Test fun unknownVersionStillUsesIndexedDescription() {
        protocol.postTherapy(TherapyDetailDto(detail)).test().assertComplete()
        assertEquals(listOf(16, 17, 18, 19), link.types)
        assertTrue(link.frames.all { it.pdu.command.toInt() == 0x20 })
    }

    @Test fun middleFrequencyUsesIndexForEveryChannel() {
        val middle = detail.copy(mode = TherapyMode.MIDDLE, hasChannelB = true)
        middle.channelA = middle.channelA.copy(partDescription = "ABC")
        protocol.saveTherapy(TherapyDetailDto(middle)).test().assertComplete()
        assertEquals(listOf(16, 17, 18, 19, 18, 19), link.types)
        assertArrayEquals(byteArrayOf(1, 3, 3, 0, 0), link.frames[1].pdu.data)
        assertArrayEquals(byteArrayOf(1, 1, 0), link.frames[3].pdu.data)
    }

    @Test fun missingDescriptionReplyCannotReportSuccess() {
        link.reply = { frame ->
            if (frame.pdu.commandType.toInt() == 19) Single.error(TimeoutException())
            else Single.just(frame)
        }
        protocol.saveTherapy(TherapyDetailDto(detail.copy(hasChannelB = true)))
            .test().assertError(TimeoutException::class.java).assertNoValues()
        assertEquals(listOf(16, 17, 18, 19), link.types)
    }

    @Test fun cancellationStopsRemainingFrames() {
        val pending = SingleSubject.create<SDU>()
        link.reply = { pending }
        val result = protocol.saveTherapy(TherapyDetailDto(detail)).test()
        result.dispose()
        assertFalse(pending.hasObservers())
        pending.onSuccess(link.frames.first())
        assertEquals(listOf(16), link.types)
    }

    private class FakeLink : AbsDeviceCommunicator() {
        val frames = mutableListOf<SDU>()
        val types get() = frames.map { it.pdu.commandType.toInt() }
        var reply: (SDU) -> Single<SDU> = { Single.just(it) }
        val status = Device.Status(true, Device.Power(0, 0))
        private val device = object : Device() {
            override fun status() = this@FakeLink.status
            override fun updateStatus(changes: (Status) -> Unit) = changes(status())
            override fun keepConnected() = Unit
            override fun connect() = Unit
            override fun communicator() = this@FakeLink
            override fun protocol() = error("unused")
            override fun disconnect() = Unit
            override fun name() = "test"
            override fun address() = "test"
            override fun powerAfter(timeStamp: Long) = 0
            override fun canCommunicate() = true
        }
        override fun boundDevice() = device
        override fun write(data: SDU, timeoutMs: Int): Single<Irrelevant> = Single.fromCallable {
            assertEquals(200, timeoutMs)
            frames.add(data)
            Irrelevant.INSTANCE
        }
        override fun waitResult(cmd: Byte, cmdType: Byte, timeoutMs: Int): Single<SDU> = Single.defer {
            assertEquals(200, timeoutMs)
            assertEquals(frames.last().pdu.command, cmd)
            assertEquals(frames.last().pdu.commandType, cmdType)
            reply(frames.last())
        }
        override fun <I, T> handle(operation: Device.Operation<I, T>, input: I) =
            operation.executeWithResult(this, input)
        override fun <I, T> handle(job: Job<I, T>) = handle(job.op, job.i)
        override fun insertJobsAtHead(jobs: List<Job<*, *>>) = Unit
        override fun feedReceivedData(data: ByteArray) = Unit
        override fun setDevice(device: Device) = Unit
        override fun closeIfNoMorePendingOperation() = Unit
        override fun shutdown() = Unit
    }
}
