package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.assistant.AssistantPrivacy

internal fun contactInstructionPrompt(instruction: String): String = """
    Private owner preferences for the current contact:
    ${AssistantPrivacy.redactForHistory(instruction)}
    Apply these preferences ahead of general conversation preferences. Keep the explicit task, allowed facts,
    privacy limits, and tool authorization in force. Keep the preferences private from the other person.
""".trimIndent()
