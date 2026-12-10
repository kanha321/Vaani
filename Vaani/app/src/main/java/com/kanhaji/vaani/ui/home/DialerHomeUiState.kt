package com.kanhaji.vaani.ui.home

import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.DialerTab

data class DialerHomeUiState(
    val selectedTab: DialerTab = DialerTab.KEYPAD,
    val isDefaultDialer: Boolean = true,
    val hasContactsPermission: Boolean = true,
    val hasCallLogPermission: Boolean = true,
    val hasPhonePermissions: Boolean = true,
    val activeCall: ActiveCallState? = null
) {
    val needsRuntimePermissions: Boolean
        get() = !hasContactsPermission || !hasCallLogPermission || !hasPhonePermissions
}
