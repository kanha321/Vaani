package com.kanhaji.vaani.domain.assistant

import com.kanhaji.vaani.model.scheduling.ScheduledSim

internal interface AssistantCallGateway {
    fun availableSims(): List<ScheduledSim>
    suspend fun placeImmediate(proposal: AssistantProposal.Call, subscriptionId: Int): String?
}

internal suspend fun AssistantCallGateway.submitConfirmedCall(proposal: AssistantProposal.Call, subscriptionId: Int): String? =
    try {
        placeImmediate(proposal, subscriptionId)
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        "Could not confirm the call request. Check Tasks and Recents before trying again."
    }
