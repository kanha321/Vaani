package com.kanhaji.vaani.ui.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.ContactsFilter
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ContactsViewModel(
    private val contactsRepository: ContactsRepository,
    private val callController: CallController
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val pickerContactFlow = MutableStateFlow<Contact?>(null)
    private val errorFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ContactsUiState> = combine(
        contactsRepository.contacts,
        queryFlow,
        pickerContactFlow,
        errorFlow
    ) { contacts, query, pickerContact, error ->
        ContactsUiState(
            query = query,
            contacts = ContactsFilter.filterAndSort(contacts, query),
            pendingNumberPickerContact = pickerContact,
            errorMessage = error
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ContactsUiState())

    fun updateQuery(query: String) {
        queryFlow.value = query
    }

    fun refresh() {
        viewModelScope.launch {
            contactsRepository.refresh()
        }
    }

    fun onContactClicked(contact: Contact) {
        when (contact.phones.size) {
            0 -> Unit
            1 -> dialNumber(contact.phones.first().number)
            else -> pickerContactFlow.value = contact
        }
    }

    fun dismissNumberPicker() {
        pickerContactFlow.value = null
    }

    fun dialNumber(number: String) {
        pickerContactFlow.value = null
        when (val res = callController.placeCall(number)) {
            is DialerResult.Success -> errorFlow.value = null
            is DialerResult.Failure -> errorFlow.value = when (val err = res.error) {
                DialerError.MissingPermission -> "Grant phone permission to place calls"
                is DialerError.PlatformFailure -> err.reason
                else -> "Unable to place call"
            }
        }
    }
}
