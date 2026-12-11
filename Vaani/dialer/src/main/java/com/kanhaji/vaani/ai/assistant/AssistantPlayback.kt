package com.kanhaji.vaani.ai.assistant

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlin.coroutines.coroutineContext

/** One ordered writer per playback session. The socket and UI never wait for speaker capacity. */
internal class AssistantPlayback {
    private sealed interface Item {
        data class Audio(val pcm: ByteArray) : Item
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
            try {
                for (item in items) {
                    ensureActive()
                    when (item) {
                        is Item.Audio -> {
                            val track = speaker ?: openSpeaker().also { speaker = it }
                            writeFully(item.pcm) { pcm, offset, size ->
                                track.write(pcm, offset, size, AudioTrack.WRITE_NON_BLOCKING)
                            }
                            framesWritten += item.pcm.size / 2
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
                android.util.Log.w("VaaniLiveAudio", "Speaker playback failed", failure)
            } finally {
                items.close()
                while (true) {
                    val pending = items.tryReceive().getOrNull() ?: break
                    if (pending is Item.Drain) pending.done.complete(false)
                }
                speaker?.let { track ->
                    try { track.pause(); track.flush() } finally { track.release() }
                }
            }
        }
    }

    fun play(pcm: ByteArray) { queue?.trySend(Item.Audio(pcm)) }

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

    private fun openSpeaker(): AudioTrack {
        val rate = 24_000
        val format = AudioFormat.Builder().setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
        val minimum = AudioTrack.getMinBufferSize(rate, format.channelMask, format.encoding)
        return AudioTrack.Builder().setAudioFormat(format)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setBufferSizeInBytes(maxOf(minimum * 2, rate / 4))
            .setTransferMode(AudioTrack.MODE_STREAM).build().also { track ->
                track.setStartThresholdInFrames(minOf(track.bufferSizeInFrames, rate / 20))
                track.play()
            }
    }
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
