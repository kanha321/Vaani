package com.kanhaji.vaani.domain

import org.junit.Assert.*
import org.junit.Test

class CallTurnPolicyTest {
    @Test fun pollCheckIn_silentFromConnection_checksOnceUntilCallerReplies() {
        val policy = CallTurnPolicy(startedAt = 500)
        assertFalse(policy.pollCheckIn(8499))
        assertTrue(policy.pollCheckIn(8500))
        policy.audio(9000, 500)
        policy.complete()
        assertFalse(policy.pollCheckIn(25000))
        policy.transcript("Yes", 26000)
        assertFalse(policy.pollCheckIn(33999))
        assertTrue(policy.pollCheckIn(34000))
    }

    @Test fun pollCheckIn_whileReferenceReplyIsPending_waitsInsteadOfStartingAnotherTurn() {
        val policy = CallTurnPolicy()
        policy.transcript("How does the call audio work?", 1_000)
        policy.awaitingReferenceReply(2_000)

        assertFalse(policy.pollCheckIn(10_000))
        assertFalse(policy.pollCheckIn(16_999))
        assertTrue(policy.pollCheckIn(17_000))
    }

    @Test fun pollCheckIn_afterReferenceAnswer_countsFromTheEndOfPlayback() {
        val policy = CallTurnPolicy()
        policy.transcript("How does the call audio work?", 1_000)
        policy.awaitingReferenceReply(2_000)
        policy.audio(5_000, 500)
        policy.complete()

        assertFalse(policy.pollCheckIn(13_499))
        assertTrue(policy.pollCheckIn(13_500))
    }

    @Test fun pollCheckIn_audioQueued_waitsEightSecondsAfterPlayback() {
        val policy = CallTurnPolicy()
        policy.audio(2000, 3500)
        assertFalse(policy.pollCheckIn(5000))
        policy.complete()
        assertFalse(policy.pollCheckIn(13499))
        assertTrue(policy.pollCheckIn(13500))
    }

    @Test fun audio_localInterruption_rejectsLateAudioUntilBoundary() {
        val policy = CallTurnPolicy()
        assertTrue(policy.audio(0, 400))
        assertFalse(policy.observe(20, 820, 20))
        assertTrue(policy.observe(100, 820, 80))
        assertFalse(policy.audio(120, 300))
        policy.interrupt()
        assertFalse(policy.audio(150, 200))
        policy.complete()
        assertTrue(policy.audio(700, 100))
    }

    @Test fun observe_completedTurnWithQueuedTail_flushesWithoutBlockingNextTurn() {
        val policy = CallTurnPolicy()
        policy.audio(10, 600)
        policy.complete()
        assertTrue(policy.observe(110, 1000, 100))
        assertTrue(policy.audio(800, 50))
    }

    @Test fun transcript_splitHold_permitsOneReplyAndOneCheckIn() {
        val policy = CallTurnPolicy()
        policy.transcript("ek", 0)
        policy.transcript("second", 80)
        assertTrue(policy.audio(200, 80))
        policy.complete()
        assertFalse(policy.audio(2000, 10))
        assertFalse(policy.pollCheckIn(15_000))
        assertTrue(policy.pollCheckIn(15_080))
        assertTrue(policy.audio(16_000, 80))
        policy.complete()
        assertFalse(policy.pollCheckIn(31_000))
        policy.transcript("हाँ, बोलिए", 32_000)
        assertTrue(policy.audio(32_500, 20))
    }

    @Test fun audio_callerAlreadySpeaking_dropsEarlyResponseThenAcceptsNextTurn() {
        val policy = CallTurnPolicy()
        policy.observe(100, 920, 100)
        assertFalse(policy.audio(120, 200))
        assertFalse(policy.audio(300, 100))
        policy.complete()
        assertTrue(policy.audio(900, 100))
    }

    @Test fun transcript_holdMusicEnergy_awaitsActualSpeechToResume() {
        val policy = CallTurnPolicy()
        policy.beginHold(0, null)
        policy.audio(20, 120)
        policy.complete()
        policy.observe(3000, 1200, 100)
        assertFalse(policy.audio(3200, 60))
        policy.transcript("Got it, are you there?", 3300)
        assertTrue(policy.audio(3400, 80))
    }

    @Test fun transcript_negatedRequest_doesNotMuteNextTurn() {
        val policy = CallTurnPolicy()
        policy.transcript("Don't hold on to that", 0)
        policy.audio(100, 100)
        policy.complete()
        assertTrue(policy.audio(1000, 100))
    }

    @Test fun transcript_minuteRequestAcrossFragments_waitsUntilMinuteElapses() {
        val policy = CallTurnPolicy()
        policy.transcript("Just wait", 0)
        policy.transcript(" for a minute.", 120)
        assertTrue(policy.audio(200, 80))
        policy.complete()
        assertFalse(policy.audio(15_200, 80))
        assertFalse(policy.pollCheckIn(60_119))
        assertTrue(policy.pollCheckIn(60_120))
    }

    @Test fun beginHold_explicitDuration_respectsCallerTime() {
        val policy = CallTurnPolicy()
        policy.beginHold(100, 60)
        assertFalse(policy.pollCheckIn(30_000))
        assertTrue(policy.pollCheckIn(60_100))
    }
}
