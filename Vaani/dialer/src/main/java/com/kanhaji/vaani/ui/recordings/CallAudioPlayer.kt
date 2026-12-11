package com.kanhaji.vaani.ui.recordings

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RecordingPlaybackState(
    val activeId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPreparing: Boolean = false
)

class CallAudioPlayer(
    private val scope: CoroutineScope,
    private val context: Context? = null
) {
    private val _playback = MutableStateFlow(RecordingPlaybackState())
    val playback: StateFlow<RecordingPlaybackState> = _playback.asStateFlow()

    private var player: MediaPlayer? = null
    private var tickerJob: Job? = null
    private var pausedByUser = false
    private var activeRecordingId: String? = null

    @Synchronized
    fun togglePlay(recordingId: String, filePath: String) {
        val currentPlayer = player
        if (activeRecordingId == recordingId && currentPlayer != null) {
            if (_playback.value.isPreparing) {
                stop()
                return
            }
            if (!pausedByUser) {
                pausedByUser = true
                runCatching { currentPlayer.pause() }
                tickerJob?.cancel()
                val dur = runCatching { currentPlayer.duration.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
                val pos = runCatching { currentPlayer.currentPosition.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
                _playback.value = RecordingPlaybackState(recordingId, isPlaying = false, positionMs = pos, durationMs = dur)
                return
            } else if (runCatching { currentPlayer.start(); true }.getOrDefault(false)) {
                pausedByUser = false
                startTicker(recordingId, currentPlayer)
                return
            }
        }

        stop()
        runCatching {
            val mp = MediaPlayer()
            player = mp
            activeRecordingId = recordingId
            _playback.value = RecordingPlaybackState(activeId = recordingId, isPreparing = true)
            mp.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                if (filePath.startsWith("content://") && context != null) {
                    context.contentResolver.openFileDescriptor(Uri.parse(filePath), "r")?.use { pfd ->
                        setDataSource(pfd.fileDescriptor)
                    } ?: setDataSource(context, Uri.parse(filePath))
                } else {
                    setDataSource(filePath)
                }
                setOnPreparedListener { startPrepared(recordingId, it) }
                setOnCompletionListener { stopIfCurrent(it) }
                setOnErrorListener { failed, _, _ -> stopIfCurrent(failed); true }
                prepareAsync()
            }
        }.onFailure {
            stop()
        }
    }

    @Synchronized
    private fun startPrepared(recordingId: String, mp: MediaPlayer) {
        if (player !== mp) return
        runCatching {
            mp.start()
            startTicker(recordingId, mp)
        }.onFailure { stop() }
    }

    @Synchronized
    private fun stopIfCurrent(mp: MediaPlayer) {
        if (player === mp) stop()
    }

    @Synchronized
    fun stop() {
        tickerJob?.cancel()
        tickerJob = null
        val mp = player
        player = null
        activeRecordingId = null
        pausedByUser = false
        if (mp != null) {
            runCatching { mp.setOnPreparedListener(null); mp.setOnCompletionListener(null); mp.setOnErrorListener(null) }
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
        _playback.value = RecordingPlaybackState()
    }

    private fun startTicker(recordingId: String, mp: MediaPlayer) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var idleChecks = 0
            while (isActive && player === mp && !pausedByUser) {
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
                val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                _playback.value = RecordingPlaybackState(recordingId, isPlaying = true, positionMs = pos, durationMs = dur)
                if (!playing) {
                    idleChecks++
                    if (idleChecks >= 3) {
                        stop()
                        break
                    }
                } else {
                    idleChecks = 0
                }
                delay(200L)
            }
        }
    }
}
