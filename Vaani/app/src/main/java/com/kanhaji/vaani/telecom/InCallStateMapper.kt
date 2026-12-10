package com.kanhaji.vaani.telecom

import android.net.Uri
import android.os.Build
import android.telecom.Call
import com.kanhaji.vaani.data.AndroidSimProvider
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AudioRoute

object InCallStateMapper {

    @Suppress("DEPRECATION")
    fun callStateOf(call: Call): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) call.details.state else call.state

    fun mapPhase(state: Int): ActiveCallPhase = when (state) {
        Call.STATE_SELECT_PHONE_ACCOUNT -> ActiveCallPhase.SELECT_SIM
        Call.STATE_RINGING -> ActiveCallPhase.RINGING
        Call.STATE_ACTIVE -> ActiveCallPhase.ACTIVE
        Call.STATE_HOLDING -> ActiveCallPhase.HOLDING
        Call.STATE_DISCONNECTING -> ActiveCallPhase.DISCONNECTING
        Call.STATE_DISCONNECTED -> ActiveCallPhase.DISCONNECTED
        else -> ActiveCallPhase.DIALING
    }

    fun toActiveCallState(
        call: Call,
        connectTimeMs: Long?,
        contactsRepository: ContactsRepository,
        simProvider: AndroidSimProvider,
        isMuted: Boolean,
        activeRoute: AudioRoute,
        availableRoutes: Set<AudioRoute>
    ): ActiveCallState {
        val details = call.details
        val number = details?.handle?.schemeSpecificPart?.let { Uri.decode(it) }.orEmpty()
        val contact = if (number.isNotBlank()) contactsRepository.lookupByNumber(number) else null
        val displayName = contact?.displayName
            ?: details?.contactDisplayName?.toString()?.takeIf { it.isNotBlank() }
            ?: details?.callerDisplayName?.toString()?.takeIf { it.isNotBlank() }

        val state = callStateOf(call)
        val phase = mapPhase(state)
        val effectiveConnectTime = details?.connectTimeMillis?.takeIf { it > 0L } ?: connectTimeMs
        val sims = simProvider.getSimAccounts()
        val accountId = details?.accountHandle?.id
        val simLabel = if (sims.size > 1 && !accountId.isNullOrBlank()) {
            sims.firstOrNull { it.id == accountId }?.label
        } else {
            null
        }
        return ActiveCallState(
            callId = "call_${details?.creationTimeMillis ?: call.hashCode()}",
            number = number,
            contactName = displayName,
            phase = phase,
            connectTimeMs = effectiveConnectTime,
            isMuted = isMuted,
            activeRoute = activeRoute,
            availableRoutes = availableRoutes,
            simLabel = simLabel,
            availableSims = if (phase == ActiveCallPhase.SELECT_SIM) sims else emptyList()
        )
    }
}
