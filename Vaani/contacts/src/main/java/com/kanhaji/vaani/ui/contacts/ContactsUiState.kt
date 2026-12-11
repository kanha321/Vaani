package com.kanhaji.vaani.ui.contacts

import com.kanhaji.vaani.model.Contact

data class ContactsUiState(
    val query: String = "",
    val contacts: List<Contact> = emptyList(),
    val pendingNumberPickerContact: Contact? = null,
    val errorMessage: String? = null,
    val isLoading: Boolean = true
)
