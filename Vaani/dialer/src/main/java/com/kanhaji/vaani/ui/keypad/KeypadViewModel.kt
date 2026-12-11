package com.kanhaji.vaani.ui.keypad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.domain.T9Matcher
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class KeypadViewModel(
    private val contactsRepository: ContactsRepository,
    private val callController: CallController
) : ViewModel() {

    private var lastRequestId: String? = null
    private val inputFlow = MutableStateFlow("")
    private val selectedSimIdFlow = MutableStateFlow<String?>(null)
    private val errorFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<KeypadUiState> = combine(
        inputFlow,
        contactsRepository.contacts,
        callController.availableSims,
        selectedSimIdFlow,
        errorFlow
    ) { input, contacts, sims, selectedSimId, error ->
        val validSimId = selectedSimId?.takeIf { id -> sims.any { it.id == id } }
            ?: sims.firstOrNull()?.id
        KeypadUiState(
            input = input,
            suggestions = T9Matcher.filterSuggestions(contacts, input),
            availableSims = sims,
            selectedSimId = validSimId,
            errorMessage = error
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), KeypadUiState())

    fun appendDigit(digit: String) {
        errorFlow.value = null
        val normalized = PhoneNumberUtils.normalizeDialInput(digit)
        if (normalized.isNotEmpty()) inputFlow.value += normalized
    }

    fun backspace() {
        errorFlow.value = null
        if (inputFlow.value.isNotEmpty()) {
            inputFlow.value = inputFlow.value.dropLast(1)
        }
    }

    fun clear() {
        errorFlow.value = null
        inputFlow.value = ""
    }

    fun setNumber(number: String) {
        errorFlow.value = null
        inputFlow.value = PhoneNumberUtils.normalizeDialInput(number)
    }

    fun selectSim(simId: String) {
        selectedSimIdFlow.value = simId
    }

    fun cycleSim() {
        val sims = callController.availableSims.value
        if (sims.size <= 1) return
        val currentIdx = sims.indexOfFirst { it.id == uiState.value.selectedSimId }
        val next = sims[(currentIdx + 1) % sims.size]
        selectedSimIdFlow.value = next.id
    }

    fun openRequest(requestId: String, number: String?) {
        if (lastRequestId == requestId) return
        lastRequestId = requestId
        setNumber(number.orEmpty())
    }

    fun placeCall(overrideNumber: String? = null) {
        val target = PhoneNumberUtils.normalizeDialInput(overrideNumber ?: inputFlow.value)
        if (target.isBlank()) {
            errorFlow.value = "Enter a phone number"
            return
        }
        val simId = if (callController.availableSims.value.size > 1) {
            uiState.value.selectedSimId
        } else {
            null
        }
        when (val result = callController.placeCall(target, simId)) {
            is DialerResult.Success -> errorFlow.value = null
            is DialerResult.Failure -> errorFlow.value = when (val err = result.error) {
                DialerError.EmptyNumber -> "Enter a phone number"
                DialerError.MissingPermission -> "Grant phone permission to place calls"
                DialerError.NotDefaultDialer -> "Set Vaani as default phone app"
                is DialerError.PlatformFailure -> err.reason
            }
        }
    }
}
