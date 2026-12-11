package com.kanhaji.vaani.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.messages.MessagingEnvironment
import com.kanhaji.vaani.domain.ContactsRepository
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class SmsThreadViewModel(
    private val smsRepository: SmsRepository,
    private val contactsRepository: ContactsRepository,
    private val access: MessagingEnvironment
) : ViewModel() {
    val downloadingMms = smsRepository.downloadingMms
    private val addressFlow = MutableStateFlow("")
    private val fallbackNameFlow = MutableStateFlow<String?>(null)
    private val draftFlow = MutableStateFlow("")
    private val selectedSimIdFlow = MutableStateFlow<String?>(null)
    private val permissionsFlow = MutableStateFlow(access.canRead())
    private val sending = MutableStateFlow(false)
    private val errorFlow = MutableStateFlow<String?>(null)
    private val messagesFlow = combine(addressFlow, permissionsFlow) { address, allowed -> address to allowed }.flatMapLatest { (address, allowed) ->
        when {
            !allowed -> flowOf(DialerResult.Success(emptyList()))
            address.isBlank() -> flowOf(null)
            else -> smsRepository.observeThread(address).trackMessageLoading()
        }.map { address to it }
    }

    val uiState: StateFlow<SmsThreadUiState> = combine(
        combine(addressFlow, fallbackNameFlow, contactsRepository.contacts) { addr, name, _ ->
            addr to name
        },
        messagesFlow,
        draftFlow,
        access.availableSims,
        combine(selectedSimIdFlow, permissionsFlow, errorFlow) { sim, perm, err -> Triple(sim, perm, err) }
    ) { (addr, name), (loadedAddress, result), draft, sims, meta ->
        val load = result.takeIf { addr == loadedAddress }
        val msgs = (load as? DialerResult.Success)?.value.orEmpty()
        val recipient = if (addr.startsWith("thread:")) msgs.lastOrNull()?.recipients.orEmpty() else addr
        SmsThreadUiState(
            address = recipient,
            displayName = contactsRepository.lookupByNumber(recipient)?.displayName ?: name,
            messages = msgs,
            draftText = draft,
            availableSims = sims,
            selectedSimId = meta.first ?: sims.firstOrNull()?.id,
            hasSmsPermissions = meta.second,
            errorMessage = meta.third,
            isLoading = load == null,
            loadError = (load as? DialerResult.Failure)?.error?.toUserMessage()
        )
    }.combine(sending) { state, busy -> state.copy(isSending = busy) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), SmsThreadUiState(hasSmsPermissions = access.canRead()))

    fun openThread(address: String, displayName: String?, draft: String?) {
        addressFlow.value = address
        fallbackNameFlow.value = displayName
        draftFlow.value = draft.orEmpty()
        permissionsFlow.value = access.canRead()
        access.refreshSims()
        viewModelScope.launch { contactsRepository.refresh(); smsRepository.refreshThread(address) }
    }

    fun refreshPermissions() {
        permissionsFlow.value = access.canRead()
        val addr = addressFlow.value
        if (addr.isNotBlank()) viewModelScope.launch { smsRepository.refreshThread(addr) }
    }

    fun markRead() {
        val address = addressFlow.value.takeIf(String::isNotBlank) ?: return
        viewModelScope.launch { smsRepository.refreshThread(address) }
    }

    fun updateDraft(text: String) { draftFlow.value = text }

    fun cycleSim() {
        val sims = access.availableSims.value
        if (sims.size <= 1) return
        val currentIdx = sims.indexOfFirst { it.id == uiState.value.selectedSimId }.coerceAtLeast(0)
        selectedSimIdFlow.value = sims[(currentIdx + 1) % sims.size].id
    }

    fun sendMessage(attachment: String? = null) {
        val state = uiState.value
        val body = state.draftText.trim()
        if (sending.value || state.address.isBlank() || (body.isEmpty() && attachment == null)) return
        sending.value = true
        draftFlow.value = ""
        viewModelScope.launch {
            try {
                val subscription = state.selectedSim?.subscriptionId
                val recipients = state.address.replace(';', ',')
                val result = if (attachment != null || ',' in recipients || '@' in recipients) {
                    smsRepository.sendMms(recipients, body, attachment, subscription)
                } else smsRepository.sendSms(recipients, body, subscription)
                when (val res = result) {
                    is DialerResult.Success -> errorFlow.value = null
                    is DialerResult.Failure -> {
                        if (draftFlow.value.isEmpty()) draftFlow.value = body
                        errorFlow.value = mapError(res.error)
                    }
                }
            } finally {
                sending.value = false
            }
        }
    }

    fun retryMessage(messageId: String) {
        viewModelScope.launch {
            val res = smsRepository.retryFailedSms(messageId)
            if (res is DialerResult.Failure) errorFlow.value = mapError(res.error)
        }
    }

    fun downloadMessage(messageId: String) {
        viewModelScope.launch {
            val result = smsRepository.downloadMms(messageId)
            if (result is DialerResult.Failure) errorFlow.value = mapError(result.error)
        }
    }

    fun dismissFailed(messageId: String) {
        viewModelScope.launch { smsRepository.deleteFailedSms(messageId) }
    }

    fun clearError() { errorFlow.value = null }

    private fun mapError(error: DialerError): String = when (error) {
        DialerError.MissingPermission -> "SMS permission required"
        else -> error.toUserMessage()
    }
}
