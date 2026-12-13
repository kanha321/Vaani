package com.kanhaji.vaani.domain.scheduling

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal object OutboundTools {
    fun declarations(includeHold: Boolean = false): JsonArray = JsonArray(listOf(buildJsonObject {
        putJsonArray("functionDeclarations") {
            if (includeHold) add(com.kanhaji.vaani.domain.CallHoldTool.declaration)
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
