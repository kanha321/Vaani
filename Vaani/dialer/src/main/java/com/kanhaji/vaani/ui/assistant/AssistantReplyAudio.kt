package com.kanhaji.vaani.ui.assistant

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class AssistantReplyAudio(
    private val state: MutableStateFlow<AssistantState>,
    private val stopListening: () -> Unit
) {
    var heardAudio = false
        private set
    var awaitingSpeech = false
        private set
    private var prompted = false

    fun receiving() {
        val listening = state.value.listening
        if (!state.value.waiting) state.update { it.copy(waiting = true) }
        if (listening) stopListening()
    }

    fun audio() { heardAudio = true }
    fun tool() { awaitingSpeech = true; heardAudio = false }

    fun needsPrompt(played: Boolean, caption: Boolean, authorized: Boolean): Boolean {
        if (authorized || prompted || (heardAudio && played)) return false
        if (!awaitingSpeech && !caption && !heardAudio) return false
        awaitingSpeech = true
        prompted = true
        heardAudio = false
        return true
    }

    fun reset() { heardAudio = false; awaitingSpeech = false; prompted = false }
}
