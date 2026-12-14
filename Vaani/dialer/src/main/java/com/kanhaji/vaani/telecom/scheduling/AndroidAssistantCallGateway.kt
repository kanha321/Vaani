package com.kanhaji.vaani.telecom.scheduling

import com.kanhaji.vaani.domain.assistant.AssistantCallGateway
import com.kanhaji.vaani.domain.assistant.AssistantProposal
import com.kanhaji.vaani.domain.scheduling.CallScheduler
import com.kanhaji.vaani.model.scheduling.ScheduleDraft

internal class AndroidAssistantCallGateway(
    private val telecom: AndroidScheduledTelecom,
    private val tasks: CallScheduler
) : AssistantCallGateway {
    override fun availableSims() = telecom.availableSims()

    override suspend fun placeImmediate(proposal: AssistantProposal.Call, subscriptionId: Int): String? {
        val number = proposal.recipient.number
        if (proposal.goal.isBlank()) return telecom.placePersonal(number, subscriptionId)
        val timing = proposal.timing
        return tasks.placeImmediate(ScheduleDraft(
            number = number, subscriptionId = subscriptionId, startsAt = 0, endsAt = 0,
            zoneId = proposal.zoneId, goal = proposal.goal, allowedInfo = proposal.allowedInfo,
            endCondition = proposal.endCondition, voicemail = "", maxAttempts = 1, overrideQuietHours = true,
            taskTimeText = timing?.wording, taskStartAt = timing?.startAt, taskEndAt = timing?.endAt
        ))
    }
}
