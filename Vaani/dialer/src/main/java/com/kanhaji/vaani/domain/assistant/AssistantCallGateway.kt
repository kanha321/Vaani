package com.kanhaji.vaani.domain.assistant

import com.kanhaji.vaani.model.scheduling.ScheduledSim

internal interface AssistantCallGateway {
    fun availableSims(): List<ScheduledSim>
    fun placeImmediate(number: String, subscriptionId: Int, goal: String = ""): String?
}
