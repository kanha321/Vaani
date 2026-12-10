package com.kanhaji.vaani.ui.recordings

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RecordingPlaybackState(
    val activeId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

class CallAudioPlayer(
    private val scope: CoroutineScope,
    private val context: Context? = null
) {
    private val _playback = MutableStateFlow(RecordingPlaybackState())
    val playback: StateFlow<RecordingPlaybackState> = _playback.asStateFlow()

    private var player: MediaPlayer? = null
    private var tickerJob: Job? = null

    fun togglePlay(recordingId: String, filePath: String) {
        val current = _playback.value
        val activePlayer = player
        if (current.activeId == recordingId && activePlayer != null) {
            if (current.isPlaying) {
                runCatching { activePlayer.pause() }
                tickerJob?.cancel()
                _playback.value = current.copy(isPlaying = false, positionMs = activePlayer.currentPosition.toLong())
            } else {
                runCatching { activePlayer.start() }
                startTicker(recordingId, activePlayer)
            }
            return
        }
        stop()
        runCatching {
            val mp = MediaPlayer().apply {
                if (filePath.startsWith("content://") && context != null) {
                    setDataSource(context, Uri.parse(filePath))
                } else {
                    setDataSource(filePath)
                }
                prepare()
                setOnCompletionListener { stop() }
                start()
            }
            player = mp
            startTicker(recordingId, mp)
        }.onFailure {
            stop()
        }
    }

    fun stop() {
        tickerJob?.cancel()
        tickerJob = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _playback.value = RecordingPlaybackState()
    }

    private fun startTicker(recordingId: String, mp: MediaPlayer) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (true) {
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
                val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                _playback.value = RecordingPlaybackState(recordingId, playing, pos, dur)
                if (!playing) break
                delay(250L)
            }
        }
    }
}
