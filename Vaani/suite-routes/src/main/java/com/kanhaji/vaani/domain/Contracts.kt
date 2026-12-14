package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AudioRoute
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SimAccount
import kotlinx.coroutines.flow.StateFlow

interface ContactsRepository {
    val contacts: StateFlow<List<Contact>>
    suspend fun refresh(): DialerResult<Unit>
    fun lookupByNumber(number: String): Contact?
}

interface CallLogRepository {
    val calls: StateFlow<List<CallLogEntry>>
    suspend fun refresh(): DialerResult<Unit>
    suspend fun deleteEntries(rowIds: List<Long>): DialerResult<Unit>
}

interface CallController {
    val callState: StateFlow<ActiveCallState?>
    val availableSims: StateFlow<List<SimAccount>>
    fun refreshSims()
    fun placeCall(number: String, simId: String? = null): DialerResult<Unit>
    suspend fun answerForVaani(callId: String): Boolean {
        if (callState.value?.callId != callId) return false
        answer()
        return true
    }
    fun answer()
    fun rejectOrDisconnect()
    fun toggleMute()
    fun setMuted(muted: Boolean)
    fun toggleHold()
    fun setAudioRoute(route: AudioRoute)
    fun playDtmf(digit: Char)
    fun stopDtmf()
    fun selectSimAccount(simId: String)
}

interface DialerRoleChecker {
    fun isDefaultDialer(): Boolean
    fun hasContactsPermission(): Boolean
    fun hasWriteContactsPermission(): Boolean = hasContactsPermission()
    fun hasCallLogPermission(): Boolean
    fun hasPhonePermissions(): Boolean
    fun hasSmsPermissions(): Boolean = true
}
