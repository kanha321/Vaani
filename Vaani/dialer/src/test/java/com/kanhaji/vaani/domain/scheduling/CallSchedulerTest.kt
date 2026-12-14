package com.kanhaji.vaani.domain.scheduling

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleEvent
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CallSchedulerTest {
    @Test
    fun onAlarm_staleRevision_doesNotNotifyForEditedCall() = runTest {
        val f = Fixture()
        f.scheduler.save(null, null, f.draft)
        f.scheduler.save(1, 1, f.draft.copy(goal = "Updated goal"))
        f.time = f.draft.startsAt

        f.scheduler.onAlarm(1, 1)

        assertThat(f.alerted).isEmpty()
        assertThat(f.store.get(1)?.status).isEqualTo(ScheduleStatus.PENDING)
    }

    @Test
    fun onAlarm_repeatedDelivery_recordsDueOnlyOnce() = runTest {
        val f = Fixture()
        f.scheduler.save(null, null, f.draft)
        f.time = f.draft.startsAt

        repeat(2) { f.scheduler.onAlarm(1, 1) }

        assertThat(f.alerted).containsExactly(ScheduleStatus.DUE)
        assertThat(f.alarms.last()).isEqualTo(f.draft.endsAt)
        assertThat(f.dialed).isEmpty()
    }

    @Test
    fun onAlarm_afterWindow_recordsExpiryWithoutDialing() = runTest {
        val f = Fixture()
        f.scheduler.save(null, null, f.draft)
        f.time = f.draft.endsAt

        f.scheduler.reconcile()

        assertThat(f.alerted).containsExactly(ScheduleStatus.EXPIRED)
        assertThat(f.store.get(1)?.status).isEqualTo(ScheduleStatus.EXPIRED)
        assertThat(f.dialed).isEmpty()
    }

    @Test
    fun dialManually_repeatConfirmation_dialsOnlyOnce() = runTest {
        val f = Fixture()
        f.scheduler.save(null, null, f.draft)
        f.time = f.draft.startsAt

        assertThat(f.scheduler.dialManually(1, 1)).isNull()
        assertThat(f.scheduler.dialManually(1, 1)).isNotNull()

        assertThat(f.dialed).containsExactly(f.draft.number)
        assertThat(f.store.get(1)?.status).isEqualTo(ScheduleStatus.MANUALLY_DIALED)
    }

    @Test
    fun nextAllowedTime_afterQuietHours_returnsNextMorningInSavedZone() {
        val f = Fixture()
        val evening = Instant.parse("2027-01-01T15:30:00Z").toEpochMilli()

        val next = SchedulePolicy.nextAllowedTime(f.draft, evening)

        assertThat(Instant.ofEpochMilli(next)).isEqualTo(Instant.parse("2027-01-02T03:30:00Z"))
    }

    @Test
    fun onAlarm_automaticSchedule_dialsOnceAndPassesOriginalTaskOnce() = runTest {
        val f = Fixture()
        f.scheduler.save(null, null, f.draft)
        f.store.transition(f.store.get(1)!!, ScheduleStatus.AUTO_PENDING, f.time)
        f.time = f.draft.startsAt
        repeat(2) { f.scheduler.onAlarm(1, 1) }
        assertThat(f.dialed).containsExactly(f.draft.number)
        assertThat(f.alerted).isEmpty()
        assertThat(f.scheduler.markTelecomVerified(1, 2)).isNull()
        assertThat(f.scheduler.markTelecomVerified(1, 1)?.draft).isEqualTo(f.draft)
        assertThat(f.scheduler.markTelecomVerified(1, 1)).isNull()
    }

    @Test
    fun dialManually_telecomPlacementFails_keepsOriginalTaskWaitingForCallback() = runTest {
        val f = Fixture()
        f.scheduler.save(null, null, f.draft)
        f.time = f.draft.startsAt
        f.placementError = "Call unavailable"

        assertThat(f.scheduler.dialManually(1, 1)).isEqualTo(f.placementError)

        val call = f.store.get(1)
        assertThat(call?.status).isEqualTo(ScheduleStatus.WAITING_CALLBACK)
        assertThat(call?.draft?.goal).isEqualTo(f.draft.goal)
    }

    @Test
    fun onAlarm_whenAutomaticWindowCloses_keepsTaskWithoutPlacingLateCall() = runTest {
        val f = Fixture()
        f.scheduler.save(null, null, f.draft)
        f.store.transition(requireNotNull(f.store.get(1)), ScheduleStatus.AUTO_PENDING, f.time)
        f.time = f.draft.endsAt

        f.scheduler.onAlarm(1, 1)

        assertThat(f.store.get(1)?.status).isEqualTo(ScheduleStatus.WAITING_CALLBACK)
        assertThat(f.dialed).isEmpty()
    }

    @Test
    fun onAlarm_withoutTelecomVerification_keepsTaskWithoutCallingAgain() = runTest {
        val f = Fixture()
        f.scheduler.save(null, null, f.draft)
        f.time = f.draft.startsAt
        f.scheduler.dialManually(1, 1)
        f.time += 20_000

        f.scheduler.onAlarm(1, 1)

        assertThat(f.store.get(1)?.status).isEqualTo(ScheduleStatus.WAITING_CALLBACK)
        assertThat(f.dialed).containsExactly(f.draft.number)
    }

    @Test
    fun placeImmediate_whenUnanswered_waitsForCallbackWithoutSchedulingAnotherDial() = runTest {
        val f = Fixture()

        assertThat(f.scheduler.placeImmediate(f.draft)).isNull()
        assertThat(f.scheduler.markTelecomVerified(1, 1, "call_1")?.origin).isEqualTo(CallTaskOrigin.IMMEDIATE)
        f.scheduler.continuation.endOutgoing("call_1", ScheduledDisconnect.UNANSWERED)

        assertThat(f.store.get(1)?.status).isEqualTo(ScheduleStatus.WAITING_CALLBACK)
        assertThat(f.alarms).isEmpty()
        assertThat(f.dialed).containsExactly(f.draft.number)
        f.time += 3 * 86_400_000L
        val claimed = f.scheduler.claimCallback(f.draft.number, "call_2").single()
        assertThat(claimed.draft.goal).isEqualTo(f.draft.goal)
        assertThat(f.scheduler.continuation.report("call_2", claimed.id, claimed.revision, true)).isTrue()
        assertThat(f.store.get(1)?.status).isEqualTo(ScheduleStatus.COMPLETED_BY_VAANI)
    }

    @Test
    fun dialManually_whenImmediateTaskIsWaiting_reusesTaskOnlyAfterExplicitRetry() = runTest {
        val f = Fixture()
        f.placementError = "Call unavailable"
        f.scheduler.placeImmediate(f.draft)
        f.placementError = null

        assertThat(f.scheduler.dialManually(1, 1)).isNull()

        assertThat(f.store.schedules.value).hasSize(1)
        assertThat(f.store.get(1)?.status).isEqualTo(ScheduleStatus.MANUALLY_DIALED)
        assertThat(f.dialed).containsExactly(f.draft.number, f.draft.number)
        assertThat(f.alarms).isEmpty()
    }

    @Test
    fun reconcile_whenImmediateTelecomRequestIsUnconfirmed_neverRedials() = runTest {
        val f = Fixture()
        f.scheduler.placeImmediate(f.draft)
        f.time += 21_000L

        f.scheduler.reconcile()

        assertThat(f.store.get(1)?.status).isEqualTo(ScheduleStatus.WAITING_CALLBACK)
        assertThat(f.dialed).containsExactly(f.draft.number)
        assertThat(f.alarms).isEmpty()
    }

    private class Fixture {
        var time = Instant.parse("2027-01-01T04:00:00Z").toEpochMilli()
        val draft = ScheduleDraft("+919876543210", 1, time + 60_000, time + 120_000, "Asia/Kolkata",
            "Ask about hours", "", "Get the time", "", 3, false)
        val store = MemoryScheduledCallStore()
        val alerted = mutableListOf<ScheduleStatus>()
        val alarms = mutableListOf<Long>()
        val dialed = mutableListOf<String>()
        var placementError: String? = null
        val scheduler = CallScheduler(
            store,
            object : ScheduleAlarms {
                override fun hasAccess() = true
                override fun register(call: ScheduledCall, at: Long) = alarms.add(at)
                override fun cancel(call: ScheduledCall) = Unit
            },
            object : ScheduleAlerts {
                override fun show(call: ScheduledCall) { alerted.add(call.status) }
                override fun clear(id: Long) = Unit
            },
            object : ScheduledTelecom {
                override fun availableSims() = listOf(ScheduledSim(1, "SIM 1"))
                override fun normalizeNumber(number: String, subscriptionId: Int) = number
                override fun checkReady(call: ScheduledCall): String? = null
                override fun place(call: ScheduledCall): String? { dialed.add(call.draft.number); return placementError }
            },
            { time }
        )
    }
}

private class MemoryScheduledCallStore : ScheduledCallStore {
    override val schedules = MutableStateFlow<List<ScheduledCall>>(emptyList())
    override fun events(id: Long) = flowOf(emptyList<ScheduleEvent>())
    override suspend fun get(id: Long) = schedules.value.firstOrNull { it.id == id }
    override suspend fun openSchedules() = schedules.value.filter { it.status in setOf(ScheduleStatus.PENDING, ScheduleStatus.DUE) }

    override suspend fun save(id: Long?, expectedRevision: Long?, draft: ScheduleDraft, now: Long): ScheduledCall? {
        val current = id?.let { get(it) }
        if (id != null && current?.revision != expectedRevision) return null
        val call = ScheduledCall(id ?: 1, (current?.revision ?: 0) + 1, draft, ScheduleStatus.PENDING)
        schedules.value = listOf(call)
        return call
    }

    override suspend fun saveImmediate(draft: ScheduleDraft, now: Long): ScheduledCall {
        val task = ScheduledCall(1, 1, draft, ScheduleStatus.REVIEW_REQUIRED,
            origin = CallTaskOrigin.IMMEDIATE, createdAt = now)
        schedules.value = listOf(task)
        return task
    }

    override suspend fun unconfirmedImmediateTasks(number: String?) = schedules.value.filter {
        it.origin == CallTaskOrigin.IMMEDIATE &&
            it.status in setOf(ScheduleStatus.REVIEW_REQUIRED, ScheduleStatus.MANUALLY_DIALED) &&
            (number == null || it.draft.number == number)
    }

    override suspend fun callbackCandidates(number: String) = schedules.value.filter { it.draft.number == number }
    override suspend fun forLiveCall(callId: String) = schedules.value.filter { it.progress.liveCallId == callId }

    override suspend fun transition(call: ScheduledCall, status: ScheduleStatus, now: Long): Boolean =
        updateProgress(call, status, call.progress, now)

    override suspend fun updateProgress(
        call: ScheduledCall, status: ScheduleStatus,
        progress: com.kanhaji.vaani.model.scheduling.ScheduleProgress, now: Long
    ): Boolean {
        if (get(call.id) != call) return false
        schedules.value = listOf(call.copy(status = status, progress = progress))
        return true
    }
}
