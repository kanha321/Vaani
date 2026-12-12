package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.ScheduledSim

internal object ScheduleSimSelection {
    fun resolve(sims: List<ScheduledSim>, selectedId: Int?): Int? = when (sims.size) {
        0 -> null
        1 -> sims.single().subscriptionId
        else -> selectedId?.takeIf { id -> sims.any { it.subscriptionId == id } }
    }
}
