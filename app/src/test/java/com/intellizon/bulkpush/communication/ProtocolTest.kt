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
import java.io.File
import com.intellizon.bulkpush.therapy.readPlans
import com.intellizon.bulkpush.transport.communication.error.CommunicateError
import com.intellizon.bulkpush.communication.operation.FrameTimeout
import com.intellizon.bulkpush.therapy.sendOne
import com.intellizon.bulkpush.therapy.TargetUnavailable

class ProtocolTest {
    private val link = FakeLink()
    private val protocol = CommunicationProtocolV1().apply {
        setCommunicator(link)
    }
    private val detail = TherapyDetail("测试", TherapyMode.LOW_FREQUENCY, hasChannelA = true)

    private fun library() = readPlans { File("src/main/assets", it).bufferedReader() }

    @Test fun sharedPlanAppearsInBothDepartmentsWithoutDuplicatingTheLibrary() {
        val plans = readPlans { file ->
            File("src/main/assets", file).readText()
                .replaceFirst("""["康复科"]""", """["康复科", "神经科"]""").reader()
        }
        assertEquals(118, plans.size)
        for (code in listOf("L001", "M001")) {
            val plan = plans.single { it.code == code }
            assertTrue(plan.matchesDepartment(null))
            assertTrue(plan.matchesDepartment("康复科"))
            assertTrue(plan.matchesDepartment("神经科"))
            assertTrue(!plan.matchesDepartment("骨科"))
        }
    }

    @Test fun departmentMatchesPrescriptionBook() {
        val plans = library()
        val counts = plans.flatMap { it.departments }.distinct().associateWith { department ->
            val rows = plans.filter { it.matchesDepartment(department) }
            rows.count { it.low } to rows.count { !it.low }
        }
        assertEquals(mapOf("康复科" to (22 to 8), "神经科" to (4 to 4), "骨科" to (8 to 6),
            "妇科" to (31 to 0), "儿科" to (33 to 0)), counts)
        assertEquals(listOf("L050", "L054"), plans.filter { it.departments.isEmpty() }.map { it.code })
        assertEquals(listOf("妇科"), plans.single { it.code == "L098" }.departments)
        assertEquals(listOf("儿科"), plans.single { it.code == "L100" }.departments)
    }

    @Test fun libraryPreservesGenerationOneDefaults() {
        val plans = library()
        assertEquals(100, plans.count { it.low })
        assertEquals(18, plans.count { !it.low })
        assertEquals(118, plans.map { it.detail.name }.distinct().size)
        assertEquals("低频-促进肌肉收缩", plans.single { it.code == "L006" }.detail.name)
        val middle = plans.filterNot { it.low }
        assertEquals(23, middle.sumOf { it.channels.size })
        assertEquals(listOf(null, 3, 0), listOf("M001", "M007", "M011").map { code ->
            middle.single { it.code == code }.detail.channelA.restTime
        })
        val interference = middle.filter { it.code in listOf("M017", "M018") }.flatMap { it.channels }
        assertEquals(listOf(50, 100, 50, 150), interference.map { it.frequencyMin })
        assertEquals(listOf(5000, 5000, 5000, 5000), interference.map { it.frequencyMax })
        assertEquals(171, plans.sumOf { it.channels.size })
        assertTrue(plans.all { it.detail.isBuildIn && it.channels.size in 1..4 })
        println("Default body index used by: " + plans.filter { it.fallback.isNotEmpty() }.map { it.code })
    }

    @Test fun everyPlanSendsOnlyToChosenDeviceAndUsesSaveFrames() {
        for (plan in library()) {
            link.frames.clear()
            val recipients = mutableListOf<String>()
            sendOne("B", plan, { listOf("A", "B", "C") }, { it }) { target, dto ->
                recipients.add(target)
                protocol.saveTherapy(dto)
            }.test().assertValue { it.success }.assertComplete()
            assertEquals(listOf("B"), recipients)
            assertTrue(link.frames.all { it.pdu.command.toInt() == 0x22 })
            val pages = link.frames.takeWhile { it.pdu.commandType.toInt() == 16 }
            val name = plan.detail.name.toByteArray()
            assertArrayEquals(name, pages.flatMap { it.pdu.data.drop(3) }.take(name.size).toByteArray())
            assertEquals(List(pages.size) { 16 } + 17 + plan.channels.flatMap { listOf(18, 19) }, link.types)
            plan.channels.forEachIndexed { i, channel ->
                val frame = link.frames[pages.size + 1 + 2 * i].pdu.data
                assertEquals(21, frame.size)
                assertEquals(channel.totalTime, frame[20].toInt())
                val body = link.frames[pages.size + 2 + 2 * i].pdu.data
                assertEquals(channel.channelName, body[1].toInt())
                assertEquals(ChannelBodyPartRepository.getIndexByDescription(channel.partDescription.orEmpty()) ?: 0,
                    body[2].toInt())
            }
        }
    }

    @Test fun disconnectDoesNotRedirectToAnotherPeer() {
        sendOne("B", library().first(), { listOf("A") }, { it }) { _, dto ->
            protocol.saveTherapy(dto)
        }.test().assertError(TargetUnavailable::class.java)
        assertTrue(link.frames.isEmpty())
    }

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

    @Test fun delayedFinalReplyForL029WaitsWithoutRewriting() {
        val plan = library().single { it.code == "L029" }
        link.reply = { frame ->
            if (link.frames.size == 6 && link.waits.last() == 200)
                Single.error(CommunicateError.Timeout(0x22, 0x13, 200))
            else Single.just(frame)
        }
        protocol.saveTherapy(TherapyDetailDto(plan.detail)).test().assertValue { it.success }
        assertEquals(listOf(16, 17, 18, 19, 18, 19), link.types)
        assertEquals(listOf(200, 200, 200, 200, 200, 200, 1000), link.waits)
    }

    @Test fun noFinalReplyForL029RemainsUnconfirmed() {
        val plan = library().single { it.code == "L029" }
        link.reply = { frame ->
            if (link.frames.size == 6) Single.error(CommunicateError.Timeout(0x22, 0x13, link.waits.last()))
            else Single.just(frame)
        }
        protocol.saveTherapy(TherapyDetailDto(plan.detail)).test().assertNoValues().assertError {
            it is FrameTimeout && it.stage == "通道B部位描述" && it.waitedMs == 1200
        }
        assertEquals(6, link.frames.size)
        assertEquals(7, link.waits.size)
    }

    @Test fun earlierTimeoutStopsBeforeNextChannel() {
        val plan = library().single { it.code == "L029" }
        link.reply = { frame ->
            if (link.frames.size == 4) Single.error(CommunicateError.Timeout(0x22, 0x13, 200))
            else Single.just(frame)
        }
        protocol.saveTherapy(TherapyDetailDto(plan.detail)).test().assertNoValues().assertError {
            it is FrameTimeout && it.stage == "通道A部位描述" && it.waitedMs == 200
        }
        assertEquals(listOf(200, 200, 200, 200), link.waits)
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
        val waits = mutableListOf<Int>()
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
            if (timeoutMs != 200) {
                assertEquals(1000, timeoutMs)
                assertEquals(0x22, cmd.toInt())
                assertEquals(0x13, cmdType.toInt())
            }
            waits.add(timeoutMs)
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
