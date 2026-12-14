package com.kanhaji.vaani.domain

import java.util.Base64
import com.kanhaji.vaani.domain.assistant.AssistantTools
import com.kanhaji.vaani.domain.scheduling.OutboundTools
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

object GeminiProtocol {

    private val json = Json { ignoreUnknownKeys = true }

    fun buildSetupJson(config: GeminiSetupConfig): String {
        val modelPath = if (config.modelId.startsWith("models/")) config.modelId else "models/${config.modelId}"
        return buildJsonObject {
            putJsonObject("setup") {
                put("model", modelPath)
                putJsonObject("generationConfig") {
                    putJsonArray("responseModalities") { add(JsonPrimitive("AUDIO")) }
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") {
                            putJsonObject("prebuiltVoiceConfig") {
                                put("voiceName", config.voiceName.ifBlank { "Puck" })
                            }
                        }
                    }
                    if (config.thinkingLevel.isNotBlank() && config.modelId.startsWith("gemini-4")) {
                        putJsonObject("thinkingConfig") { put("thinkingLevel", config.thinkingLevel) }
                    }
                }
                if (config.systemInstruction.isNotBlank()) {
                    putJsonObject("systemInstruction") {
                        putJsonArray("parts") { add(buildJsonObject { put("text", config.systemInstruction) }) }
                    }
                }
                addTurnTaking(config, modelPath)
                val sessionTools = when {
                    config.personalAssistant -> AssistantTools.declarations()
                    config.outbound -> OutboundTools.declarations(config.turnTaking != null)
                    else -> GeminiLiveTools.buildToolsSetupArray(config.turnTaking != null)
                }
                put("tools", CallContextTools.addTo(if (config.referenceLibrary) withLibraryTool(sessionTools) else sessionTools, config))
                if (!config.personalAssistant) putJsonObject("inputAudioTranscription") {}
                putJsonObject("outputAudioTranscription") {}
                if (!config.personalAssistant) {
                    putJsonObject("sessionResumption") { config.resumptionHandle?.let { put("handle", it) } }
                }
                putJsonObject("contextWindowCompression") {
                    if (config.personalAssistant) put("triggerTokens", 6000)
                    putJsonObject("slidingWindow") {
                        if (config.personalAssistant) put("targetTokens", 3000)
                    }
                }
            }
        }.toString()
    }

    fun buildAudioInputJson(pcm16k: ByteArray): String {
        val encoded = Base64.getEncoder().encodeToString(pcm16k)
        return buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonObject("audio") {
                    put("mimeType", "audio/pcm;rate=16000")
                    put("data", encoded)
                }
            }
        }.toString()
    }

    fun buildRealtimeTextJson(text: String): String = buildJsonObject {
        putJsonObject("realtimeInput") { put("text", text) }
    }.toString()

    fun buildClientContentJson(prompt: String): String = buildJsonObject {
        putJsonObject("clientContent") {
            putJsonArray("turns") {
                add(buildJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { add(buildJsonObject { put("text", prompt) }) }
                })
            }
            put("turnComplete", true)
        }
    }.toString()

    fun buildToolResponseJson(id: String, name: String, result: String): String =
        GeminiLiveTools.buildToolResponseJson(id, name, result)

    fun parseServerEvents(rawJson: String): List<GeminiServerEvent> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val events = mutableListOf<GeminiServerEvent>()

        root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull?.let {
            events.add(GeminiServerEvent.ServerError(it))
        }
        if (root.containsKey("setupComplete")) events.add(GeminiServerEvent.SetupComplete)

        root["sessionResumptionUpdate"]?.jsonObject?.get("newHandle")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?.let { events.add(GeminiServerEvent.SessionResumptionUpdate(it)) }

        root["goAway"]?.jsonObject?.let { goAway ->
            events.add(GeminiServerEvent.GoAway(goAway["timeLeft"]?.jsonPrimitive?.contentOrNull))
        }

        GeminiLiveTools.parseToolEvents(root, events)
        root["serverContent"]?.jsonObject?.let { parseServerContent(it, events) }
        return events
    }

    fun isIgnorableAck(rawJson: String): Boolean {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return false
        val remaining = root.keys.filterNot { it == "voiceActivity" || it == "usageMetadata" }
        if (remaining.isEmpty()) return true
        if (remaining != listOf("serverContent")) return false
        val sc = root["serverContent"]?.jsonObject ?: return false
        return sc.isEmpty() || (sc.size == 1 && sc.containsKey("generationComplete"))
    }

    private fun parseServerContent(content: JsonObject, out: MutableList<GeminiServerEvent>) {
        if (content["interrupted"]?.jsonPrimitive?.booleanOrNull == true) out.add(GeminiServerEvent.Interrupted)
        content["inputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }?.let { out.add(GeminiServerEvent.CallerTranscript(it)) }
        content["outputTranscription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }?.let { out.add(GeminiServerEvent.ModelTranscript(it)) }

        val parts: JsonArray? = content["modelTurn"]?.jsonObject?.get("parts")?.jsonArray
        parts?.forEach { elem ->
            val inline = elem.jsonObject["inlineData"]?.jsonObject ?: return@forEach
            val mime = inline["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val data = inline["data"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            if (mime.startsWith("audio/pcm")) {
                runCatching { Base64.getDecoder().decode(data) }.getOrNull()?.let { pcm ->
                    if (pcm.isNotEmpty()) out.add(GeminiServerEvent.AudioChunk24k(pcm))
                }
            }
        }
        if (content["turnComplete"]?.jsonPrimitive?.booleanOrNull == true) out.add(GeminiServerEvent.TurnComplete)
    }
}
