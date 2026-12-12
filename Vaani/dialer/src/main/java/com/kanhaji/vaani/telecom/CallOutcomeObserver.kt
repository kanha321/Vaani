package com.kanhaji.vaani.telecom

import android.telecom.Call
import com.kanhaji.vaani.data.CallObservation
import com.kanhaji.vaani.data.scheduling.ScheduleDatabase
import com.kanhaji.vaani.domain.CallLogRepository
import kotlinx.coroutines.*

internal class CallOutcomeObserver(private val db: ScheduleDatabase, private val repository: CallLogRepository) {
    private data class Seen(val fromStart: Boolean, var connected: Boolean)
    private val calls = mutableMapOf<Call, Seen>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun update(call: Call) {
        val state = InCallStateMapper.callStateOf(call)
        val seen = calls.getOrPut(call) { Seen(state in listOf(Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT), false) }
        if (state == Call.STATE_ACTIVE || state == Call.STATE_HOLDING || call.details.connectTimeMillis > 0) seen.connected = true
    }

    fun removed(call: Call) {
        update(call)
        val seen = calls.remove(call) ?: return
        val details = call.details
        val created = details.creationTimeMillis
        val account = details.accountHandle?.id.orEmpty()
        val number = details.handle?.schemeSpecificPart.orEmpty()
        val cause = details.disconnectCause
        val row = CallObservation("$created:$account:$number", created, number, account,
            details.callDirection == Call.Details.DIRECTION_OUTGOING, seen.fromStart, seen.connected,
            cause?.code ?: 0, cause?.description?.toString()?.take(160))
        scope.launch {
            runCatching { db.history().observeCall(row); repository.refresh() }
                .onFailure { android.util.Log.w("VaaniHistory", "Cannot persist call outcome", it) }
        }
    }
}
