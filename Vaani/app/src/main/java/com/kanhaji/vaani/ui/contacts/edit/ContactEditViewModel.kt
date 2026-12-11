package com.kanhaji.vaani.ui.contacts.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.model.ContactDraft
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.EditableEmailField
import com.kanhaji.vaani.model.EditablePhoneField
import com.kanhaji.vaani.model.toUserMessage
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ContactEditViewModel(
    private val contactWriteRepository: ContactWriteRepository,
    private val roleChecker: DialerRoleChecker
) : ViewModel() {

    private val _uiState = MutableStateFlow(ContactEditUiState())
    val uiState: StateFlow<ContactEditUiState> = _uiState.asStateFlow()
    private val fieldSeq = AtomicInteger(1)
    private var loadedKey: String? = null

    fun initialize(contactId: String?, initialPhone: String?) {
        val key = "${contactId.orEmpty()}|${initialPhone.orEmpty()}"
        if (loadedKey == key) return
        loadedKey = key
        val canWrite = roleChecker.hasWriteContactsPermission()
        if (contactId == null) {
            _uiState.value = ContactEditUiState(
                isEditMode = false,
                hasWritePermission = canWrite,
                draft = ContactDraft(phones = listOf(EditablePhoneField("p0", initialPhone.orEmpty())))
            )
            return
        }
        _uiState.value = ContactEditUiState(isEditMode = true, isLoading = true, hasWritePermission = canWrite)
        viewModelScope.launch {
            when (val res = contactWriteRepository.loadDraft(contactId)) {
                is DialerResult.Success -> _uiState.update { it.copy(isLoading = false, draft = res.value) }
                is DialerResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = mapError(res.error)) }
            }
        }
    }

    fun refreshPermission() { _uiState.update { it.copy(hasWritePermission = roleChecker.hasWriteContactsPermission()) } }
    fun clearError() { _uiState.update { it.copy(errorMessage = null) } }
    fun requestDelete() { _uiState.update { it.copy(showDeleteConfirm = true) } }
    fun dismissDelete() { _uiState.update { it.copy(showDeleteConfirm = false) } }

    fun updateDraft(transform: (ContactDraft) -> ContactDraft) {
        _uiState.update { it.copy(draft = transform(it.draft)) }
    }

    fun addPhone() = updateDraft { d -> d.copy(phones = d.phones + EditablePhoneField("p_${fieldSeq.incrementAndGet()}")) }
    fun updatePhone(localId: String, num: String) = updateDraft { d ->
        d.copy(phones = d.phones.map { if (it.localId == localId) it.copy(number = num) else it })
    }
    fun cyclePhoneType(localId: String) = updateDraft { d ->
        d.copy(phones = d.phones.map { if (it.localId == localId) it.copy(type = it.type.next()) else it })
    }
    fun removePhone(localId: String) = updateDraft { d ->
        val next = d.phones.filterNot { it.localId == localId }
        d.copy(phones = next.ifEmpty { listOf(EditablePhoneField("p_${fieldSeq.incrementAndGet()}")) })
    }

    fun addEmail() = updateDraft { d -> d.copy(emails = d.emails + EditableEmailField("e_${fieldSeq.incrementAndGet()}")) }
    fun updateEmail(localId: String, addr: String) = updateDraft { d ->
        d.copy(emails = d.emails.map { if (it.localId == localId) it.copy(address = addr) else it })
    }
    fun cycleEmailType(localId: String) = updateDraft { d ->
        d.copy(emails = d.emails.map { if (it.localId == localId) it.copy(type = it.type.next()) else it })
    }
    fun removeEmail(localId: String) = updateDraft { d -> d.copy(emails = d.emails.filterNot { it.localId == localId }) }

    fun save() {
        val current = _uiState.value
        if (current.isSaving || current.isLoading) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            when (val res = contactWriteRepository.saveDraft(current.draft)) {
                is DialerResult.Success -> _uiState.update { it.copy(isSaving = false, savedContactId = res.value.ifEmpty { "saved" }) }
                is DialerResult.Failure -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        hasWritePermission = roleChecker.hasWriteContactsPermission(),
                        errorMessage = mapError(res.error)
                    )
                }
            }
        }
    }

    fun confirmDelete() {
        val id = _uiState.value.draft.contactId ?: return
        _uiState.update { it.copy(showDeleteConfirm = false, isSaving = true) }
        viewModelScope.launch {
            when (val res = contactWriteRepository.deleteContact(id)) {
                is DialerResult.Success -> _uiState.update { it.copy(isSaving = false, deleted = true) }
                is DialerResult.Failure -> _uiState.update { it.copy(isSaving = false, errorMessage = mapError(res.error)) }
            }
        }
    }

    private fun mapError(error: DialerError): String = when (error) {
        DialerError.MissingPermission -> "Contacts permission is required"
        else -> error.toUserMessage()
    }
}
