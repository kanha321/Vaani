package com.kanhaji.vaani.domain

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal object GeminiLiveTools {
    const val TOOL_END_CALL = "end_call"

    fun buildToolsSetupArray(includeHold: Boolean = false): JsonArray = buildJsonArray {
        add(buildJsonObject {
            putJsonArray("functionDeclarations") {
                if (includeHold) add(CallHoldTool.declaration)
                add(buildJsonObject {
                    put("name", TOOL_END_CALL)
                    put(
                        "description",
                        "Hang up and disconnect the active phone call after a brief goodbye when the caller or user asks to cut, hang up, or end the call, or finishes with a clear goodbye."
                    )
                    putJsonObject("parameters") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("reason") {
                                put("type", "STRING")
                                put("description", "Short reason for disconnecting the call.")
                            }
                        }
                    }
                })
            }
        })
    }

    fun buildToolResponseJson(id: String, name: String, result: String): String = buildJsonObject {
        putJsonObject("toolResponse") {
            putJsonArray("functionResponses") {
                add(buildJsonObject {
                    if (id.isNotBlank()) put("id", id)
                    put("name", name)
                    putJsonObject("response") {
                        val structured = if (name in setOf(com.kanhaji.vaani.domain.library.ReferenceLibrary.READ, CallContextTools.HISTORY, CallContextTools.CALLBACK, CallContextTools.OUTCOME))
                            runCatching { Json.parseToJsonElement(result) as? JsonObject }.getOrNull() else null
                        if (structured != null) put("result", structured) else put("result", result)
                    }
                })
            }
        }
    }.toString()

    fun parseToolEvents(root: JsonObject, out: MutableList<GeminiServerEvent>) {
        val calls = root["toolCall"]?.jsonObject?.get("functionCalls")?.jsonArray
            ?.mapNotNull { elem ->
                val obj = elem.jsonObject
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val args = obj["args"] as? JsonObject
                GeminiFunctionCall(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    name = name,
                    reason = (args?.get("reason") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull,
                    arguments = args
                )
            }
        if (!calls.isNullOrEmpty()) out.add(GeminiServerEvent.ToolCall(calls))

        val cancelledIds = root["toolCallCancellation"]?.jsonObject?.get("ids")?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf(String::isNotBlank) }
        if (!cancelledIds.isNullOrEmpty()) out.add(GeminiServerEvent.ToolCallCancellation(cancelledIds))
    }
}
