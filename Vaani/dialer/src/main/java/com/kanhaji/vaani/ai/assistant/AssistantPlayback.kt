package com.kanhaji.vaani.ai.assistant

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlin.coroutines.coroutineContext

/** One ordered writer per playback session. The socket and UI never wait for speaker capacity. */
internal class AssistantPlayback(
    private val usage: Int = AudioAttributes.USAGE_MEDIA,
    private val outputDevice: AudioDeviceInfo? = null,
    private val startBufferMs: Int = 50
) {
    private sealed interface Item {
        data class Audio(val pcm: ByteArray) : Item
        data object FinishTurn : Item
        data class Drain(val done: CompletableDeferred<Boolean>) : Item
    }

    private var queue: Channel<Item>? = null
    private var worker: Job? = null

    fun start() {
        if (worker?.isActive == true) return
        val items = Channel<Item>(Channel.UNLIMITED)
        queue = items
        worker = CoroutineScope(Dispatchers.IO).launch {
            var speaker: AudioTrack? = null
            var framesWritten = 0L
            var lastUnderruns = 0
            try {
                for (item in items) {
                    ensureActive()
                    when (item) {
                        is Item.Audio -> {
                            val track = speaker ?: openAssistantSpeaker(usage, outputDevice, startBufferMs).also { speaker = it }
                            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                                track.setStartThresholdInFrames(startThreshold(track))
                                Log.d("VaaniLiveAudio", "speakerStart thresholdFrames=${track.startThresholdInFrames}")
                                track.play()
                            }
                            writeFully(item.pcm) { pcm, offset, size ->
                                track.write(pcm, offset, size, AudioTrack.WRITE_NON_BLOCKING)
                            }
                            framesWritten += item.pcm.size / 2
                        }
                        Item.FinishTurn -> speaker?.takeIf { framesWritten > 0 }?.let { track ->
                            track.queueTurnTail()
                            awaitSpeaker(track, framesWritten)
                            track.pause()
                            track.flush()
                            val underruns = track.underrunCount
                            Log.d("VaaniLiveAudio", "speakerTurnFinished framesWritten=$framesWritten underrunsSinceLastTurn=${underruns - lastUnderruns}")
                            lastUnderruns = underruns
                            framesWritten = 0
                        }
                        is Item.Drain -> {
                            try {
                                val track = speaker
                                if (track != null) awaitSpeaker(track, framesWritten)
                                item.done.complete(true)
                            } finally {
                                item.done.complete(false)
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IllegalStateException) {
                Log.w("VaaniLiveAudio", "Speaker playback failed type=${failure.javaClass.simpleName}")
            } finally {
                items.close()
                while (true) {
                    val pending = items.tryReceive().getOrNull() ?: break
                    if (pending is Item.Drain) pending.done.complete(false)
                }
                speaker?.let { track ->
                    Log.d("VaaniLiveAudio", "speakerReleased framesWritten=$framesWritten underruns=${track.underrunCount}")
                    try { track.pause(); track.flush() } finally { track.release() }
                }
            }
        }
    }

    fun play(pcm: ByteArray) { queue?.trySend(Item.Audio(pcm)) }

    fun finishTurn() { queue?.trySend(Item.FinishTurn) }

    suspend fun drain(): Boolean {
        val done = CompletableDeferred<Boolean>()
        return queue?.trySend(Item.Drain(done))?.isSuccess == true && done.await()
    }

    fun stop() {
        worker?.cancel()
        queue?.close()
        queue = null
        worker = null
    }

    suspend fun stopAndWait() {
        val previous = worker
        stop()
        previous?.join()
    }

    private suspend fun awaitSpeaker(track: AudioTrack, target: Long) {
        // A short final packet can be smaller than the normal startup threshold.
        track.setStartThresholdInFrames(1)
        var lastHead = -1L
        var lastAdvance = android.os.SystemClock.elapsedRealtime()
        while (true) {
            val head = track.playbackHeadPosition.toLong() and 0xffffffffL
            if (head >= target) return
            val now = android.os.SystemClock.elapsedRealtime()
            if (head != lastHead) {
                lastHead = head
                lastAdvance = now
            }
            check(now - lastAdvance < 3000) { "Speaker stopped advancing" }
            delay(10)
        }
    }

    private fun startThreshold(track: AudioTrack): Int =
        minOf(track.bufferSizeInFrames, track.sampleRate * startBufferMs / 1000)


}

internal suspend fun writeFully(pcm: ByteArray, write: (ByteArray, Int, Int) -> Int) {
    var offset = 0
    while (offset < pcm.size) {
        coroutineContext.ensureActive()
        val count = write(pcm, offset, pcm.size - offset)
        check(count >= 0) { "AudioTrack write failed ($count)" }
        if (count == 0) delay(5) else offset += count
    }
}
