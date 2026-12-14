package com.kanhaji.vaani.domain

import kotlinx.serialization.json.*

internal object CallContextTools {
    const val HISTORY = "read_previous_conversations"
    const val CALLBACK = "resolve_callback_task"
    const val OUTCOME = "report_scheduled_task_outcome"

    fun addTo(tools: JsonArray, config: GeminiSetupConfig) = buildJsonArray {
        tools.forEach { add(it) }
        val extra = buildJsonArray {
            if (config.callHistoryTool) add(tool(HISTORY, "Read up to two earlier completed calls with this caller when needed.", "topic", blocking = true))
            if (config.callbackTaskTool) add(tool(CALLBACK, "After the caller confirms they are returning the call, resolve the pending task using the topic they gave. Leave topic blank only if no topic was stated.", "topic"))
            if (config.scheduledOutcomeTool) add(tool(OUTCOME, "Report completed only when the stated goal was met. Report declined only if the recipient refused the task or asked to stop calling.", "status"))
        }
        if (extra.isNotEmpty()) add(buildJsonObject { put("functionDeclarations", extra) })
    }

    private fun tool(name: String, description: String, field: String, blocking: Boolean = false) = buildJsonObject {
        put("name", name)
        put("description", description)
        if (blocking) put("behavior", "BLOCKING")
        putJsonObject("parameters") {
            put("type", "OBJECT")
            putJsonObject("properties") { putJsonObject(field) { put("type", "STRING") } }
            if (name == OUTCOME) putJsonArray("required") { add(JsonPrimitive(field)) }
        }
    }
}
