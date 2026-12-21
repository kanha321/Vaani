package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.CellularPartyDirectory
import com.kanhaji.vaani.domain.ContactCallInstructions
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.PreviousCallHistory
import com.kanhaji.vaani.domain.scheduling.CallScheduler
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.telecom.scheduling.CallbackCoordinator
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

internal class LiveCallContextFactory(
    private val parties: CellularPartyDirectory,
    private val transcripts: CallTranscriptRepository,
    private val scheduler: CallScheduler,
    private val callbacks: CallbackCoordinator,
    private val settings: GeminiSettingsRepository,
    private val instructions: ContactCallInstructions
) {
    fun verifiedNumber(callId: String): String? = parties.get(callId)?.number
    fun historyNumber(callId: String): String? = parties.historyNumber(callId)

    suspend fun answerActivation(call: ActiveCallState, fallback: CallActivation) = callbacks.activation(call.callId, fallback)
    suspend fun preparedAnswerActivation(call: ActiveCallState, fallback: CallActivation) = callbacks.preparedActivation(call.callId, fallback)

    suspend fun create(call: ActiveCallState, activation: CallActivation, config: GeminiConfig, isCurrent: () -> Boolean): LiveCallContext {
        val party = parties.get(call.callId)
        if (party == null) return LiveCallContext(call, activation, config, false, valid = isCurrent)
        val started = System.currentTimeMillis()
        val valid = { isCurrent() && parties.get(call.callId) == party }
        val instruction = instructions.forParty(party)?.takeIf { parties.get(call.callId) == party }
        return LiveCallContext(
            call, activation, config, historyAvailable = true,
            readHistory = { topic ->
                if (!settings.config.value.usePreviousCallTranscripts) """{"status":"unavailable"}"""
                else PreviousCallHistory.response(
                    transcripts.sessions.value,
                    party.number, parties.activeIds(), started, topic
                )
            },
            resumeTask = { id, revision -> scheduler.continuation.resumeTask(call.callId, id, revision) },
            recordOutcome = { id, revision, completed -> scheduler.continuation.report(call.callId, id, revision, completed) },
            valid = valid,
            contactInstruction = instruction,
            participantInvalidated = if (instruction == null) emptyFlow()
                else parties.observe(call.callId).filter { it != party }.map { Unit }
        )
    }
}
