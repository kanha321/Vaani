package com.kanhaji.vaani.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.model.DialerTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DialerHomeViewModel(
    private val roleChecker: DialerRoleChecker,
    private val contactsRepository: ContactsRepository,
    private val callLogRepository: CallLogRepository,
    private val callController: CallController,
    private val geminiSettings: GeminiSettingsRepository
) : ViewModel() {

    private val selectedTab = MutableStateFlow(DialerTab.KEYPAD)
    private val permissionSnapshot = MutableStateFlow(readPermissions())

    val uiState: StateFlow<DialerHomeUiState> = combine(
        selectedTab,
        permissionSnapshot,
        callController.callState,
        geminiSettings.config
    ) { tab, perms, activeCall, geminiCfg ->
        perms.copy(
            selectedTab = tab,
            activeCall = activeCall,
            autoAnswerArmed = geminiCfg.autoAnswerEnabled && geminiCfg.hasApiKey,
            autoAnswerMissingKey = geminiCfg.autoAnswerEnabled && !geminiCfg.hasApiKey,
            autoAnswerDelaySeconds = geminiCfg.autoAnswerDelaySeconds,
            autoAnswerScopeLabel = geminiCfg.autoAnswerScope.label
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), readPermissions())

    init {
        refreshEnvironment()
    }

    fun selectTab(tab: DialerTab) {
        selectedTab.value = tab
    }

    fun refreshEnvironment() {
        permissionSnapshot.value = readPermissions()
        callController.refreshSims()
        viewModelScope.launch {
            contactsRepository.refresh()
            callLogRepository.refresh()
        }
    }

    private fun readPermissions(): DialerHomeUiState = DialerHomeUiState(
        isDefaultDialer = roleChecker.isDefaultDialer(),
        hasContactsPermission = roleChecker.hasContactsPermission(),
        hasWriteContactsPermission = roleChecker.hasWriteContactsPermission(),
        hasCallLogPermission = roleChecker.hasCallLogPermission(),
        hasPhonePermissions = roleChecker.hasPhonePermissions(),
        hasSmsPermissions = roleChecker.hasSmsPermissions()
    )
}
