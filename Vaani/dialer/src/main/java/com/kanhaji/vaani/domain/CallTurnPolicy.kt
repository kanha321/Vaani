package com.kanhaji.vaani.domain

/** One instance per cellular session. The relay serializes all inputs. Times are monotonic. */
internal class CallTurnPolicy(private val startedAt: Long = 0) {
    private var checkedOrdinarySilence = false
    private var lastCallerText = startedAt
    private var voicedMs = 0
    private var lastVoice: Long? = null
    private var callerTurnStarted = false
    private var speechStarted = false
    private var audibleUntil = 0L
    private var responseOpen = false
    private var referenceReplyDeadline = 0L
    private var discardResponse = false
    private var hold = false
    private var allowHoldReply = false
    private var checkAt: Long? = null
    private var words = ""
    var awaitingReplySince: Long? = null
        private set

    fun observe(now: Long, rms: Int, frameMs: Int): Boolean {
        if (rms < 420) {
            voicedMs = 0
            if (lastVoice?.let { now - it >= 240 } == true) speechStarted = false
            return false
        }
        lastVoice = now
        voicedMs += frameMs
        if (voicedMs < 100) return false
        checkedOrdinarySilence = false
        awaitingReplySince = now
        if (speechStarted) return false
        speechStarted = true
        callerTurnStarted = true
        referenceReplyDeadline = 0L
        // Speech energy alone cannot distinguish a returning speaker from hold music.
        if (now >= audibleUntil && !responseOpen) return false
        interrupt()
        return true
    }

    fun transcript(fragment: String, now: Long) {
        if (fragment.isBlank()) return
        lastCallerText = now
        checkedOrdinarySilence = false
        if (callerTurnStarted) words = ""
        callerTurnStarted = false
        words = when {
            fragment.startsWith(words, ignoreCase = true) -> fragment
            words.endsWith(fragment, ignoreCase = true) -> words
            else -> "$words ${fragment.trim()}"
        }.trim().takeLast(240)
        val phrase = words.trim().lowercase().trimEnd('.', '?', '!', '।')
        val minuteRequest = MINUTE_REQUEST.matches(phrase)
        if (hold && !minuteRequest && !HOLD.matches(phrase) && !HOLD.matches(fragment.trim().lowercase()) &&
            fragment.count(Char::isLetter) >= 2) {
            hold = false
            checkAt = null
        }
        if (minuteRequest) {
            if (!hold) beginHold(now, 60)
        } else if (!hold && HOLD.matches(phrase)) {
            beginHold(now, null)
            if (LONG_WAIT.containsMatchIn(phrase)) checkAt = null
        }
    }

    fun beginHold(now: Long, seconds: Int?) {
        if (!hold) {
            hold = true
            allowHoldReply = true
            checkAt = now + 15_000
        }
        if (seconds != null && seconds > 0) checkAt = now + maxOf(15_000L, seconds * 1000L)
    }

    fun awaitingReferenceReply(now: Long) { referenceReplyDeadline = now + 15_000 }

    fun pollCheckIn(now: Long): Boolean {
        if (!hold) {
            if (now < referenceReplyDeadline) return false
            val quietSince = maxOf(lastCallerText, lastVoice ?: startedAt, audibleUntil)
            if (checkedOrdinarySilence || responseOpen || discardResponse || now - quietSince < 8_000) return false
            checkedOrdinarySilence = true
            return true
        }
        val due = checkAt ?: return false
        if (now < due || lastVoice?.let { now - it < 15_000 } == true) return false
        checkAt = null
        allowHoldReply = true
        return true
    }

    fun markResponseMeasured() { awaitingReplySince = null }

    fun permitsOutput() = !discardResponse && (!hold || allowHoldReply)

    fun audio(now: Long, durationMs: Long): Boolean {
        if (speechStarted && lastVoice?.let { now - it < 80 } == true) discardResponse = true
        if (!permitsOutput()) return false
        referenceReplyDeadline = 0L
        responseOpen = true
        audibleUntil = maxOf(now, audibleUntil) + durationMs
        markResponseMeasured()
        return true
    }

    fun interrupt(serverConfirmed: Boolean = false) {
        referenceReplyDeadline = 0L
        discardResponse = serverConfirmed || discardResponse || responseOpen
        audibleUntil = 0
    }

    fun complete() {
        if (responseOpen && hold) allowHoldReply = false
        responseOpen = false
        discardResponse = false
        words = ""
    }

    private companion object {
        val MINUTE_REQUEST = Regex("""(?:please )?(?:just )?wait (?:for )?(?:a|one|1) minute(?: please)?""")
        val HOLD = Regex("""(?:please\s+)?(?:hold on|one (?:second|moment)|just (?:a |one )(?:second|moment)|give me (?:a|one|two|\d+) (?:minutes?|seconds?)|let me check|can you (?:hold on|wait)|please wait|ek (?:minute|min|second)(?: rukiye)?|rukiye|ruko|एक (?:मिनट|सेकंड)(?: रुकिए)?|रुकिए|रुको)(?: please)?""")
        val LONG_WAIT = Regex("""minute|min\b|मिनट|\d+|two""")
    }
}
