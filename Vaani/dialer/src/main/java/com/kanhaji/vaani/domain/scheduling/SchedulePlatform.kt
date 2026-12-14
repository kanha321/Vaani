package com.kanhaji.vaani.domain.scheduling

import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.model.scheduling.ScheduledSim

internal interface ScheduleAlarms {
    fun hasAccess(): Boolean
    fun register(call: ScheduledCall, at: Long): Boolean
    fun cancel(call: ScheduledCall)
}

internal interface ScheduleAlerts {
    fun show(call: ScheduledCall)
    fun clear(id: Long)
}

internal interface ScheduledTelecom {
    fun hasActiveCalls(): Boolean? = null
    fun availableSims(): List<ScheduledSim>
    fun normalizeNumber(number: String, subscriptionId: Int): String?
    fun checkReady(call: ScheduledCall): String?
    fun place(call: ScheduledCall): String?
}
