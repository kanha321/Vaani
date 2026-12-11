package com.kanhaji.vaani.domain.assistant

import com.kanhaji.vaani.domain.GeminiFunctionCall
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

internal class AssistantProposals(private val clock: Clock, val directory: ContactCandidates = ContactCandidates()) {
    private var requestedAt = clock.millis()
    private val anchors = mutableMapOf<String, Long>()
    var turn = ""
        private set
    private var explicitDeadline = false
    private var allowReplacement = false
    private var personalCall = false
    private val unresolved = UnresolvedTask()
    fun localTime() = java.time.ZonedDateTime.now(clock).toString()
    fun beginUserTurn(text: String = "") {
        requestedAt = clock.millis()
        turn = UUID.randomUUID().toString()
        anchors[turn] = requestedAt
        allowReplacement = true
        if (DirectCallRequest.userWillSpeak(text)) personalCall = true
    }

    fun useDirectNumber(number: String) = localNumber(number)

    fun takeOverPending(): AssistantProposal.Call? {
        val call = pending as? AssistantProposal.Call ?: return null
        personalCall = true
        return call.copy(goal = "").also { pending = it }
    }

    private val seenCalls = mutableSetOf<String>()
    val choices get() = directory.choices
    var pending: AssistantProposal? = null
        private set

    fun select(choice: AssistantRecipient): AssistantRecipient? =
        choices.firstOrNull { it == choice }?.also { directory.choices = emptyList() }

    fun localNumber(number: String): AssistantRecipient? {
        val trimmed = number.trim()
        if (!trimmed.matches(Regex("""\+?[0-9][0-9 ().-]{6,31}"""))) return null
        if (trimmed.count(Char::isDigit) !in 7..15) return null
        return directory.register("Private number", "", trimmed)
    }

    fun handle(call: GeminiFunctionCall, contacts: List<Contact>): String {
        if (call.id.isBlank()) return "Tool call ID is required."
        if (call.name == AssistantTools.HELP) return AssistantTools.capabilities()
        if (seenCalls.size >= 256 || !seenCalls.add(call.id)) return "Tool request is no longer available."
        fun provided(key: String) = (call.arguments?.get(key) as? JsonPrimitive)
            ?.takeIf { it.isString }?.contentOrNull?.trim().orEmpty()
        fun field(key: String) = provided(key).ifBlank {
            if (pending == null) unresolved.get(key) else ""
        }
        val prior = pending
        if (prior != null && (!allowReplacement || field("revision") != prior.id)) return "Use the current draft revision to edit it."
        if (call.name == AssistantTools.LOOKUP) {
            if (prior == null) unresolved.stage(call.arguments, turn)
            directory.corrected(field("correctedQuery"))
            return directory.lookup(field("name"), contacts)
        }
        val ref = field(AssistantTools.RECIPIENT)
        val recipient = (if (ref.isEmpty()) prior?.recipient else directory.get(ref)) ?: return "Use the device-selected recipient or resolve a contact by name."
        pending = when (call.name) {
            AssistantTools.CALL -> AssistantProposal.Call(call.id, recipient, if (personalCall || field("speaker") == "user") "" else AssistantPrivacy.redact(field(AssistantTools.GOAL)).take(2000).ifBlank { (prior as? AssistantProposal.Call)?.goal.orEmpty() })
            AssistantTools.SCHEDULE -> {
                if (personalCall) return "The user wants to speak personally. Ask whether to place a personal call now."
                val old = (prior as? AssistantProposal.Schedule)?.draft
                val anchor = anchors[provided("timeTurn").ifBlank { if (provided(AssistantTools.DELAY).isBlank()) unresolved.timeTurn.orEmpty() else "" }] ?: requestedAt
                val delay = field(AssistantTools.DELAY)
                val local = field(AssistantTools.START)
                val start = when {
                    delay.isBlank() && local.isBlank() -> old?.startsAt
                    delay.isBlank() -> epoch(local)
                    local.isNotBlank() -> null
                    else -> delay.toLongOrNull()?.takeIf { it > 0 }?.let {
                        runCatching { Math.addExact(anchor, Math.multiplyExact(it, 60_000L)) }.getOrNull()
                    }
                } ?: return "Provide one future start time or a positive delay in minutes."
                val deadline = field(AssistantTools.END)
                val end = when {
                    deadline.isNotBlank() -> epoch(deadline)
                    explicitDeadline && old != null -> old.endsAt
                    else -> runCatching { Math.addExact(start, 300_000L) }.getOrNull()
                }
                val goal = AssistantPrivacy.redact(field(AssistantTools.GOAL)).trim().ifBlank { old?.goal.orEmpty() }
                if (end == null || start <= clock.millis() || end <= start || goal.length !in 1..2000) {
                    return "Ask for a valid future time and the call task."
                }
                explicitDeadline = deadline.isNotBlank() || (old != null && explicitDeadline)
                AssistantProposal.Schedule(call.id, recipient, ScheduleDraft(
                    number = recipient.number, subscriptionId = -1, startsAt = start, endsAt = end,
                    zoneId = clock.zone.id, goal = goal, allowedInfo = AssistantPrivacy.redact(field("facts")).ifBlank { old?.allowedInfo.orEmpty() }, endCondition = AssistantPrivacy.redact(field(AssistantTools.FINISH)).take(2000).ifBlank { old?.endCondition ?: "Finish once the stated task is complete." },
                    voicemail = "", maxAttempts = 1, overrideQuietHours = false
                ))
            }
            else -> return "Unsupported tool."
        }
        unresolved.clear()
        allowReplacement = false
        directory.choices = emptyList()
        return "Read back the recipient, task and timing. Ask for spoken confirmation. No action has been taken."
    }

    fun resetReview() {
        pending = null
        directory.clear()
        unresolved.clear()
        personalCall = false
        explicitDeadline = false
    }

    fun take(id: String): AssistantProposal? = pending?.takeIf { it.id == id }?.also { resetReview() }

    fun cancel(ids: List<String>) {
        if (pending?.id in ids) pending = null
    }

    private fun epoch(value: String): Long? = runCatching {
        val time = LocalDateTime.parse(value)
        time.toInstant(clock.zone.rules.getValidOffsets(time).single()).toEpochMilli()
    }.getOrNull()
}
