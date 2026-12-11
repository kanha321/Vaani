package com.kanhaji.vaani.ui.assistant

import com.kanhaji.vaani.ai.assistant.AssistantSpeech
import com.kanhaji.vaani.ai.assistant.AssistantSpeechResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class AssistantVoiceInput(
    private val speech: AssistantSpeech,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<AssistantState>
) {
    private var listening: Job? = null

    fun listen(current: AssistantConversation, hints: List<String>) {
        if (!state.value.canSpeak || !speech.available()) return
        listening?.cancel()
        val revision = state.value.proposal?.id
        state.update { it.copy(listening = true, speechEnded = false, microphoneReady = false, notice = null) }
        listening = scope.launch {
            val recognitionHints = if (revision == null) hints else listOf("yes", "no", "cancel", "change") + hints.take(20)
            suspend fun recognize() = withTimeoutOrNull(30_000) {
                speech.listen(recognitionHints, {
                    state.update { it.copy(microphoneReady = true) }
                    current.deadline.microphoneReady(revision)
                }, { current.deadline.speechStarted(revision) }, {
                    state.update { it.copy(microphoneReady = false, speechEnded = true) }
                })
            }
            var result = recognize()
            if (revision != null && result == AssistantSpeechResult.TryAgain && current.isOpen &&
                state.value.proposal?.id == revision) {
                state.update { it.copy(microphoneReady = false, speechEnded = false) }
                current.deadline.microphoneReady(revision)
                result = recognize()
            }
            if (result !is AssistantSpeechResult.Heard) current.deadline.microphoneReady(revision)
            state.update { it.copy(listening = false, microphoneReady = false) }
            if (!current.isOpen || revision != state.value.proposal?.id) return@launch
            when (result) {
                is AssistantSpeechResult.Heard -> current.submit(result.text)
                is AssistantSpeechResult.LanguagePack -> notice(result.message)
                AssistantSpeechResult.Unavailable -> notice("On-device voice is unavailable. You can type instead.")
                else -> notice("No speech recognized. Try again or type.")
            }
        }.also { job ->
            job.invokeOnCompletion { current.deadline.microphoneReady(revision) }
        }
    }

    fun stop() {
        listening?.cancel()
        state.update { it.copy(listening = false, microphoneReady = false) }
    }

    private fun notice(text: String) = state.update { it.copy(notice = text) }
}
