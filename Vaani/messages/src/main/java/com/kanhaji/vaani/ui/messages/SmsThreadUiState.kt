package com.kanhaji.vaani.ui.messages

import com.kanhaji.vaani.model.SimAccount
import com.kanhaji.vaani.model.SmsMessageItem

data class SmsThreadUiState(
    val address: String = "",
    val displayName: String? = null,
    val messages: List<SmsMessageItem> = emptyList(),
    val draftText: String = "",
    val availableSims: List<SimAccount> = emptyList(),
    val selectedSimId: String? = null,
    val hasSmsPermissions: Boolean = true,
    val errorMessage: String? = null,
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val isSending: Boolean = false
) {
    val selectedSim: SimAccount?
        get() = availableSims.firstOrNull { it.id == selectedSimId } ?: availableSims.firstOrNull()
}
