package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.GeminiLiveClient
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/** One opening per bridge session. Downlink is 16 kHz signed little-endian PCM. */
internal class CallOpeningGate {
    private val finished = AtomicBoolean(false)
    private val activity = Channel<Unit>(Channel.CONFLATED)

    fun suppress() {
        finished.set(true)
        activity.trySend(Unit)
    }

    fun observe(pcm: ByteArray) {
        if (finished.get() || pcm.size < 2) return
        var energy = 0L
        for (i in 0 until pcm.size - 1 step 2) {
            val sample = (pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 255)
            energy += sample * sample
        }
        if (energy / (pcm.size / 2) >= 256 * 256) activity.trySend(Unit)
    }

    suspend fun sendWhenReady(activation: CallActivation, client: GeminiLiveClient, active: () -> Boolean) {
        yield()
        val listenFirst = activation is CallActivation.Outbound || activation == CallActivation.Handoff
        if (!awaitOpening(listenFirst) || !active()) return
        if (listenFirst) client.sendCallOpening(activation.opening()) else client.sendClientGreeting(activation.opening())
    }

    suspend fun awaitOpening(listenFirst: Boolean): Boolean {
        if (listenFirst) {
            var silenceMs = 3000L
            while (!finished.get() && withTimeoutOrNull(silenceMs) { activity.receive() } != null) {
                silenceMs = 400L
            }
        }
        return finished.compareAndSet(false, true)
    }
}
