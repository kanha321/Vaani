package com.kanhaji.vaani.ui.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.ai.assistant.AssistantLiveSession
import com.kanhaji.vaani.ai.assistant.AssistantSpeech
import com.kanhaji.vaani.ai.assistant.AssistantSpeechResult
import com.kanhaji.vaani.domain.*
import com.kanhaji.vaani.domain.assistant.AssistantCallGateway
import com.kanhaji.vaani.domain.assistant.submitConfirmedCall
import com.kanhaji.vaani.domain.assistant.AssistantProposal
import com.kanhaji.vaani.domain.assistant.AssistantRecipient
import java.time.Clock
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class AssistantViewModel(
    private val settings: GeminiSettingsRepository,
    private val contacts: ContactsRepository,
    private val calls: CallController,
    private val gateway: AssistantCallGateway,
    private val speech: AssistantSpeech,
    private val directory: com.kanhaji.vaani.data.assistant.AssistantContactDirectory,
    scheduler: com.kanhaji.vaani.domain.scheduling.CallScheduler,
    private val session: () -> AssistantLiveSession
) : ViewModel() {
    private val _state = MutableStateFlow(AssistantState())
    private val spoken = AssistantSpokenActions(scheduler, viewModelScope, _state)
    val state = _state.asStateFlow()
    private var conversation: AssistantConversation? = null
    private var sessionJob: Job? = null
    private val voice = AssistantVoiceInput(speech, viewModelScope, _state)
    private var activeReferences = com.kanhaji.vaani.domain.library.SessionReferences(emptyList())
    private var foreground = false
    private var closingForCall: Job? = null

    init {
        viewModelScope.launch {
            calls.callState.collect { call ->
                if (call != null && foreground) stop(AssistantConnection.IN_CALL)
            }
        }
    }

    private fun confirmed(proposal: AssistantProposal, sim: Int): String {
        val current = conversation ?: return "Session ended."
        if (!foreground || speech.locked() || _state.value.proposal != proposal) return "Unlock the phone and review again."
        if (!recipientAvailable(proposal)) return "The contact changed. Look it up again."
        when (proposal) {
            is AssistantProposal.Call -> confirmCall(proposal.id, sim)
            is AssistantProposal.Schedule -> spoken.save(current, proposal, proposal.draft.copy(subscriptionId = sim, overrideQuietHours = _state.value.quietReview))
        }
        return "Request submitted. Wait for the device result."
    }

    private fun recipientAvailable(proposal: AssistantProposal): Boolean {
        val recipient = proposal.recipient
        val key = recipient.contactId ?: return true
        return contacts.contacts.value.any { it.lookupKey == key && it.phones.any { phone -> phone.number == recipient.number } }
    }

    fun resume(references: com.kanhaji.vaani.domain.library.SessionReferences = activeReferences) {
        activeReferences = references
        foreground = true
        if (sessionJob?.isActive == true || closingForCall?.isActive == true) return
        if (calls.callState.value != null) {
            _state.value = AssistantState(connection = AssistantConnection.IN_CALL)
            return
        }
        if (settings.readApiKey().isNullOrBlank()) {
            _state.value = AssistantState(connection = AssistantConnection.NO_KEY)
            return
        }
        _state.value = AssistantState(
            connection = AssistantConnection.CONNECTING, voiceAvailable = speech.available(),
            sims = gateway.availableSims()
        )
        val current = AssistantConversation(session(), contacts, Clock.systemDefaultZone(), _state, directory.newSession(), voice::stop, references, ::confirmed)
        conversation = current
        sessionJob = viewModelScope.launch { current.run() }
    }

    fun pause() {
        foreground = false
        closingForCall?.cancel()
        stop(AssistantConnection.INACTIVE)
    }

    fun retry() {
        pause()
        resume()
    }

    fun send(text: String) {
        if (_state.value.canInput) conversation?.submit(text)
    }

    fun speak() { conversation?.let { voice.listen(it, directory.hints()) } }
    fun interacting() { conversation?.interacting() }

    fun stopListening() = voice.stop()

    fun select(choice: AssistantRecipient) {
        stopListening()
        if (_state.value.canInput) conversation?.select(choice)
    }

    fun useNumber(number: String): Boolean =
        _state.value.canInput && conversation?.useNumber(number) == true

    fun dismiss(id: String) {
        conversation?.proposals?.take(id)
        _state.update { if (it.proposal?.id == id) it.copy(proposal = null) else it }
    }

    fun confirmCall(id: String, sim: Int) {
        val pending = _state.value.proposal as? AssistantProposal.Call ?: return
        if (!foreground || speech.locked() || pending.id != id || !_state.value.sims.any { it.subscriptionId == sim }) return
        if (!recipientAvailable(pending)) { message("The contact changed. Look it up again."); return }
        conversation?.recordConfirmation(pending)
        if (conversation?.proposals?.take(id) != pending) return
        val closing = sessionJob
        stop(AssistantConnection.INACTIVE)
        closingForCall = viewModelScope.launch {
            closing?.join()
            if (!foreground || speech.locked()) return@launch
            val failure = gateway.submitConfirmedCall(pending, sim)
            message(failure ?: "Call request sent to Android.")
        }
    }

    fun saveEdited(id: String, draft: com.kanhaji.vaani.model.scheduling.ScheduleDraft) {
        val proposal = state.value.proposal as? AssistantProposal.Schedule ?: return
        if (!foreground || speech.locked() || proposal.id != id) return
        conversation?.let { spoken.save(it, proposal, draft) }
    }
    fun message(text: String) = _state.update { it.copy(notice = text) }
    private fun stop(status: AssistantConnection) {
        voice.stop()
        conversation?.deactivate()
        conversation = null
        sessionJob?.cancel()
        sessionJob = null
        _state.update { AssistantState(connection = status, notice = it.notice) }
    }
}
