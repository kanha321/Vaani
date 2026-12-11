package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

class GeminiProtocolTest {

    @Test
    fun buildSetupJson_gemini4Live_includesModelThinkingVoiceAndCompression() {
        // Arrange
        val cfg = GeminiSetupConfig(
            modelId = "gemini-4-live",
            thinkingLevel = "MINIMAL",
            voiceName = "Puck",
            systemInstruction = "Answer politely.",
            resumptionHandle = "tok_123"
        )

        // Act
        val raw = GeminiProtocol.buildSetupJson(cfg)

        // Assert
        val setup = Json.parseToJsonElement(raw).jsonObject["setup"]!!.jsonObject
        assertThat(setup["model"]!!.jsonPrimitive.content).isEqualTo("models/gemini-4-live")
        assertThat(setup.containsKey("thinkingConfig")).isFalse()
        val genCfg = setup["generationConfig"]!!.jsonObject
        assertThat(genCfg["responseModalities"]!!.jsonArray.single().jsonPrimitive.content).isEqualTo("AUDIO")
        assertThat(genCfg["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content).isEqualTo("MINIMAL")
        assertThat(raw).contains("\"voiceName\":\"Puck\"")
        assertThat(raw).contains("\"handle\":\"tok_123\"")
        assertThat(raw).contains("\"contextWindowCompression\"")
        val toolDecl = setup["tools"]!!.jsonArray.single().jsonObject["functionDeclarations"]!!
            .jsonArray.single().jsonObject
        assertThat(toolDecl["name"]!!.jsonPrimitive.content).isEqualTo("end_call")
    }

    @Test
    fun buildAudioInputJson_pcm16k_encodesBase64With16kMime() {
        // Arrange
        val pcm = byteArrayOf(0x01, 0x02, 0x03, 0x04)

        // Act
        val raw = GeminiProtocol.buildAudioInputJson(pcm)

        // Assert
        assertThat(raw).contains("audio/pcm;rate=16000")
        assertThat(raw).contains("AQIDBA==")
    }

    @Test
    fun buildClientContentJson_greeting_setsUserRoleAndTurnComplete() {
        // Arrange & Act
        val raw = GeminiProtocol.buildClientContentJson("Greet caller")

        // Assert
        assertThat(raw).contains("\"role\":\"user\"")
        assertThat(raw).contains("Greet caller")
        assertThat(raw).contains("\"turnComplete\":true")
    }

    @Test
    fun parseServerEvents_audioAndTranscriptAndInterrupted_extractsAllEvents() {
        // Arrange
        val frame = """
            {
              "serverContent": {
                "interrupted": true,
                "outputTranscription": { "text": "Hello there" },
                "modelTurn": {
                  "parts": [
                    { "inlineData": { "mimeType": "audio/pcm;rate=24000", "data": "AQIDBA==" } }
                  ]
                },
                "turnComplete": true
              },
              "sessionResumptionUpdate": { "newHandle": "handle_99" }
            }
        """.trimIndent()

        // Act
        val events = GeminiProtocol.parseServerEvents(frame)

        // Assert
        assertThat(events.any { it is GeminiServerEvent.Interrupted }).isTrue()
        assertThat(events.any { it == GeminiServerEvent.ModelTranscript("Hello there") }).isTrue()
        val audio = events.filterIsInstance<GeminiServerEvent.AudioChunk24k>().single()
        assertThat(audio.pcm24k).isEqualTo(byteArrayOf(0x01, 0x02, 0x03, 0x04))
        assertThat(events.any { it is GeminiServerEvent.TurnComplete }).isTrue()
        assertThat(events.any { it == GeminiServerEvent.SessionResumptionUpdate("handle_99") }).isTrue()
    }

    @Test
    fun isIgnorableAck_emptyOrGenerationCompleteOrVadOnly_returnsTrue() {
        assertThat(GeminiProtocol.isIgnorableAck("{}")).isTrue()
        assertThat(GeminiProtocol.isIgnorableAck("""{"voiceActivity":{"type":"ACTIVITY_START"}}""")).isTrue()
        assertThat(GeminiProtocol.isIgnorableAck("""{"usageMetadata":{"totalTokenCount":42}}""")).isTrue()
        assertThat(GeminiProtocol.isIgnorableAck("""{"serverContent":{}}""")).isTrue()
        assertThat(GeminiProtocol.isIgnorableAck("""{"serverContent":{"generationComplete":true}}""")).isTrue()
        assertThat(GeminiProtocol.isIgnorableAck("""{"serverContent":{"turnComplete":true}}""")).isFalse()
        assertThat(GeminiProtocol.isIgnorableAck("not-json")).isFalse()
    }

    @Test
    fun buildToolResponseAndParseToolCallEvents_roundTripsEndCallAndCancellation() {
        val rawResp = GeminiProtocol.buildToolResponseJson("call_7", "end_call", "Disconnecting call")
        assertThat(rawResp).contains("\"id\":\"call_7\"")
        assertThat(rawResp).contains("\"name\":\"end_call\"")
        assertThat(rawResp).contains("\"result\":\"Disconnecting call\"")

        val toolCallJson = """
            {
              "toolCall": {
                "functionCalls": [
                  { "id": "call_7", "name": "end_call", "args": { "reason": "caller said bye" } }
                ]
              },
              "toolCallCancellation": { "ids": ["call_6"] }
            }
        """.trimIndent()
        val events = GeminiProtocol.parseServerEvents(toolCallJson)
        val callEvent = events.filterIsInstance<GeminiServerEvent.ToolCall>().single()
        val call = callEvent.calls.single()
        assertThat(call.id).isEqualTo("call_7")
        assertThat(call.name).isEqualTo("end_call")
        assertThat(call.reason).isEqualTo("caller said bye")
        assertThat(call.arguments?.get("reason")?.jsonPrimitive?.content).isEqualTo("caller said bye")
        val cancelEvent = events.filterIsInstance<GeminiServerEvent.ToolCallCancellation>().single()
        assertThat(cancelEvent.ids).containsExactly("call_6")
    }
}
