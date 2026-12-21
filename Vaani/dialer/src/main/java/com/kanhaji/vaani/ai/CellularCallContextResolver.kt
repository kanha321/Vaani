package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.library.CallReferences
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.GeminiConfig

internal class CellularCallContextResolver(
    private val settings: GeminiSettingsRepository,
    private val references: suspend (GeminiConfig) -> CallReferences,
    private val factory: LiveCallContextFactory?
) {
    suspend fun resolve(
        call: ActiveCallState,
        activation: CallActivation,
        pickup: Boolean,
        preparing: Boolean = false,
        valid: () -> Boolean
    ): ResolvedCellularCall? {
        val key = settings.readApiKey()?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val config = settings.config.value
        val reason = when {
            !pickup -> activation
            preparing -> factory?.preparedAnswerActivation(call, activation) ?: activation
            else -> factory?.answerActivation(call, activation) ?: activation
        }
        val party = factory?.verifiedNumber(call.callId)
        val library = references(config)
        val context = factory?.create(call, reason, config, valid) ?: LiveCallContext(call, reason, config, false, valid = valid)
        val versions = when (reason) {
            is CallActivation.Callback -> reason.tasks.map { it.id to it.revision }
            is CallActivation.Scheduled -> listOfNotNull(reason.scheduleId?.let { it to reason.revision })
            is CallActivation.Immediate -> listOfNotNull(reason.taskId?.let { it to reason.revision })
            else -> emptyList()
        }
        val setup = CellularSetup(key, context.setup(library), party, versions, context.instructionContactKey)
        return ResolvedCellularCall(setup, config, reason, library, context)
    }
}
