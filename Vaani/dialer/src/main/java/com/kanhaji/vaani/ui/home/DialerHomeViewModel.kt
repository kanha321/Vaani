package com.kanhaji.vaani.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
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

    private var refreshJob: Job? = null
    private val permissionSnapshot = MutableStateFlow(readPermissions())

    val uiState: StateFlow<DialerHomeUiState> = combine(
        permissionSnapshot,
        callController.callState,
        geminiSettings.config
    ) { perms, activeCall, geminiCfg ->
        perms.copy(
            activeCall = activeCall,
            autoAnswerMissingKey = geminiCfg.autoAnswerEnabled && !geminiCfg.hasApiKey
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), readPermissions())

    init {
        refreshEnvironment()
    }

    fun refreshEnvironment() {
        permissionSnapshot.value = readPermissions()
        callController.refreshSims()
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            try {
                contactsRepository.refresh()
                callLogRepository.refresh()
            } finally {
                permissionSnapshot.update { it.copy(isLoadingCallHistory = false) }
            }
        }
    }

    private fun readPermissions(): DialerHomeUiState = DialerHomeUiState(
        isDefaultDialer = roleChecker.isDefaultDialer(),
        hasContactsPermission = roleChecker.hasContactsPermission(),
        hasCallLogPermission = roleChecker.hasCallLogPermission(),
        hasPhonePermissions = roleChecker.hasPhonePermissions(),
    )
}
