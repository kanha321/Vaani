package com.kanhaji.vaani.domain.assistant

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull

/** Details spoken before a recipient has been resolved. Only explicit changes replace them. */
internal class UnresolvedTask {
    private val fields = mutableMapOf<String, String>()
    var timeTurn: String? = null
        private set

    var taskTimeTurn: String? = null
        private set

    fun stage(args: JsonObject?, turn: String) {
        val allowed = listOf(AssistantTools.GOAL, AssistantTools.FINISH, AssistantTools.DELAY,
            AssistantTools.START, AssistantTools.END, "speaker", "facts", "taskTimeText", "taskStartLocal", "taskEndLocal")
        for (key in allowed) {
            val value = (args?.get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
            if (key == AssistantTools.DELAY || key == AssistantTools.START) {
                fields.remove(if (key == AssistantTools.DELAY) AssistantTools.START else AssistantTools.DELAY)
                timeTurn = turn
            }
            if (key == "taskTimeText" || key == "taskStartLocal") taskTimeTurn = turn
            fields[key] = when (key) {
                AssistantTools.GOAL, AssistantTools.FINISH, "facts" -> AssistantPrivacy.redact(value)
                else -> value
            }.take(2000)
        }
    }

    fun get(key: String) = fields[key].orEmpty()
    fun clear() { fields.clear(); timeTurn = null; taskTimeTurn = null }
}
