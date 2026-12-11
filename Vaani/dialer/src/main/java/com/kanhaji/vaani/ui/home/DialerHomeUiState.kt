package com.kanhaji.vaani.ui.home

import com.kanhaji.vaani.model.ActiveCallState

data class DialerHomeUiState(
    val isDefaultDialer: Boolean = true,
    val hasContactsPermission: Boolean = true,
    val hasCallLogPermission: Boolean = true,
    val hasPhonePermissions: Boolean = true,
    val activeCall: ActiveCallState? = null,
    val autoAnswerMissingKey: Boolean = false,
    val isLoadingCallHistory: Boolean = true
) {
    val needsRuntimePermissions: Boolean
        get() = !hasContactsPermission ||
            !hasCallLogPermission ||
            !hasPhonePermissions
}
