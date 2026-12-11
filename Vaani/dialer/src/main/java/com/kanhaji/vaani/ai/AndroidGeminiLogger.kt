package com.kanhaji.vaani.ai

import android.util.Log
import com.kanhaji.vaani.domain.GeminiLogger

/** Android Logcat implementation of GeminiLogger for runtime diagnostics. */
class AndroidGeminiLogger : GeminiLogger {
    override fun d(tag: String, message: String) {
        Log.d(tag, message)
    }

    override fun w(tag: String, message: String, error: Throwable?) {
        if (error != null) Log.w(tag, message, error) else Log.w(tag, message)
    }
}
