package com.kanhaji.vaani.ui.assistant

import com.kanhaji.vaani.domain.assistant.AssistantProposal
import com.kanhaji.vaani.domain.assistant.AssistantRecipient
import com.kanhaji.vaani.model.scheduling.ScheduledSim

internal enum class AssistantConnection { INACTIVE, CONNECTING, READY, NO_KEY, ERROR, IN_CALL }

internal data class AssistantLine(val fromAssistant: Boolean, val text: String)

internal data class AssistantState(
    val connection: AssistantConnection = AssistantConnection.INACTIVE,
    val waiting: Boolean = false,
    val speechEnded: Boolean = false,
    val microphoneReady: Boolean = false,
    val listening: Boolean = false,
    val voiceAvailable: Boolean = false,
    val lines: List<AssistantLine> = emptyList(),
    val partial: String = "",
    val notice: String? = null,
    val dialedNumber: String? = null,
    val quietReview: Boolean = false,
    val proposal: AssistantProposal? = null,
    val choices: List<AssistantRecipient> = emptyList(),
    val sims: List<ScheduledSim> = emptyList()
) {
    val canInput get() = connection == AssistantConnection.READY && !waiting && !listening

    val canSpeak get() = connection == AssistantConnection.READY && !waiting && !listening
    val readyForLiveVoice get() = canSpeak && voiceAvailable && notice == null

    fun append(line: AssistantLine) = copy(lines = (lines + line).takeLast(60))

    fun appendSpeech(chunk: String) = copy(partial = (partial + chunk).take(4000))

    fun finishTurn(): AssistantState =
        (if (partial.isBlank()) this else append(AssistantLine(true, partial.trim())))
            .copy(waiting = false, partial = "")
}
