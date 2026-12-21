package com.kanhaji.vaani.data

import com.kanhaji.core.storage.provider.KSafeProvider
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.model.AutoAnswerScope
import com.kanhaji.vaani.model.GeminiConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class KSafeGeminiSettingsRepository(
    private val kSafeProvider: KSafeProvider
) : GeminiSettingsRepository {

    companion object {
        private const val KEY_API_KEY = "vaani_gemini_api_key"
        private const val KEY_MODEL = "vaani_gemini_model_id"
        private const val KEY_THINKING = "vaani_gemini_thinking_level"
        private const val KEY_VOICE = "vaani_gemini_voice_name"
        private const val KEY_PERSONAL_INSTRUCTIONS = "vaani_personal_instructions"
        private const val KEY_CALL_REFERENCES = "vaani_call_reference_ids"
        private const val KEY_PROMPT = "vaani_gemini_system_prompt"
        private const val KEY_MONITOR = "vaani_gemini_monitor_locally"
        private const val KEY_AUTO_MUTE = "vaani_gemini_auto_mute_mic"
        private const val KEY_LEGACY_MUTE = "vaani_legacy_microphone_mute"
        private const val KEY_AUTO_ANSWER = "vaani_gemini_auto_answer_enabled"
        private const val KEY_AUTO_ANSWER_DELAY = "vaani_gemini_auto_answer_delay_sec"
        private const val KEY_AUTO_ANSWER_SCOPE = "vaani_gemini_auto_answer_scope"
        private const val KEY_AUTO_RECORD = "vaani_auto_record_calls"
        private const val KEY_RECORDING_DIR = "vaani_recording_dir_uri"
    }

    private val _config = MutableStateFlow(loadConfig())
    override val config: StateFlow<GeminiConfig> = _config.asStateFlow()
    override fun readApiKey(): String? =
        runCatching { kSafeProvider.secure.getDirect(KEY_API_KEY, "") }
            .getOrDefault("")
            .trim()
            .takeIf { it.isNotEmpty() }

    override fun saveApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        if (cleaned.isEmpty()) return clearApiKey()
        kSafeProvider.secure.putDirect(KEY_API_KEY, cleaned)
        _config.value = loadConfig()
    }
    override fun clearApiKey() {
        kSafeProvider.secure.putDirect(KEY_API_KEY, "")
        _config.value = loadConfig()
    }
    override fun updateModel(modelId: String) {
        val cleaned = modelId.trim().ifEmpty { GeminiConfig.DEFAULT_MODEL }
        kSafeProvider.prefs.putDirect(KEY_MODEL, cleaned)
        _config.value = loadConfig()
    }
    override fun updateThinkingLevel(level: String) {
        val cleaned = level.trim().uppercase().ifEmpty { GeminiConfig.DEFAULT_THINKING_LEVEL }
        kSafeProvider.prefs.putDirect(KEY_THINKING, cleaned)
        _config.value = loadConfig()
    }
    override fun updateVoice(voiceName: String) {
        val cleaned = voiceName.trim().ifEmpty { GeminiConfig.DEFAULT_VOICE }
        kSafeProvider.prefs.putDirect(KEY_VOICE, cleaned)
        _config.value = loadConfig()
    }
    override fun updatePersonalInstructions(prompt: String) {
        kSafeProvider.prefs.putDirect(KEY_PERSONAL_INSTRUCTIONS, prompt.trim())
        _config.value = loadConfig()
    }

    override fun setUsePreviousCallTranscripts(enabled: Boolean) {
        kSafeProvider.prefs.putDirect("vaani_call_transcript_context", enabled)
        _config.value = loadConfig()
    }
    override fun updateCallReferences(ids: Set<String>) {
        kSafeProvider.prefs.putDirect(KEY_CALL_REFERENCES, ids.sorted().joinToString(","))
        _config.value = loadConfig()
    }
    override fun updateSystemPrompt(prompt: String) {
        val cleaned = prompt.trim().ifEmpty { GeminiConfig.DEFAULT_SYSTEM_PROMPT }
        kSafeProvider.prefs.putDirect(KEY_PROMPT, cleaned)
        _config.value = loadConfig()
    }
    override fun setMonitorLocally(enabled: Boolean) {
        kSafeProvider.prefs.putDirect(KEY_MONITOR, enabled)
        _config.value = loadConfig()
    }
    override fun setAutoMuteMic(enabled: Boolean) {
        kSafeProvider.prefs.putDirect(KEY_AUTO_MUTE, enabled)
        _config.value = loadConfig()
    }
    override fun setLegacyMicrophoneMute(enabled: Boolean) {
        kSafeProvider.prefs.putDirect(KEY_LEGACY_MUTE, enabled)
        _config.value = loadConfig()
    }
    override fun setAutoAnswerEnabled(enabled: Boolean) {
        kSafeProvider.prefs.putDirect(KEY_AUTO_ANSWER, enabled)
        _config.value = loadConfig()
    }

    override fun updateAutoAnswerDelaySeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            GeminiConfig.MIN_AUTO_ANSWER_DELAY_SECONDS,
            GeminiConfig.MAX_AUTO_ANSWER_DELAY_SECONDS
        )
        kSafeProvider.prefs.putDirect(KEY_AUTO_ANSWER_DELAY, clamped)
        _config.value = loadConfig()
    }
    override fun updateAutoAnswerScope(scope: AutoAnswerScope) {
        kSafeProvider.prefs.putDirect(KEY_AUTO_ANSWER_SCOPE, scope.name)
        _config.value = loadConfig()
    }
    override fun setAutoRecordCalls(enabled: Boolean) {
        kSafeProvider.prefs.putDirect(KEY_AUTO_RECORD, enabled)
        _config.value = loadConfig()
    }
    override fun setRecordingDirUri(uri: String?) {
        kSafeProvider.prefs.putDirect(KEY_RECORDING_DIR, uri?.trim().orEmpty())
        _config.value = loadConfig()
    }
    private fun loadConfig(): GeminiConfig {
        val rawKey = readApiKey().orEmpty()
        val prefs = kSafeProvider.prefs
        val scopeName = prefs.getDirect(KEY_AUTO_ANSWER_SCOPE, AutoAnswerScope.ALL.name)
        val parsedScope = AutoAnswerScope.entries.firstOrNull { it.name == scopeName } ?: AutoAnswerScope.ALL
        val delaySec = prefs.getDirect(KEY_AUTO_ANSWER_DELAY, GeminiConfig.DEFAULT_AUTO_ANSWER_DELAY_SECONDS)
            .coerceIn(GeminiConfig.MIN_AUTO_ANSWER_DELAY_SECONDS, GeminiConfig.MAX_AUTO_ANSWER_DELAY_SECONDS)
        return GeminiConfig(
            apiKeyMasked = if (rawKey.isEmpty()) "" else "••••" + rawKey.takeLast(4).takeIf { rawKey.length > 4 }.orEmpty(),
            hasApiKey = rawKey.isNotEmpty(),
            modelId = prefs.getDirect(KEY_MODEL, GeminiConfig.DEFAULT_MODEL),
            thinkingLevel = prefs.getDirect(KEY_THINKING, GeminiConfig.DEFAULT_THINKING_LEVEL),
            voiceName = prefs.getDirect(KEY_VOICE, GeminiConfig.DEFAULT_VOICE),
            personalInstructions = prefs.getDirect(KEY_PERSONAL_INSTRUCTIONS, ""),
            systemPrompt = prefs.getDirect(KEY_PROMPT, GeminiConfig.DEFAULT_SYSTEM_PROMPT).let {
                if (it == GeminiConfig.LEGACY_SYSTEM_PROMPT) GeminiConfig.DEFAULT_SYSTEM_PROMPT else it
            },
            usePreviousCallTranscripts = prefs.getDirect("vaani_call_transcript_context", false),
            callReferenceIds = prefs.getDirect(KEY_CALL_REFERENCES, "").split(",").filter(String::isNotBlank).toSet(),
            monitorLocally = prefs.getDirect(KEY_MONITOR, false),
            autoMuteMic = prefs.getDirect(KEY_AUTO_MUTE, true),
            legacyMicrophoneMute = prefs.getDirect(KEY_LEGACY_MUTE, false),
            autoAnswerEnabled = prefs.getDirect(KEY_AUTO_ANSWER, false),
            autoAnswerDelaySeconds = delaySec,
            autoAnswerScope = parsedScope,
            autoRecordCalls = prefs.getDirect(KEY_AUTO_RECORD, false),
            recordingDirUri = prefs.getDirect(KEY_RECORDING_DIR, "").takeIf { it.isNotBlank() }
        )
    }
}
