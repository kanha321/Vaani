package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ScheduledContinuationTest {
    @Test fun endOutgoing_whenUnansweredWithAttempts_schedulesRetryOnlyWithinDialWindow() = runTest {
        val fixture = Fixture()
        fixture.store.rows[1] = fixture.outgoing()

        fixture.tasks.endOutgoing("outbound", ScheduledDisconnect.UNANSWERED)

        val call = fixture.store.rows.getValue(1)
        assertEquals(ScheduleStatus.RETRY_SCHEDULED, call.status)
        assertEquals(fixture.now + 15 * 60_000, call.progress.retryAt)
        assertEquals(listOf(call.progress.retryAt), fixture.alarms.registered)
    }

    @Test fun endOutgoing_afterLastAttempt_waitsWithoutExpiryAndMatchesDaysLater() = runTest {
        val fixture = Fixture()
        fixture.store.rows[1] = fixture.outgoing(attempts = 3)

        fixture.tasks.endOutgoing("outbound", ScheduledDisconnect.UNANSWERED)
        fixture.now += 7 * 86_400_000L
        val claimed = fixture.tasks.claim(fixture.draft.number, "callback")

        assertEquals(ScheduleStatus.CALLBACK_IN_PROGRESS, claimed.single().status)
        assertTrue(fixture.alarms.registered.isEmpty())
    }

    @Test fun claim_whileRetryIsPending_pausesUntilTheUnansweredCallbackEnds() = runTest {
        val fixture = Fixture()
        fixture.store.rows[1] = fixture.outgoing()
        fixture.tasks.endOutgoing("outbound", ScheduledDisconnect.UNANSWERED)
        fixture.tasks.claim(fixture.draft.number, "callback")

        fixture.tasks.release("callback")

        assertEquals(ScheduleStatus.RETRY_SCHEDULED, fixture.store.rows.getValue(1).status)
        assertEquals(listOf(1L), fixture.alarms.cancelled)
        assertEquals(2, fixture.alarms.registered.size)
    }

    @Test fun release_afterVaaniResumesTask_leavesItWaitingWithoutRetry() = runTest {
        val fixture = Fixture()
        fixture.store.rows[1] = fixture.outgoing()
        fixture.tasks.endOutgoing("outbound", ScheduledDisconnect.UNANSWERED)
        fixture.tasks.claim(fixture.draft.number, "callback")
        assertTrue(fixture.tasks.resumeTask("callback", 1, 1))

        fixture.tasks.release("callback")

        assertEquals(ScheduleStatus.WAITING_CALLBACK, fixture.store.rows.getValue(1).status)
        assertEquals(1, fixture.alarms.registered.size)
    }

    @Test fun closeByUser_whenOneOfSeveralTasksIsSelected_closesOnlyTheSelectedTask() = runTest {
        val fixture = Fixture()
        fixture.store.rows[1] = fixture.outgoing().copy(status = ScheduleStatus.WAITING_CALLBACK, progress = ScheduleProgress())
        fixture.store.rows[2] = fixture.store.rows.getValue(1).copy(id = 2)
        fixture.tasks.claim(fixture.draft.number, "callback")

        fixture.tasks.closeByUser(2, 1, "callback")
        fixture.tasks.release("callback")

        assertEquals(ScheduleStatus.WAITING_CALLBACK, fixture.store.rows.getValue(1).status)
        assertEquals(ScheduleStatus.HANDLED_BY_USER, fixture.store.rows.getValue(2).status)
    }

    @Test fun endOutgoing_whenConnectionFails_keepsTaskAvailableForCallbackWithoutRedialing() = runTest {
        for (outcome in listOf(ScheduledDisconnect.BUSY, ScheduledDisconnect.FAILED, ScheduledDisconnect.UNCERTAIN)) {
            val fixture = Fixture()
            fixture.store.rows[1] = fixture.outgoing()

            fixture.tasks.endOutgoing("outbound", outcome)

            assertEquals(ScheduleStatus.WAITING_CALLBACK, fixture.store.rows.getValue(1).status)
            assertTrue(fixture.alarms.registered.isEmpty())
            val callback = fixture.tasks.claim(fixture.draft.number, "callback").single()
            assertEquals(fixture.draft.goal, callback.draft.goal)
        }
    }

    @Test fun claim_withRecordedLegacyFailure_recoversOnlyTheMatchingTask() = runTest {
        val fixture = Fixture()
        val legacy = fixture.outgoing().copy(status = ScheduleStatus.REVIEW_REQUIRED, progress = ScheduleProgress(attempts = 1))
        fixture.store.rows[1] = legacy
        fixture.store.rows[2] = legacy.copy(id = 2)
        fixture.store.failedIds.add(1)

        val claimed = fixture.tasks.claim(fixture.draft.number, "callback")

        assertEquals(listOf(1L), claimed.map { it.id })
        assertEquals(ScheduleStatus.REVIEW_REQUIRED, fixture.store.rows.getValue(2).status)
        assertTrue(fixture.alarms.registered.isEmpty())
    }

    @Test fun brief_whenRelativeSlotHasPassed_keepsConfirmedDateAndMarksItHistorical() {
        val fixture = Fixture()
        val start = fixture.now + 86_400_000L
        val draft = fixture.draft.copy(taskTimeText = "tomorrow at four", taskStartAt = start)

        val brief = TaskContinuationContext.brief(draft, start + 1)

        assertTrue(brief.contains("tomorrow at four"))
        assertTrue(brief.contains("2 January 2027"))
        assertTrue(brief.contains(""""proposedTimePassed":true"""))
    }

    @Test fun resolve_duringDstGapOrOverlap_rejectsAmbiguousLocalTime() {
        val zone = ZoneId.of("America/New_York")

        assertNull(TaskTime.resolve("2027-03-14T02:30", zone))
        assertNull(TaskTime.resolve("2027-11-07T01:30", zone))
        assertNotNull(TaskTime.resolve("2027-11-07T03:30", zone))
    }

    @Test fun resolveAnchored_afterMidnight_keepsTheOriginalTomorrow() {
        val zone = ZoneId.of("Asia/Kolkata")
        val anchor = Instant.parse("2027-01-01T18:20:00Z").toEpochMilli()

        assertEquals(Instant.parse("2027-01-02T10:30:00Z").toEpochMilli(),
            TaskTime.resolveAnchored("2027-01-02T16:00", zone, "tomorrow at four", anchor))
        assertNull(TaskTime.resolveAnchored("2027-01-03T16:00", zone, "tomorrow at four", anchor))
    }

    private class Fixture {
        var now = Instant.parse("2027-01-01T10:30:00Z").toEpochMilli()
        val draft = ScheduleDraft("+919876543210", 1, now - 1_000, now + 3_600_000, "Asia/Kolkata",
            "Ask about the project", "", "Get an answer", "", 3, false)
        val store = Store()
        val alarms = Alarms()
        val tasks = ScheduledContinuation(store, alarms, { now }, Mutex())

        fun outgoing(attempts: Int = 1) = ScheduledCall(1, 1, draft, ScheduleStatus.TELECOM_VERIFIED,
            ScheduleProgress(attempts = attempts, liveCallId = "outbound"))
    }

    private class Alarms : ScheduleAlarms {
        val registered = mutableListOf<Long>()
        val cancelled = mutableListOf<Long>()
        override fun hasAccess() = true
        override fun register(call: ScheduledCall, at: Long) = registered.add(at)
        override fun cancel(call: ScheduledCall) { cancelled.add(call.id) }
    }

    private class Store : ScheduledCallStore {
        val rows = mutableMapOf<Long, ScheduledCall>()
        val failedIds = mutableSetOf<Long>()
        override val schedules = MutableStateFlow(emptyList<ScheduledCall>())
        override fun events(id: Long) = flowOf(emptyList<ScheduleEvent>())
        override suspend fun get(id: Long) = rows[id]
        override suspend fun openSchedules() = rows.values.toList()
        override suspend fun save(id: Long?, expectedRevision: Long?, draft: ScheduleDraft, now: Long) = error("Unused")
        override suspend fun transition(call: ScheduledCall, status: ScheduleStatus, now: Long) =
            updateProgress(call, status, call.progress, now)
        override suspend fun updateProgress(call: ScheduledCall, status: ScheduleStatus, progress: ScheduleProgress, now: Long): Boolean {
            if (rows[call.id] != call) return false
            rows[call.id] = call.copy(status = status, progress = progress)
            return true
        }
        override suspend fun callbackCandidates(number: String) = rows.values.filter { it.draft.number == number }
        override suspend fun failedAttemptsRequiringReview(number: String?) = rows.values.filter {
            it.id in failedIds && it.status == ScheduleStatus.REVIEW_REQUIRED && (number == null || it.draft.number == number)
        }
        override suspend fun forLiveCall(callId: String) = rows.values.filter { it.progress.liveCallId == callId }
    }
}
