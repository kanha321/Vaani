package com.kanhaji.vaani.ui.contacts.detail

import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactExtraInfo

enum class NumberPickerPurpose { CALL, MESSAGE }

data class ContactDetailUiState(
    val contact: Contact? = null,
    val extraInfo: ContactExtraInfo = ContactExtraInfo(),
    val numberPickerPurpose: NumberPickerPurpose? = null,
    val errorMessage: String? = null,
    val isLoading: Boolean = true
)
