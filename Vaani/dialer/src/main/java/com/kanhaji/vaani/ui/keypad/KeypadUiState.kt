package com.kanhaji.vaani.ui.keypad

import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.SimAccount

data class KeypadUiState(
    val input: String = "",
    val suggestions: List<Contact> = emptyList(),
    val availableSims: List<SimAccount> = emptyList(),
    val selectedSimId: String? = null,
    val errorMessage: String? = null
)
