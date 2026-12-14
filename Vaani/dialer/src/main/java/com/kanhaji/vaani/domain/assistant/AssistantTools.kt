package com.kanhaji.vaani.domain.assistant

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal object AssistantTools {
    const val READBACK = "read_back_draft"
    const val CONFIRM = "confirm_reviewed_call"
    const val CANCEL = "cancel_draft"
    const val PERSON = "choose_person"
    const val HELP = "describe_capabilities"
    const val LOOKUP = "resolve_contact"
    const val CALL = "propose_call"
    const val SCHEDULE = "propose_schedule"
    const val RECIPIENT = "recipientRef"
    const val DELAY = "delayMinutes"
    const val START = "startLocal"
    const val END = "endLocal"
    const val GOAL = "goal"
    const val FINISH = "endCondition"

    private data class Tool(
        val name: String, val capability: String, val instructions: String,
        val required: List<String>, val optional: List<String> = emptyList()
    )

    private val tools = listOf(
        Tool(READBACK, "", "Read back the current device draft after questions or interruptions.", listOf("turn")),
        Tool(CONFIRM, "", "Only for an unqualified affirmative answer to the most recent complete readback. Copy the device replyToken and revision. Never combine with edits.", listOf("revision", "replyToken"), listOf("allowQuietHours")),
        Tool(CANCEL, "", "Cancel on user request. Copy the current user turn.", listOf("turn")),
        Tool(HELP, "", "Describe the features available in this vDialer Live session.", emptyList()),
        Tool(PERSON, "", "Select the person the user identified and retrieve their number choices.", listOf("personRef")),
        Tool(LOOKUP, "I can find a saved contact and help you choose between matching names or numbers by voice.",
            "Find a contact by name on this device.", listOf("name"), listOf("revision", "correctedQuery", GOAL, START, END, DELAY, FINISH, "facts", "speaker", "taskTimeText", "taskStartLocal", "taskEndLocal", "taskTimeTurn")),
        Tool(CALL, "I can call a contact or a number you dictate. You can speak yourself, or give me a task to discuss when they answer.",
            "Request an immediate call. Use a device-issued recipientRef. Include goal when Vaani should speak. For a time to discuss, use the same taskTime fields as propose_schedule. Set speaker to user and omit goal for a personal call.",
            emptyList(), listOf(RECIPIENT, GOAL, "speaker", "revision", "simOption", "facts", FINISH, "taskTimeText", "taskStartLocal", "taskEndLocal", "taskTimeTurn")),
        Tool(SCHEDULE, "I can schedule a call for a particular time or after a delay and carry your task into that call.",
            "Request a scheduled call. Provide delayMinutes as a whole-minute string or startLocal as YYYY-MM-DDTHH:MM. Use endLocal only for an explicit deadline to place the call. For time to discuss, supply taskTimeText plus taskStartLocal and optional taskEndLocal in YYYY-MM-DDTHH:MM, resolved against when the user supplied the phrase. Keep those separate from dialing times.",
            emptyList(), listOf(RECIPIENT, GOAL, DELAY, START, END, FINISH, "timeTurn", "facts", "revision", "simOption", "taskTimeText", "taskStartLocal", "taskEndLocal", "taskTimeTurn"))
    )

    fun capabilities(): String = tools.map { it.capability }.filter(String::isNotBlank).joinToString(" ") +
        " You can confirm by voice and choose a calling SIM when there is more than one."

    fun declarations() = JsonArray(listOf(buildJsonObject {
        putJsonArray("functionDeclarations") { tools.forEach { add(declaration(it)) } }
    }))

    private fun declaration(tool: Tool) = buildJsonObject {
        put("name", tool.name)
        put("description", tool.instructions)
        if (tool.required.isEmpty() && tool.optional.isEmpty()) return@buildJsonObject
        putJsonObject("parameters") {
            put("type", "OBJECT")
            val fields = (tool.required + tool.optional + "turn").distinct()
            putJsonObject("properties") {
                fields.forEach { field -> putJsonObject(field) { put("type", "STRING") } }
            }
            putJsonArray("required") { (tool.required + "turn").distinct().forEach { add(JsonPrimitive(it)) } }
        }
    }
}
