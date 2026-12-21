package com.kanhaji.vaani.ui.scheduling

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.ai.scheduling.ScheduledCallDryRun
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.scheduling.CallScheduler
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ScheduledCallsViewModel(
    private val scheduler: CallScheduler,
    private val rehearsal: ScheduledCallDryRun,
    private val contacts: ContactsRepository
) : ViewModel() {
    private var dryRunJob: Job? = null
    private val _dryRun = MutableStateFlow<String?>(null)
    val dryRun = _dryRun.asStateFlow()
    private val _rehearsing = MutableStateFlow(false)
    val rehearsing = _rehearsing.asStateFlow()
    val practiceContacts = contacts.contacts
    fun refreshPracticeContacts() = viewModelScope.launch { contacts.refresh() }
    val schedules = scheduler.schedules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val contactNames = combine(scheduler.schedules, contacts.contacts) { calls, _ ->
        calls.mapNotNull { call ->
            contacts.lookupByNumber(call.draft.number)?.displayName
                ?.takeIf(String::isNotBlank)
                ?.let { call.id to it }
        }.toMap()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    fun events(id: Long) = scheduler.events(id)
    private val _availability = MutableStateFlow(ScheduleAvailability())
    val availability = _availability.asStateFlow()
    private val _feedback = MutableStateFlow<String?>(null)
    val feedback = _feedback.asStateFlow()
    private val _working = MutableStateFlow(false)
    val working = _working.asStateFlow()

    fun refresh() = viewModelScope.launch {
        try {
            _availability.value = withContext(Dispatchers.IO) {
                scheduler.reconcile()
                ScheduleAvailability(scheduler.availableSims(), scheduler.hasAlarmAccess())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _feedback.value = "Could not refresh tasks."
        }
    }

    fun save(id: Long?, revision: Long?, draft: ScheduleDraft, onSaved: () -> Unit) = runAction {
        val problem = scheduler.save(id, revision, draft)
        if (problem == null) withContext(Dispatchers.Main) { onSaved() }
        problem
    }

    fun cancel(call: ScheduledCall) = runAction {
        scheduler.cancel(call.id, call.revision)
        null
    }

    suspend fun refreshImmediateTasks() {
        try {
            withContext(Dispatchers.IO) { scheduler.refreshImmediateTasks() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _feedback.value = "Could not refresh immediate tasks."
        }
    }

    fun markHandled(call: ScheduledCall) = runAction {
        scheduler.continuation.closeByUser(call.id, call.revision)
        null
    }

    fun dial(call: ScheduledCall) = runAction { scheduler.dialManually(call.id, call.revision) }
    fun clearFeedback() { _feedback.value = null }

    fun startDryRun(activation: com.kanhaji.vaani.domain.CallActivation, contactKey: String? = null) {
        if (_rehearsing.value) return
        if (activation is com.kanhaji.vaani.domain.CallActivation.Outbound && activation.task.goal.isBlank()) {
            _dryRun.value = "Enter a task for the practice call."
            return
        }
        _rehearsing.value = true
        _dryRun.value = "Connecting to Vaani Live…"
        dryRunJob = viewModelScope.launch {
            try {
                _dryRun.value = withContext(Dispatchers.IO) {
                    rehearsal.run(activation, contactKey) { _dryRun.value = "Practice call connected." }
                }
            } catch (cancelled: CancellationException) {
                _dryRun.value = null
                throw cancelled
            } catch (_: Exception) {
                _dryRun.value = "Could not run the microphone rehearsal."
            } finally {
                _rehearsing.value = false
            }
        }
    }

    fun stopDryRun() {
        dryRunJob?.cancel()
        _dryRun.value = null
    }

    private fun runAction(action: suspend () -> String?) {
        if (!_working.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                _feedback.value = withContext(Dispatchers.IO) { action() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _feedback.value = "Could not update this schedule."
            } finally {
                _working.value = false
            }
        }
    }
}

internal data class ScheduleAvailability(
    val sims: List<com.kanhaji.vaani.model.scheduling.ScheduledSim> = emptyList(),
    val exactAlarms: Boolean? = null
)
