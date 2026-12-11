package com.kanhaji.vaani.ui.contacts.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.data.ContactExtrasReader
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.model.ContactExtraInfo
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ContactDetailViewModel(
    private val contacts: ContactsRepository,
    private val extras: ContactExtrasReader,
    private val writer: ContactWriteRepository
) : ViewModel() {
    private val contactId = MutableStateFlow<String?>(null)
    private val extra = MutableStateFlow(ContactExtraInfo())
    private val picker = MutableStateFlow<NumberPickerPurpose?>(null)
    private val loading = MutableStateFlow(true)
    private val error = MutableStateFlow<String?>(null)
    private var refreshJob: Job? = null

    val uiState = combine(contactId, contacts.contacts, extra, picker, combine(error, loading, ::Pair)) { id, all, info, purpose, (message, busy) ->
        ContactDetailUiState(all.firstOrNull { it.id == id }, info, purpose, message, isLoading = busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ContactDetailUiState())

    fun selectContact(id: String) {
        if (contactId.value == id && refreshJob?.isActive == true) return
        if (contactId.value != id) extra.value = ContactExtraInfo()
        contactId.value = id
        refreshJob?.cancel()
        loading.value = true
        refreshJob = viewModelScope.launch {
            try {
                val result = contacts.refresh()
                if (result is DialerResult.Failure) error.value = result.error.toUserMessage()
                extra.value = extras.load(id)
            } finally {
                if (contactId.value == id) loading.value = false
            }
        }
    }

    fun pickNumber(purpose: NumberPickerPurpose) { picker.value = purpose }
    fun dismissNumberPicker() { picker.value = null }
    fun clearError() { error.value = null }

    fun toggleStarred() {
        val contact = uiState.value.contact ?: return
        viewModelScope.launch {
            val result = writer.setStarred(contact.id, !contact.isStarred)
            if (result is DialerResult.Failure) error.value = result.error.toUserMessage()
        }
    }
}
