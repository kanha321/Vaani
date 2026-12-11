package com.kanhaji.vaani.testutil

import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AudioRoute
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SimAccount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TestDispatchers(dispatcher: CoroutineDispatcher) : AppDispatchers {
    override val io: CoroutineDispatcher = dispatcher
    override val default: CoroutineDispatcher = dispatcher
    override val main: CoroutineDispatcher = dispatcher
}

class FakeContactsRepository(initial: List<Contact> = emptyList()) : ContactsRepository {
    private val _contacts = MutableStateFlow(initial)
    override val contacts: StateFlow<List<Contact>> = _contacts.asStateFlow()
    var refreshResult: DialerResult<Unit> = DialerResult.Success(Unit)

    fun setContacts(items: List<Contact>) {
        _contacts.value = items
    }

    override suspend fun refresh(): DialerResult<Unit> = refreshResult

    override fun lookupByNumber(number: String): Contact? =
        _contacts.value.firstOrNull { contact ->
            contact.phones.any { PhoneNumberUtils.numbersLikelyMatch(it.number, number) }
        }
}

class FakeCallLogRepository(initial: List<CallLogEntry> = emptyList()) : CallLogRepository {
    private val _calls = MutableStateFlow(initial)
    override val calls: StateFlow<List<CallLogEntry>> = _calls.asStateFlow()
    var refreshResult: DialerResult<Unit> = DialerResult.Success(Unit)
    val deletedRowIds = mutableListOf<List<Long>>()

    fun setCalls(items: List<CallLogEntry>) {
        _calls.value = items
    }

    override suspend fun refresh(): DialerResult<Unit> = refreshResult

    override suspend fun deleteEntries(rowIds: List<Long>): DialerResult<Unit> {
        deletedRowIds.add(rowIds)
        _calls.value = _calls.value.filterNot { entry -> entry.rowIds.any { it in rowIds } }
        return DialerResult.Success(Unit)
    }
}

class FakeCallController : CallController {
    private val _callState = MutableStateFlow<ActiveCallState?>(null)
    override val callState: StateFlow<ActiveCallState?> = _callState.asStateFlow()

    private val _availableSims = MutableStateFlow<List<SimAccount>>(emptyList())
    override val availableSims: StateFlow<List<SimAccount>> = _availableSims.asStateFlow()

    val placedCalls = mutableListOf<Pair<String, String?>>()
    val dtmfPlayed = mutableListOf<Char>()
    var answeredCount = 0
    var rejectedCount = 0
    var muteToggleCount = 0
    val setMutedCalls = mutableListOf<Boolean>()
    var holdToggleCount = 0
    var selectedRoute: AudioRoute? = null
    var selectedSimId: String? = null
    var placeCallResult: DialerResult<Unit> = DialerResult.Success(Unit)

    fun setActiveCall(state: ActiveCallState?) {
        _callState.value = state
    }

    fun setSims(sims: List<SimAccount>) {
        _availableSims.value = sims
    }

    override fun refreshSims() = Unit

    override fun placeCall(number: String, simId: String?): DialerResult<Unit> {
        placedCalls.add(number to simId)
        return placeCallResult
    }

    override fun answer() {
        answeredCount++
    }

    override fun rejectOrDisconnect() {
        rejectedCount++
    }

    override fun toggleMute() {
        muteToggleCount++
    }

    override fun setMuted(muted: Boolean) {
        setMutedCalls.add(muted)
        _callState.value = _callState.value?.copy(isMuted = muted)
    }

    override fun toggleHold() {
        holdToggleCount++
    }

    override fun setAudioRoute(route: AudioRoute) {
        selectedRoute = route
    }

    override fun playDtmf(digit: Char) {
        dtmfPlayed.add(digit)
    }

    override fun stopDtmf() = Unit

    override fun selectSimAccount(simId: String) {
        selectedSimId = simId
    }
}

class FakeDialerRoleChecker(
    var defaultDialer: Boolean = true,
    var contactsGranted: Boolean = true,
    var writeContactsGranted: Boolean = true,
    var callLogGranted: Boolean = true,
    var phoneGranted: Boolean = true,
    var smsGranted: Boolean = true
) : DialerRoleChecker {
    override fun isDefaultDialer(): Boolean = defaultDialer
    override fun hasContactsPermission(): Boolean = contactsGranted
    override fun hasWriteContactsPermission(): Boolean = writeContactsGranted
    override fun hasCallLogPermission(): Boolean = callLogGranted
    override fun hasPhonePermissions(): Boolean = phoneGranted
    override fun hasSmsPermissions(): Boolean = smsGranted
}
