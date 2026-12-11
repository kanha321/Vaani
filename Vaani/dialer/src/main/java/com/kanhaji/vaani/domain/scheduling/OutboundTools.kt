package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.domain.GeminiFunctionCall
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal object OutboundTools {
    fun declarations(): JsonArray = JsonArray(listOf(buildJsonObject {
        putJsonArray("functionDeclarations") {
            add(declaration("report_outcome", "Record the result and any follow-up before finishing.", "status", "summary", "followUp"))
            add(declaration("report_call_type", "Classify the recipient as HUMAN, VOICEMAIL, IVR, or ANNOUNCEMENT.", "type"))
            add(declaration("request_takeover", "Ask the user to take over if the recipient wants to speak to them.", "reason"))
            add(declaration("end_call", "Request to end the call after the outcome and closing turn.", "reason"))
        }
    }))

    private fun declaration(name: String, description: String, vararg fields: String) = buildJsonObject {
        put("name", name)
        put("description", description)
        putJsonObject("parameters") {
            put("type", "OBJECT")
            putJsonObject("properties") {
                fields.forEach { field ->
                    putJsonObject(field) {
                        put("type", "STRING")
                        if (field == "status") putJsonArray("enum") {
                            listOf("SUCCESS", "DECLINED", "PARTIAL", "STOP_REQUESTED").forEach { add(JsonPrimitive(it)) }
                        }
                        if (field == "type") putJsonArray("enum") {
                            listOf("HUMAN", "VOICEMAIL", "IVR", "ANNOUNCEMENT").forEach { add(JsonPrimitive(it)) }
                        }
                    }
                }
            }
            putJsonArray("required") { fields.filterNot { it == "followUp" }.forEach { add(JsonPrimitive(it)) } }
        }
    }
}

internal class SimulatedOutboundTools {
    private val responses = mutableMapOf<String, String>()
    private var reported = false
    var complete = false
        private set

    fun handle(call: GeminiFunctionCall): String {
        if (call.id.isBlank()) return "Missing tool call ID."
        return responses.getOrPut(call.id) {
            fun field(name: String) = (call.arguments?.get(name) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            when (call.name) {
                "report_outcome" -> {
                    val valid = field("status") in setOf("SUCCESS", "DECLINED", "PARTIAL", "STOP_REQUESTED") &&
                        (field("summary")?.length ?: 0) in 1..500 && (field("followUp")?.length ?: 0) <= 500
                    if (valid) {
                        reported = true
                        "Dry run outcome accepted."
                    } else "Provide a supported status and a short summary."
                }
                "report_call_type" -> if (field("type") in setOf("HUMAN", "VOICEMAIL", "IVR", "ANNOUNCEMENT")) {
                    "Dry run classification accepted."
                } else "Unsupported call type."
                "request_takeover" -> "This is a dry run. No user takeover is available. Finish politely."
                "end_call" -> if (reported) {
                    complete = true
                    "Dry run end accepted."
                } else "Report the outcome first."
                else -> "Unsupported tool."
            }
        }
    }
}
