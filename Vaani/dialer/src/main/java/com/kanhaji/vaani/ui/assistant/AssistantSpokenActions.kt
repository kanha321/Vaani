package com.kanhaji.vaani.ui.assistant

import com.kanhaji.vaani.domain.assistant.AssistantProposal
import com.kanhaji.vaani.domain.scheduling.CallScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AssistantSpokenActions(
    private val scheduler: CallScheduler,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<AssistantState>
) {
    fun save(session: AssistantConversation, proposal: AssistantProposal.Schedule, draft: com.kanhaji.vaani.model.scheduling.ScheduleDraft) {
        if (session.proposals.pending != proposal) return
        if (draft.number == proposal.recipient.number) session.recordConfirmation(proposal)
        if (session.proposals.take(proposal.id) == null) return
        state.update { it.copy(proposal = null, quietReview = false, waiting = true) }
        scope.launch {
            val error = try {
                withContext(Dispatchers.IO) {
                    scheduler.save(null, null, draft)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "Could not save the scheduled call."
            }
            if (session.isOpen) session.announce(error ?: "The device saved the automatic call. Confirm this to the user.")
        }
    }
}
