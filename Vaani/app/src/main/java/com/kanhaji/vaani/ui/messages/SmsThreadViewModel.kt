package com.kanhaji.vaani.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.domain.SmsRepository
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.toUserMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class SmsThreadViewModel(
    private val smsRepository: SmsRepository,
    private val contactsRepository: ContactsRepository,
    private val callController: CallController,
    private val roleChecker: DialerRoleChecker
) : ViewModel() {

    private val addressFlow = MutableStateFlow("")
    private val fallbackNameFlow = MutableStateFlow<String?>(null)
    private val draftFlow = MutableStateFlow("")
    private val selectedSimIdFlow = MutableStateFlow<String?>(null)
    private val permissionsFlow = MutableStateFlow(roleChecker.hasSmsPermissions())
    private val errorFlow = MutableStateFlow<String?>(null)

    private val messagesFlow = addressFlow.flatMapLatest { address ->
        if (address.isBlank()) flowOf(emptyList()) else smsRepository.observeThread(address)
    }

    val uiState: StateFlow<SmsThreadUiState> = combine(
        combine(addressFlow, fallbackNameFlow, contactsRepository.contacts) { addr, name, _ ->
            val resolved = if (addr.isBlank()) name else contactsRepository.lookupByNumber(addr)?.displayName ?: name
            addr to resolved
        },
        messagesFlow,
        draftFlow,
        callController.availableSims,
        combine(selectedSimIdFlow, permissionsFlow, errorFlow) { sim, perm, err -> Triple(sim, perm, err) }
    ) { (addr, name), msgs, draft, sims, meta ->
        SmsThreadUiState(
            address = addr,
            displayName = name,
            messages = msgs,
            draftText = draft,
            availableSims = sims,
            selectedSimId = meta.first ?: sims.firstOrNull()?.id,
            hasSmsPermissions = meta.second,
            errorMessage = meta.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), SmsThreadUiState(hasSmsPermissions = roleChecker.hasSmsPermissions()))

    fun openThread(address: String, displayName: String?) {
        addressFlow.value = address
        fallbackNameFlow.value = displayName
        permissionsFlow.value = roleChecker.hasSmsPermissions()
        callController.refreshSims()
        viewModelScope.launch { smsRepository.refreshThread(address) }
    }

    fun refreshPermissions() {
        permissionsFlow.value = roleChecker.hasSmsPermissions()
        val addr = addressFlow.value
        if (addr.isNotBlank()) viewModelScope.launch { smsRepository.refreshThread(addr) }
    }

    fun updateDraft(text: String) { draftFlow.value = text }

    fun cycleSim() {
        val sims = callController.availableSims.value
        if (sims.size <= 1) return
        val currentIdx = sims.indexOfFirst { it.id == uiState.value.selectedSimId }.coerceAtLeast(0)
        selectedSimIdFlow.value = sims[(currentIdx + 1) % sims.size].id
    }

    fun sendMessage() {
        val state = uiState.value
        val body = state.draftText.trim()
        if (state.address.isBlank() || body.isEmpty()) return
        draftFlow.value = ""
        viewModelScope.launch {
            when (val res = smsRepository.sendSms(state.address, body, state.selectedSim?.subscriptionId)) {
                is DialerResult.Success -> errorFlow.value = null
                is DialerResult.Failure -> {
                    if (res.error == DialerError.MissingPermission) draftFlow.value = body
                    errorFlow.value = mapError(res.error)
                }
            }
        }
    }

    fun retryMessage(messageId: String) {
        viewModelScope.launch {
            val res = smsRepository.retryFailedSms(messageId)
            if (res is DialerResult.Failure) errorFlow.value = mapError(res.error)
        }
    }

    fun dismissFailed(messageId: String) {
        viewModelScope.launch { smsRepository.deleteFailedSms(messageId) }
    }

    fun dialContact() {
        val state = uiState.value
        if (state.address.isBlank()) return
        when (val res = callController.placeCall(state.address, state.selectedSimId)) {
            is DialerResult.Success -> errorFlow.value = null
            is DialerResult.Failure -> errorFlow.value = mapError(res.error)
        }
    }

    fun clearError() { errorFlow.value = null }

    private fun mapError(error: DialerError): String = when (error) {
        DialerError.MissingPermission -> "SMS permission required"
        else -> error.toUserMessage()
    }
}
