package com.kanhaji.vaani.ai

import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.BridgeMode
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.domain.CallAudioFileWriter
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallRecordingDurationPolicy
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.toUserMessage
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun CoroutineScope.launchRecordingTicker(
    shouldRun: () -> Boolean,
    onTick: () -> Unit
): Job = launch {
    while (isActive && shouldRun()) {
        onTick()
        delay(1_000L)
    }
}

internal fun CoroutineScope.launchRecordBridgeCapture(
    audioBridge: CallAudioBridge,
    logger: GeminiLogger,
    onChunk: (ByteArray) -> Unit,
    onFailure: (String) -> Unit
): Job = launch {
    val res = audioBridge.start(BridgeMode.RECORD_UL_DL)
    if (res is DialerResult.Failure) {
        val msg = res.error.toUserMessage()
        logger.w(VaaniConstants.TAG_TELECOM, "Recording bridge failed: $msg")
        onFailure(msg)
        return@launch
    }
    val errJob = launch { audioBridge.errors.collect { onFailure(it) } }
    try { audioBridge.rxPcm16k.collect { onChunk(it) } } finally { errJob.cancel() }
}

/** Holds the active output file, encoder, and call metadata until the recording finishes. */
internal class ActiveCallRecordingSession private constructor(
    val id: String,
    @Volatile var call: ActiveCallState,
    private val file: File,
    private val writer: CallAudioFileWriter,
    val startedAtMs: Long
) {
    @Volatile var includesGemini: Boolean = false
    private var recordedSamples = 0L

    @Synchronized
    fun writePcm16k(pcm16k: ByteArray) {
        recordedSamples += writer.writePcm16k(pcm16k)
    }

    suspend fun finishAndSave(repository: CallRecordingRepository, endMs: Long, logger: GeminiLogger) {
        val (sampleCount, saved) = withContext(NonCancellable) {
            synchronized(this@ActiveCallRecordingSession) {
                val samples = recordedSamples
                val longEnough = CallRecordingDurationPolicy.shouldKeep(samples)
                val writerSaved = runCatching { writer.finish(keepFile = longEnough) }.getOrDefault(false)
                samples to (longEnough && writerSaved)
            }
        }
        if (sampleCount < CallRecordingDurationPolicy.MINIMUM_SAMPLE_COUNT) {
            logger.d(VaaniConstants.TAG_TELECOM, "Discarded short call recording samples=$sampleCount")
            return
        }
        if (!saved) return
        val clampedEnd = maxOf(startedAtMs, endMs)
        repository.saveRecording(
            SavedCallRecording(
                id = id,
                callId = call.callId,
                number = call.number,
                contactName = call.contactName,
                startedAtMs = startedAtMs,
                endedAtMs = clampedEnd,
                durationSeconds = CallRecordingDurationPolicy.durationSeconds(sampleCount),
                filePath = file.absolutePath,
                sizeBytes = file.length(),
                includesGemini = includesGemini
            )
        )
        logger.d(VaaniConstants.TAG_TELECOM, "Call recording saved size=${file.length()}B gemini=$includesGemini")
    }

    companion object {
        fun open(
            call: ActiveCallState,
            repository: CallRecordingRepository,
            writerFactory: () -> CallAudioFileWriter,
            startedAtMs: Long,
            aiActive: Boolean
        ): Result<ActiveCallRecordingSession> {
            val id = UUID.randomUUID().toString()
            val outFile = repository.createOutputFile(id)
            val writer = writerFactory()
            return runCatching { writer.start(outFile) }.map {
                ActiveCallRecordingSession(id, call, outFile, writer, startedAtMs).apply {
                    includesGemini = aiActive
                }
            }
        }
    }
}
