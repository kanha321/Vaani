package com.kanhaji.vaani.domain

import com.kanhaji.vaani.domain.assistant.AssistantPrivacy
import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.model.SavedTranscriptSpeaker
import java.time.Instant
import kotlinx.serialization.json.*

internal object PreviousCallHistory {
    private const val MAX_BYTES = 4096
    private val email = Regex("""[\w.+-]+@[\w.-]+\.[A-Za-z]{2,}""")
    private val contactFields = Regex("(?i)\\b(?:address|contact name|phone|email)\\s*:\\s*[^\\n;]+")

    // A legacy local-format number has no trusted country provenance.
    private fun legacyInternationalNumber(value: String): String? {
        if (!value.matches(Regex("""\+[0-9][0-9 ().-]*"""))) return null
        return ("+" + value.filter(Char::isDigit)).takeIf { it.matches(Regex("""\+[1-9][0-9]{6,14}""")) }
    }

    fun response(
        history: List<SavedCallTranscript>,
        number: String,
        activeIds: Set<String>,
        startedAt: Long,
        topic: String
    ): String {
        val matches = history.asSequence().filter {
            it.callId.startsWith("call_") && it.callId !in activeIds && it.endedAtMs <= startedAt &&
                (it.verifiedPartyNumber ?: it.number.takeUnless { _ -> it.verifiedHistoryScope == true }?.let(::legacyInternationalNumber)) == number
        }.groupBy { it.callId }.values.sortedByDescending { segments -> segments.maxOf { it.endedAtMs } }.take(2)
        if (matches.isEmpty()) return """{"status":"unavailable"}"""
        var truncated = false
        val conversations = matches.map { segments ->
            buildJsonObject {
                put("date", Instant.ofEpochMilli(segments.minOf { it.startedAtMs }).toString())
                put("turns", JsonArray(emptyList()))
            }
        }.toMutableList()
        fun wire() = buildJsonObject {
            put("conversations", JsonArray(conversations))
            put("truncated", truncated)
        }.toString()
        val keywords = topic.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length >= 4 }.toSet()
        for ((slot, segments) in matches.withIndex()) {
            val date = Instant.ofEpochMilli(segments.minOf { it.startedAtMs }).toString()
            val names = segments.mapNotNull { it.contactName?.trim()?.takeIf(String::isNotBlank) }.distinct()
            val ordered = segments.flatMap { it.lines }.sortedBy { it.timestampMs }
            val hits = ordered.indices.filter { index -> keywords.any { ordered[index].text.contains(it, true) } }
            val indices = if (hits.isEmpty()) ordered.indices.toList()
                else hits.flatMap { listOf(it - 1, it, it + 1) }.filter { it in ordered.indices }.distinct().sorted()
            truncated = truncated || indices.size < ordered.size
            val turns = mutableListOf<JsonObject>()
            fun conversation() = buildJsonObject { put("date", date); put("turns", JsonArray(turns.toList())) }
            for (index in indices) {
                val line = ordered[index]
                var text = AssistantPrivacy.redactForHistory(line.text)
                text = contactFields.replace(email.replace(text, "[contact detail removed]"), "[contact detail removed]")
                for (name in names) text = text.replace(Regex("""(?<!\p{L})${Regex.escape(name)}(?!\p{L})""", RegexOption.IGNORE_CASE), "[name removed]")
                if (text.length > 900) truncated = true
                turns.add(buildJsonObject {
                    put("speaker", if (line.speaker == SavedTranscriptSpeaker.CALLER) "caller" else "assistant")
                    put("text", text.take(900))
                })
                conversations[slot] = conversation()
                if (wire().encodeToByteArray().size > MAX_BYTES) {
                    turns.removeAt(turns.lastIndex)
                    conversations[slot] = conversation()
                    truncated = true
                    break
                }
            }
        }
        return wire()
    }
}
