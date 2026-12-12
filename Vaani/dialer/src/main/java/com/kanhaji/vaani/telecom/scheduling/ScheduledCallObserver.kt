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
    private val scheduler: CallScheduler
) {
    private val telephony = context.getSystemService(TelephonyManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun onDetails(details: Call.Details?) {
        if (details?.callDirection != Call.Details.DIRECTION_OUTGOING) return
        val token = runCatching {
            sequenceOf(details.intentExtras, details.extras).filterNotNull().firstNotNullOfOrNull {
                it.getBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS)?.getString(EXTRA_TOKEN)
                    ?: it.getString(EXTRA_TOKEN)
            }
        }.getOrNull() ?: return
        val handle = details.accountHandle ?: return
        val destination = details.handle?.takeIf { it.scheme == "tel" }?.schemeSpecificPart ?: return
        scope.launch {
            val subscription = runCatching { telephony?.getSubscriptionId(handle) }.getOrNull() ?: return@launch
            val canonical = telecom.normalizeNumber(destination, subscription) ?: return@launch
            val verified = ownership.match(ScheduledCallIdentity(token, canonical, subscription)) ?: return@launch
            try {
                val draft = verified.immediateDraft ?: scheduler.markTelecomVerified(verified.id, verified.revision) ?: return@launch
                val callId = "call_${details.creationTimeMillis}"
                withContext(Dispatchers.Main.immediate) {
                    val active = withTimeoutOrNull(180_000L) {
                        controller.callState.first {
                            it?.callId != callId || it.phase != ActiveCallPhase.DIALING
                        }
                    }
                    if (active?.callId == callId && active.phase == ActiveCallPhase.ACTIVE) {
                        val activation = if (verified.immediateDraft != null) CallActivation.Immediate(draft) else CallActivation.Scheduled(draft)
                        ai.startOnActiveCall(active, activation)
                    }
                }
            } catch (_: android.database.sqlite.SQLiteException) {
                android.util.Log.w("ScheduledCall", "Could not record Telecom verification")
            }
        }
    }

    companion object {
        const val EXTRA_TOKEN = "com.kanhaji.vaani.dialer.SCHEDULE_ATTEMPT"
    }
}
