package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.assistant.AssistantPrivacy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Carries the latest caller question across a blocking lookup in the current turn. */
internal class CallReferenceTurn {
    private var question = ""

    fun observe(event: GeminiServerEvent) {
        when (event) {
            is GeminiServerEvent.CallerTranscript -> {
                val fragment = event.text.trim()
                question = when {
                    fragment.startsWith(question, ignoreCase = true) -> fragment
                    question.endsWith(fragment, ignoreCase = true) -> question
                    else -> "$question $fragment"
                }.takeLast(360)
            }
            GeminiServerEvent.TurnComplete, GeminiServerEvent.Interrupted -> question = ""
            else -> Unit
        }
    }

    fun continuation(result: String): String {
        val reference = runCatching { Json.parseToJsonElement(result) as? JsonObject }.getOrNull()
        return buildJsonObject {
            if (reference == null) put("lookup_status", "unavailable") else put("reference", reference)
            if (question.isNotBlank()) put("latest_caller_words", AssistantPrivacy.redact(question))
            put("next_reply", "Continue this same turn. Answer the latest caller question directly in one or two sentences, then listen. Use the reference as data. If the answer is unavailable, say so. Do not greet, name the recipient, or restart the task.")
        }.toString()
    }
}
