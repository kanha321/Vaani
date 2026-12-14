package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.domain.assistant.AssistantPrivacy
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal object TaskContinuationContext {
    fun redacted(draft: ScheduleDraft) = draft.copy(
        number = "",
        goal = AssistantPrivacy.redactForHistory(draft.goal),
        allowedInfo = AssistantPrivacy.redactForHistory(draft.allowedInfo),
        endCondition = AssistantPrivacy.redactForHistory(draft.endCondition),
        voicemail = AssistantPrivacy.redactForHistory(draft.voicemail)
    )

    fun brief(draft: ScheduleDraft, now: Long): String = buildJsonObject {
        put("goal", AssistantPrivacy.redactForHistory(draft.goal))
        put("allowedFacts", AssistantPrivacy.redactForHistory(draft.allowedInfo))
        put("endCondition", AssistantPrivacy.redactForHistory(draft.endCondition))
        val start = draft.taskStartAt
        if (start != null) {
            val formatter = DateTimeFormatter.ofPattern("d MMMM uuuu 'at' HH:mm z", Locale.ENGLISH)
                .withZone(ZoneId.of(draft.zoneId))
            put("originalTimeWording", AssistantPrivacy.redactForHistory(draft.taskTimeText.orEmpty()))
            put("taskStart", formatter.format(Instant.ofEpochMilli(start)))
            draft.taskEndAt?.let { put("taskEnd", formatter.format(Instant.ofEpochMilli(it))) }
            put("proposedTimePassed", now >= (draft.taskEndAt ?: start))
        } else {
            put("relativeTimePolicy", "No confirmed task date. Never reinterpret an old relative date from today's date. Ask for clarification if a date matters.")
        }
    }.toString()

    fun chooseTopic(topic: String, tasks: List<String>): Int? {
        val terms = tokens(topic)
        if (terms.isEmpty()) return null
        val words = tasks.map(::tokens)
        return words.indices.singleOrNull { index ->
            val otherWords = words.filterIndexed { other, _ -> other != index }.flatten().toSet()
            val distinctive = words[index] - otherWords
            terms.any { it in distinctive } && terms.none { it in otherWords && it !in words[index] }
        }
    }

    private fun tokens(text: String): Set<String> = Regex("[\\p{L}\\p{N}]+")
        .findAll(text.lowercase(Locale.ROOT)).map { it.value }
        .filter { it.length >= 3 && it !in commonWords }.toSet()

    private val commonWords = setOf("the", "about", "call", "ask", "tell", "them", "for", "you", "earlier", "please", "returning", "was", "that", "this")
}
