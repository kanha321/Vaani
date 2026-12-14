package com.kanhaji.vaani.domain.assistant

import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal data class AssistantRecipient(val ref: String, val name: String, val label: String, val number: String, val contactId: String? = null) {
    fun toRemoteReference() = buildJsonObject {
        put(AssistantTools.RECIPIENT, ref)
        put("name", AssistantPrivacy.contactLabel(name))
        AssistantPrivacy.suffix(number)?.let { put("lastFour", it) }
    }.toString()
}

internal sealed interface AssistantProposal {
    val id: String
    val recipient: AssistantRecipient

    data class Call(
        override val id: String,
        override val recipient: AssistantRecipient,
        val goal: String = "",
        val allowedInfo: String = "",
        val endCondition: String = "Finish when the requested task is complete.",
        val zoneId: String = "UTC",
        val timing: AssistantTaskTiming? = null
    ) : AssistantProposal
    data class Schedule(
        override val id: String,
        override val recipient: AssistantRecipient,
        val draft: ScheduleDraft
    ) : AssistantProposal
}
