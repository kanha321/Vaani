package com.kanhaji.vaani.telecom.scheduling

import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.CellularPartyDirectory
import com.kanhaji.vaani.domain.scheduling.CallScheduler
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class CallbackChoices(val callId: String, val tasks: List<ScheduledCall>, val ended: Boolean = false)

internal class CallbackCoordinator(
    private val scheduler: CallScheduler,
    private val parties: CellularPartyDirectory
) {
    private val _choices = MutableStateFlow<CallbackChoices?>(null)
    val choices = _choices.asStateFlow()

    suspend fun ringing(callId: String) {
        val number = parties.get(callId)?.takeIf { it.incoming }?.number ?: return
        scheduler.claimCallback(number, callId)
    }

    suspend fun activation(callId: String, fallback: CallActivation): CallActivation {
        if (!parties.get(callId).let { it != null && it.incoming }) return fallback
        ringing(callId)
        return preparedActivation(callId, fallback)
    }

    suspend fun preparedActivation(callId: String, fallback: CallActivation): CallActivation {
        if (parties.get(callId)?.incoming != true) return fallback
        val tasks = scheduler.continuation.candidates(callId)
        return if (tasks.isEmpty()) fallback else CallActivation.Callback(tasks)
    }

    suspend fun answeredByOwner(callId: String) {
        ringing(callId)
        val tasks = scheduler.continuation.candidates(callId)
        when (tasks.size) {
            0 -> Unit
            1 -> scheduler.continuation.closeByUser(tasks[0].id, tasks[0].revision, callId)
            else -> _choices.value = CallbackChoices(callId, tasks)
        }
    }

    suspend fun chooseHandled(callId: String, task: ScheduledCall) {
        val pending = _choices.value?.takeIf { it.callId == callId && task in it.tasks } ?: return
        scheduler.continuation.closeByUser(task.id, task.revision, callId.takeUnless { pending.ended })
        dismiss(callId)
    }

    suspend fun ended(callId: String) {
        scheduler.continuation.release(callId)
        val pending = _choices.value
        if (pending?.callId == callId) _choices.compareAndSet(pending, pending.copy(ended = true))
    }

    fun dismiss(callId: String) {
        val pending = _choices.value
        if (pending?.callId == callId) _choices.compareAndSet(pending, null)
    }
}
