package com.kanhaji.vaani.telecom

import com.kanhaji.vaani.model.AudioRoute

interface InCallServiceBridge {
    fun answerForVaani(callId: String): Boolean = false
    fun answer()
    fun rejectOrDisconnect()
    fun applyMuted(muted: Boolean)
    fun applyRoute(route: AudioRoute)
    fun toggleHold()
    fun playDtmf(digit: Char)
    fun stopDtmf()
    fun selectSimAccount(simId: String)
}

object InCallBridgeRegistry {
    @Volatile
    var activeBridge: InCallServiceBridge? = null
}
