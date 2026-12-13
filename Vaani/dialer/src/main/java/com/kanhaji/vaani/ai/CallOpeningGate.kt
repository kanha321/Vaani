package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.GeminiLiveClient
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay

/** One opening per bridge session. Downlink is 16 kHz signed little-endian PCM. */
internal class CallOpeningGate {
    private val finished = AtomicBoolean(false)

    fun suppress(): Boolean {
        return finished.compareAndSet(false, true)
    }

    fun observe(pcm: ByteArray): Boolean {
        if (finished.get() || pcm.size < 2) return false
        var energy = 0L
        for (i in 0 until pcm.size - 1 step 2) {
            val sample = (pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 255)
            energy += sample * sample
        }
        return energy / (pcm.size / 2) >= 256 * 256 && suppress()
    }

    suspend fun sendWhenReady(activation: CallActivation, client: GeminiLiveClient, active: () -> Boolean, trace: (String) -> Unit = {}) {
        yield()
        val listenFirst = activation is CallActivation.Outbound || activation == CallActivation.Handoff
        trace("openingWaiting listenFirst=$listenFirst")
        if (!awaitOpening(listenFirst) || !active()) {
            trace("openingSkipped")
            return
        }
        trace("openingCue transport=${if (listenFirst) "realtimeText" else "clientContent"}")
        if (listenFirst) client.sendCallOpening(activation.opening()) else client.sendClientGreeting(activation.opening())
    }

    suspend fun awaitOpening(listenFirst: Boolean): Boolean {
        if (listenFirst && !finished.get()) delay(3000)
        return finished.compareAndSet(false, true)
    }
}
