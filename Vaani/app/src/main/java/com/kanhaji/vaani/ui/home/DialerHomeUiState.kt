package com.kanhaji.vaani.ui.home

import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.DialerTab

data class DialerHomeUiState(
    val selectedTab: DialerTab = DialerTab.KEYPAD,
    val isDefaultDialer: Boolean = true,
    val hasContactsPermission: Boolean = true,
    val hasWriteContactsPermission: Boolean = true,
    val hasCallLogPermission: Boolean = true,
    val hasPhonePermissions: Boolean = true,
    val hasSmsPermissions: Boolean = true,
    val activeCall: ActiveCallState? = null,
    val autoAnswerArmed: Boolean = false,
    val autoAnswerMissingKey: Boolean = false,
    val autoAnswerDelaySeconds: Int = 15,
    val autoAnswerScopeLabel: String = ""
) {
    val needsRuntimePermissions: Boolean
        get() = !hasContactsPermission ||
            !hasWriteContactsPermission ||
            !hasCallLogPermission ||
            !hasPhonePermissions ||
            !hasSmsPermissions
}
