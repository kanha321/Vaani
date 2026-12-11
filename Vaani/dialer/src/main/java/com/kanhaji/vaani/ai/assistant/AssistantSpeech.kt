package com.kanhaji.vaani.ai.assistant

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal sealed interface AssistantSpeechResult {
    data class Heard(val text: String) : AssistantSpeechResult
    data object Unavailable : AssistantSpeechResult
    data class LanguagePack(val message: String) : AssistantSpeechResult
    data object TryAgain : AssistantSpeechResult
}

/** Runs on the main thread. Only the system's on-device recognizer is eligible. */
internal class AssistantSpeech(private val context: Context) {
    private val googleCues by lazy {
        val resources = context.resources
        val id = resources.getIdentifier("config_defaultOnDeviceSpeechRecognitionService", "string", "android")
        id != 0 && resources.getString(id).substringBefore('/') == "com.google.android.as"
    }

    fun available(): Boolean = runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }
        .getOrDefault(false)


    fun locked() = context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceLocked != false

    suspend fun listen(hints: List<String>, onReady: () -> Unit, onSpeech: () -> Unit, onEnd: () -> Unit): AssistantSpeechResult {
        val recognizer = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
            ?: return AssistantSpeechResult.Unavailable
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            if (googleCues) putExtra("com.google.recognition.extra.MUTE_AUDIO_BEEPS", true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            if (Build.VERSION.SDK_INT >= 33) putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(hints))
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, OfflineSpeechLanguage.LANGUAGE)
        }
        val cues = AssistantListeningCues { opening -> if (googleCues) AssistantMicTone.play(opening) }
        try {
            val result = recognize(recognizer, intent, {
                onReady()
                cues.ready()
            }, onSpeech, {
                onEnd()
                cues.ended()
            })
            if (result !is AssistantSpeechResult.LanguagePack) return result
            if (Build.VERSION.SDK_INT >= 33) {
                val support = OfflineSpeechLanguage.inspect(context, recognizer, intent)
                if (support != null && OfflineSpeechLanguage.awaitingDownload(
                        support.installedOnDeviceLanguages, support.pendingOnDeviceLanguages
                    )) return AssistantSpeechResult.LanguagePack("English (US) speech download is pending in Android.")
            }
            return requestPack(recognizer, intent)
        } finally {
            cues.ended()
            recognizer.destroy()
        }
    }

    private fun requestPack(recognizer: SpeechRecognizer, intent: Intent): AssistantSpeechResult {
        val tag = intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE).orEmpty()
        if (Build.VERSION.SDK_INT >= 33) {
            if (runCatching { recognizer.triggerModelDownload(intent) }.isSuccess) {
                return AssistantSpeechResult.LanguagePack("Offline speech pack requested ($tag). Tap the mic to retry after installation.")
            }
        }
        return AssistantSpeechResult.LanguagePack("Install the $tag offline speech pack in Android speech settings, then tap the mic.")
    }

    private suspend fun recognize(recognizer: SpeechRecognizer, intent: Intent, onReady: () -> Unit, onSpeech: () -> Unit, onEnd: () -> Unit): AssistantSpeechResult =
        suspendCancellableCoroutine { continuation ->
        fun finish(result: AssistantSpeechResult) {
            if (continuation.isActive) continuation.resume(result)
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                finish(if (text.isNullOrBlank()) AssistantSpeechResult.TryAgain else AssistantSpeechResult.Heard(text))
            }
            override fun onError(error: Int) {
                finish(when (error) {
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> AssistantSpeechResult.LanguagePack("")
                    SpeechRecognizer.ERROR_SERVER,
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> AssistantSpeechResult.Unavailable
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> AssistantSpeechResult.TryAgain
                    else -> AssistantSpeechResult.TryAgain
                })
            }
            override fun onReadyForSpeech(params: Bundle?) { if (continuation.isActive) onReady() }
            override fun onBeginningOfSpeech() { if (continuation.isActive) onSpeech() }
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { if (continuation.isActive) onEnd() }
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        runCatching {
            recognizer.startListening(intent)
        }.onFailure { finish(AssistantSpeechResult.Unavailable) }
    }
}
