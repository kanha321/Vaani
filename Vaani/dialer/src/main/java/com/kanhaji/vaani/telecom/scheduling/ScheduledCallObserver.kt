package com.kanhaji.vaani.telecom.scheduling

import com.kanhaji.vaani.domain.CallActivation
import android.content.Context
import android.telecom.Call
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import com.kanhaji.vaani.domain.scheduling.CallScheduler
import com.kanhaji.vaani.domain.scheduling.ScheduledCallIdentity
import com.kanhaji.vaani.domain.scheduling.ScheduledCallOwnership
import com.kanhaji.vaani.domain.scheduling.ScheduledTelecom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import com.kanhaji.vaani.model.ActiveCallPhase

internal class ScheduledCallObserver(
    context: Context,
    private val telecom: ScheduledTelecom,
    private val ownership: ScheduledCallOwnership,
    private val controller: com.kanhaji.vaani.domain.CallController,
    private val ai: com.kanhaji.vaani.ai.AiCallSessionOrchestrator,
    private val scheduler: CallScheduler,
    private val parties: com.kanhaji.vaani.domain.CellularPartyDirectory,
    private val callbacks: CallbackCoordinator
) {
    private val telephony = context.getSystemService(TelephonyManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val resolver = TelecomPartyResolver(context)
    private val lifecycle = kotlinx.coroutines.channels.Channel<suspend () -> Unit>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    private val answered = mutableSetOf<String>()
    private val seenActive = mutableSetOf<String>()

    init {
        scope.launch {
            for (event in lifecycle) {
                try { event() } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    android.util.Log.w("ScheduledCall", "Could not update call lifecycle")
                }
            }
        }
    }

    fun onState(call: Call) {
        val id = callId(call)
        val details = call.details
        val state = com.kanhaji.vaani.telecom.InCallStateMapper.callStateOf(call)
        val party = resolver.resolve(call)
        if (state != Call.STATE_DISCONNECTED) parties.update(id, party)
        if (state == Call.STATE_RINGING && party?.incoming == true) lifecycle.trySend { callbacks.ringing(id) }
        if (state == Call.STATE_ACTIVE && seenActive.add(id) && party?.incoming == true && id !in answered) {
            lifecycle.trySend { callbacks.answeredByOwner(id) }
        }
        onDetails(details)
    }

    fun markVaaniAnswer(callId: String) { answered.add(callId) }

    fun onRemoved(call: Call) {
        val id = callId(call)
        val details = call.details
        val connected = seenActive.remove(id) || details.connectTimeMillis > 0
        val cause = details.disconnectCause?.code
        val outcome = when {
            connected -> com.kanhaji.vaani.domain.scheduling.ScheduledDisconnect.CONNECTED
            cause == android.telecom.DisconnectCause.BUSY -> com.kanhaji.vaani.domain.scheduling.ScheduledDisconnect.BUSY
            cause == android.telecom.DisconnectCause.ERROR -> com.kanhaji.vaani.domain.scheduling.ScheduledDisconnect.FAILED
            cause == android.telecom.DisconnectCause.REMOTE -> com.kanhaji.vaani.domain.scheduling.ScheduledDisconnect.UNANSWERED
            else -> com.kanhaji.vaani.domain.scheduling.ScheduledDisconnect.UNCERTAIN
        }
        answered.remove(id)
        parties.remove(id)
        lifecycle.trySend { scheduler.continuation.endOutgoing(id, outcome); callbacks.ended(id) }
    }

    private fun callId(call: Call) = "call_${call.details.creationTimeMillis}"

    private fun onDetails(details: Call.Details?) {
        if (details?.callDirection != Call.Details.DIRECTION_OUTGOING) return
        val token = runCatching {
            sequenceOf(details.intentExtras, details.extras).filterNotNull().firstNotNullOfOrNull {
                it.getBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS)?.getString(EXTRA_TOKEN)
                    ?: it.getString(EXTRA_TOKEN)
            }
        }.getOrNull() ?: return
        val handle = details.accountHandle ?: return
        val destination = details.handle?.takeIf { it.scheme == "tel" }?.schemeSpecificPart ?: return
        lifecycle.trySend event@{
            val subscription = runCatching { telephony?.getSubscriptionId(handle) }.getOrNull() ?: return@event
            val canonical = telecom.normalizeNumber(destination, subscription) ?: return@event
            val verified = ownership.match(ScheduledCallIdentity(token, canonical, subscription)) ?: return@event
            try {
                val callId = "call_${details.creationTimeMillis}"
                val task = scheduler.markTelecomVerified(verified.id, verified.revision, callId) ?: return@event
                scope.launch { withContext(Dispatchers.Main.immediate) {
                    val active = withTimeoutOrNull(180_000L) {
                        controller.callState.first {
                            it?.callId == callId && (it.phase == ActiveCallPhase.ACTIVE || it.phase == ActiveCallPhase.DISCONNECTED)
                        }
                    }
                    if (active?.callId == callId && active.phase == ActiveCallPhase.ACTIVE) {
                        val activation = when (task.origin) {
                            com.kanhaji.vaani.model.scheduling.CallTaskOrigin.IMMEDIATE -> CallActivation.Immediate(task.draft, task.id, task.revision)
                            com.kanhaji.vaani.model.scheduling.CallTaskOrigin.SCHEDULED -> CallActivation.Scheduled(task.draft, task.id, task.revision)
                        }
                        ai.startOnActiveCall(active, activation)
                    }
                } }
            } catch (_: android.database.sqlite.SQLiteException) {
                android.util.Log.w("ScheduledCall", "Could not record Telecom verification")
            }
        }
    }

    companion object {
        const val EXTRA_TOKEN = "com.kanhaji.vaani.dialer.SCHEDULE_ATTEMPT"
    }
}
