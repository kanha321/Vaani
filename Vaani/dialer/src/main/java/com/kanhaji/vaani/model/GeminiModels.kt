package com.kanhaji.vaani.model

enum class AutoAnswerScope(val label: String, val description: String) {
    ALL("All incoming calls", "Everyone calling goes to Vaani if unanswered"),
    CONTACTS_ONLY("Saved contacts only", "Only saved contacts trigger auto-answer"),
    UNKNOWN_ONLY("Unknown callers only", "Only unsaved numbers go to Vaani screening")
}

data class GeminiConfig(
    val apiKeyMasked: String = "",
    val hasApiKey: Boolean = false,
    val modelId: String = DEFAULT_MODEL,
    val thinkingLevel: String = DEFAULT_THINKING_LEVEL,
    val voiceName: String = DEFAULT_VOICE,
    val personalInstructions: String = "",
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val monitorLocally: Boolean = false,
    val autoMuteMic: Boolean = true,
    val autoAnswerEnabled: Boolean = false,
    val autoAnswerDelaySeconds: Int = DEFAULT_AUTO_ANSWER_DELAY_SECONDS,
    val autoAnswerScope: AutoAnswerScope = AutoAnswerScope.ALL,
    val autoRecordCalls: Boolean = false,
    val recordingDirUri: String? = null,
    val callReferenceIds: Set<String> = emptySet(),
    val usePreviousCallTranscripts: Boolean = false,
    val legacyMicrophoneMute: Boolean = false
) {
    companion object {
        const val DEFAULT_MODEL = "gemini-4-live"
        const val DEFAULT_THINKING_LEVEL = "MINIMAL"
        const val DEFAULT_VOICE = "Puck"
        const val DEFAULT_AUTO_ANSWER_DELAY_SECONDS = 15
        const val MIN_AUTO_ANSWER_DELAY_SECONDS = 0
        const val MAX_AUTO_ANSWER_DELAY_SECONDS = 30
        const val DEFAULT_SYSTEM_PROMPT = "Take a message when someone needs me. Confirm important details before finishing."
        const val LEGACY_SYSTEM_PROMPT =
            "You are answering a phone call on behalf of the user. Speak concisely, naturally, and politely. Take messages clearly if the caller needs the user."

        val PRESET_MODELS = listOf(
            "gemini-4-live",
            "gemini-4-live-translate",
            "gemini-3.8-live",
            "gemini-3.8-live-extended-thinking"
        )

        val THINKING_LEVELS = listOf("MINIMAL", "LOW", "MEDIUM", "HIGH")

        val PRESET_VOICES = listOf("Puck", "Kore", "Charon", "Fenrir", "Aoede", "Leda", "Orus", "Zephyr")
    }
}

enum class AiCallStatus {
    IDLE,
    PREPARING,
    CONNECTING,
    LISTENING,
    SPEAKING,
    ERROR
}

enum class TranscriptSpeaker {
    CALLER,
    GEMINI
}

data class TranscriptEntry(
    val id: Long,
    val speaker: TranscriptSpeaker,
    val text: String,
    val timestampMs: Long
)

data class AiCallSessionState(
    val status: AiCallStatus = AiCallStatus.IDLE,
    val activeCallId: String? = null,
    val localMonitorEnabled: Boolean = false,
    val transcripts: List<TranscriptEntry> = emptyList(),
    val errorMessage: String? = null
)

enum class AudioTestMode {
    NONE,
    TX_TONE,
    RX_CAPTURE,
    ECHO_LOOP
}

data class AudioDiagnosticsState(
    val activeTest: AudioTestMode = AudioTestMode.NONE,
    val txChunks: Long = 0L,
    val rxChunks: Long = 0L,
    val rxRms: Int = 0,
    val monitorRxLocally: Boolean = false,
    val errorMessage: String? = null
)
