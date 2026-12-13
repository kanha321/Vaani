package com.kanhaji.vaani.domain

import kotlinx.serialization.json.*

data class TurnTakingConfig(val silenceMs: Int = 600, val prefixMs: Int = 200)

internal fun JsonObjectBuilder.addTurnTaking(config: GeminiSetupConfig, modelPath: String) {
    val timing = config.turnTaking ?: return
    if (config.personalAssistant || modelPath != "models/gemini-4-live") return
    putJsonObject("realtimeInputConfig") {
        put("activityHandling", "START_OF_ACTIVITY_INTERRUPTS")
        putJsonObject("automaticActivityDetection") {
            put("silenceDurationMs", timing.silenceMs)
            put("prefixPaddingMs", timing.prefixMs)
        }
    }
}
