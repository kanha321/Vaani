package com.kanhaji.vaani.telecom

import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal val isRealmeXt: Boolean get() = Build.DEVICE == "RMX1921"

internal class LegacyMicrophoneControl {
    private val state = MutableStateFlow<Boolean?>(null)
    val muted = state.asStateFlow()
    private var pending = false

    @Synchronized
    fun update(muted: Boolean?) {
        pending = false
        state.value = muted
    }

    @Synchronized
    fun acknowledge(value: Byte) {
        if (pending && (value.toInt() == 0 || value.toInt() == 1)) update(value.toInt() == 1)
    }

    @Synchronized
    fun toggle(queue: BridgeTransmitQueue?): Boolean {
        val current = state.value ?: return false
        if (!pending && queue != null) pending = queue.setLegacyMute(!current)
        return true
    }
}
