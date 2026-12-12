package com.kanhaji.vaani.model

import kotlinx.serialization.Serializable

@Serializable
data class SavedCallRecording(
    val id: String,
    val callId: String,
    val number: String,
    val contactName: String?,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val durationSeconds: Long,
    val filePath: String,
    val sizeBytes: Long,
    val includesGemini: Boolean = false,
    val storageStatus: String? = null,
    val callLogId: Long? = null
)

enum class CallRecordingStatus {
    IDLE,
    RECORDING,
    ERROR
}

data class CallRecordingUiState(
    val status: CallRecordingStatus = CallRecordingStatus.IDLE,
    val activeCallId: String? = null,
    val elapsedSeconds: Long = 0L,
    val errorMessage: String? = null
)
