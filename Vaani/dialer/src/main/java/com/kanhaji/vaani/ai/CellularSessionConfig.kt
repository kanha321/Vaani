package com.kanhaji.vaani.ai

import com.kanhaji.vaani.dialer.BuildConfig
import com.kanhaji.vaani.domain.GeminiSetupConfig

internal fun GeminiSetupConfig.withCallTiming(): GeminiSetupConfig = copy(
    turnTaking = if (BuildConfig.CONVERSATIONAL_CALLS) turnTaking?.copy(silenceMs = BuildConfig.CALL_SILENCE_MS) else null
)

internal fun com.kanhaji.vaani.domain.CallActivation.liveSetup(
    config: com.kanhaji.vaani.model.GeminiConfig,
    references: com.kanhaji.vaani.domain.library.CallReferences,
    call: com.kanhaji.vaani.model.ActiveCallState? = null
): GeminiSetupConfig = references.configure(setup(config, call).withCallTiming())
