package com.kanhaji.vaani.ui.contacts.edit

import com.kanhaji.vaani.model.ContactDraft

data class ContactEditUiState(
    val isEditMode: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val hasWritePermission: Boolean = true,
    val showDeleteConfirm: Boolean = false,
    val draft: ContactDraft = ContactDraft(),
    val savedContactId: String? = null,
    val deleted: Boolean = false,
    val errorMessage: String? = null
)
