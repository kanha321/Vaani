package com.kanhaji.vaani.ui.recents

import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.ui.recordings.CallAudioPlayer
import com.kanhaji.vaani.model.SavedCallRecording
import android.content.Context
import androidx.lifecycle.ViewModel
import com.kanhaji.vaani.data.scheduling.ScheduleDatabase
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult

internal class CallHistoryViewModel(
    private val calls: CallLogRepository, db: ScheduleDatabase,
    private val recordings: CallRecordingRepository, transcripts: CallTranscriptRepository,
    context: Context
) : ViewModel() {
    private val index = db.callIndex()
    private val player = CallAudioPlayer(viewModelScope, context)
    val playback = player.playback
    fun toggleRecording(recording: SavedCallRecording) = player.togglePlay(recording.id, recording.filePath)
    fun stopPlayback() = player.stop()
    override fun onCleared() = player.stop()

    val sessions = transcripts.sessions
    fun page(number: String, contact: String?, size: Int) = index.page(number, contact, size)
    fun attachments(ids: List<Long>) = recordings.attachments(ids)
    suspend fun refresh(): String = when (val result = calls.refresh()) {
        is DialerResult.Success -> ""
        is DialerResult.Failure -> if (result.error == DialerError.MissingPermission)
            "Call history permission required" else "Could not load history"
    }
}
