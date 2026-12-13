package com.kanhaji.vaani.ui.assistant

import com.kanhaji.vaani.ai.assistant.runSession
import com.kanhaji.vaani.ai.assistant.AssistantLiveSession
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.assistant.AssistantPrivacy
import com.kanhaji.vaani.domain.assistant.AssistantProposals
import com.kanhaji.vaani.domain.assistant.AssistantRecipient
import java.time.Clock
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class AssistantConversation(
    private val live: AssistantLiveSession,
    private val contacts: ContactsRepository,
    private val clock: Clock,
    private val state: MutableStateFlow<AssistantState>,
    directory: com.kanhaji.vaani.domain.assistant.ContactCandidates,
    stopListening: () -> Unit,
    private val references: com.kanhaji.vaani.domain.library.SessionReferences,
    confirm: (com.kanhaji.vaani.domain.assistant.AssistantProposal, Int) -> String
) {
    var isOpen = true
        private set
    fun deactivate() { interacting(); isOpen = false; live.silence() }
    val deadline = AssistantReviewDeadline()
    fun interacting() { deadline.cancel() }
    private var playbackEnd: kotlinx.coroutines.Job? = null
    private val output = AssistantReplyAudio(state, stopListening)
    val proposals = AssistantProposals(clock, directory)
    private val turns = AssistantTurnHandler(proposals, state, confirm)

    suspend fun run() = live.runSession(clock, references, { contacts.refresh() }, {
        state.update { it.copy(connection = AssistantConnection.READY) }
    }, ::disconnected, ::handle)

    fun submit(text: String) {
        interacting()
        val input = text.take(2000)
        val preview = AssistantPrivacy.maskPhoneNumbersForDisplay(input).trim()
        if (preview.isBlank()) return
        live.silence()
        live.enablePlayback()
        output.reset()
        if (live.sendPrivateTurn(turns.input(input))) {
            state.update { it.append(AssistantLine(false, preview)).copy(waiting = true, notice = null) }
        } else disconnected()
    }

    fun select(choice: AssistantRecipient) = proposals.select(choice)?.let(::sendSelection)
    fun useNumber(number: String): Boolean {
        val recipient = proposals.localNumber(number) ?: return false
        sendSelection(recipient)
        return true
    }

    private fun sendSelection(recipient: AssistantRecipient) {
        live.enablePlayback()
        output.reset()
        val payload = turns.input("Use this device-selected recipient and continue my request.")
        if (live.sendPrivateTurn(payload + "\nDevice selection: " + recipient.toRemoteReference())) {
            state.update { it.copy(choices = emptyList(), waiting = true, notice = null) }
        } else disconnected()
    }
    fun announce(instruction: String) {
        live.enablePlayback()
        if (live.send(instruction)) state.update { it.copy(waiting = true, notice = null) } else disconnected()
    }
    fun recordConfirmation(proposal: com.kanhaji.vaani.domain.assistant.AssistantProposal) = proposals.directory.confirmed(proposal.recipient)

    private fun receiving() {
        playbackEnd?.cancel()
        interacting()
        output.receiving()
        live.enablePlayback()
    }

    private suspend fun handle(event: GeminiServerEvent, scope: kotlinx.coroutines.CoroutineScope) {
        when (event) {
            is GeminiServerEvent.AudioChunk24k -> { receiving(); output.audio(); live.play(event) }
            is GeminiServerEvent.ModelTranscript -> { receiving(); state.update { it.appendSpeech(event.text) } }
            is GeminiServerEvent.ToolCall -> event.calls.forEach { call ->
                receiving()
                output.tool()
                val result = if (call.name == com.kanhaji.vaani.domain.library.ReferenceLibrary.READ) references.read(call)
                    else turns.handle(call, contacts.contacts.value, event.calls.size == 1)
                if (isOpen) live.reply(call.id, call.name, result)
            }
            is GeminiServerEvent.ToolCallCancellation -> {
                turns.interrupted()
                playbackEnd?.cancel()
                interacting()
                proposals.cancel(event.ids)
                state.update { it.copy(proposal = proposals.pending) }
            }
            GeminiServerEvent.Interrupted -> {
                interacting()
                turns.interrupted()
                playbackEnd?.cancel()
                output.reset()
                live.silence()
                live.enablePlayback()
                state.update { it.finishTurn() }
            }
            GeminiServerEvent.TurnComplete -> {
                playbackEnd?.cancel()
                playbackEnd = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    val played = live.drain()
                    val spoken = output.heardAudio && played
                    if (output.needsPrompt(played, state.value.partial.isNotBlank(), turns.hasAuthorization)) {
                        announce("Say the reply aloud using the latest result. Include any options and question. Do not repeat tools or perform an action.")
                        return@launch
                    }
                    if (!spoken && output.awaitingSpeech && !turns.hasAuthorization) {
                        state.update { it.copy(notice = "The spoken reply was unavailable. You can retry or use the keyboard.") }
                    }
                    output.reset()
                    val result = turns.delivered(spoken)
                    if (!isOpen) return@launch
                    if (result != null && !result.startsWith("Request submitted")) {
                        state.update { it.copy(notice = result) }
                    }
                    deadline.start(scope, state.value.proposal?.id.takeIf { spoken }) { id ->
                        if (isOpen && proposals.take(id) != null) {
                            turns.interrupted()
                            state.update { it.copy(proposal = null, dialedNumber = null) }
                            announce("The confirmation timed out. Tell the user the request was cancelled.")
                        }
                    }
                    state.update { it.finishTurn() }
                }
            }
            is GeminiServerEvent.GoAway, is GeminiServerEvent.Disconnected, is GeminiServerEvent.ServerError -> {
                disconnected()
                live.close()
            }
            else -> Unit
        }
    }

    private fun disconnected() {
        isOpen = false
        playbackEnd?.cancel()
        live.silence()
        proposals.pending?.let { proposals.take(it.id) }
        state.update {
            it.finishTurn().copy(connection = AssistantConnection.ERROR, dialedNumber = null, proposal = null, choices = emptyList())
        }
    }
}
