package com.kanhaji.vaani.telecom

import android.telecom.Call
import com.kanhaji.vaani.telecom.scheduling.ScheduledCallObserver

internal class TelecomLifecycleCallback(
    private val outcomes: CallOutcomeObserver,
    private val scheduledCalls: ScheduledCallObserver,
    private val coordinator: InCallSessionCoordinator
) : Call.Callback() {
    override fun onStateChanged(call: Call, state: Int) {
        outcomes.update(call)
        coordinator.recordConnectTimeIfActive(call)
        scheduledCalls.onState(call)
        coordinator.syncStateAndForeground()
    }
    override fun onDetailsChanged(call: Call, details: Call.Details) = updateParty(call)
    override fun onParentChanged(call: Call, parent: Call?) = updateParty(call)
    override fun onChildrenChanged(call: Call, children: List<Call>) = updateParty(call)
    private fun updateParty(call: Call) {
        scheduledCalls.onState(call)
        coordinator.syncStateAndForeground()
    }
    override fun onCallDestroyed(call: Call) {
        scheduledCalls.onRemoved(call)
        coordinator.clearCall(call)
        coordinator.syncStateAndForeground()
    }
}
