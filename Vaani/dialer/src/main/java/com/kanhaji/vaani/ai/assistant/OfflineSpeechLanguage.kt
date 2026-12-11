package com.kanhaji.vaani.ai.assistant

import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.SpeechRecognizer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal object OfflineSpeechLanguage {
    const val LANGUAGE = "en-US"

    fun awaitingDownload(installed: List<String>, pending: List<String>): Boolean =
        installed.none { it.equals(LANGUAGE, ignoreCase = true) } &&
            pending.any { it.equals(LANGUAGE, ignoreCase = true) }

    suspend fun inspect(context: Context, recognizer: SpeechRecognizer, intent: Intent): RecognitionSupport? {
        if (Build.VERSION.SDK_INT < 33) return null
        return withTimeoutOrNull(1500) {
            suspendCancellableCoroutine { continuation ->
                fun finish(value: RecognitionSupport?) {
                    if (continuation.isActive) continuation.resume(value)
                }
                runCatching {
                    recognizer.checkRecognitionSupport(intent, context.mainExecutor, object : RecognitionSupportCallback {
                        override fun onSupportResult(support: RecognitionSupport) = finish(support)
                        override fun onError(error: Int) = finish(null)
                    })
                }.onFailure { finish(null) }
            }
        }
    }
}
