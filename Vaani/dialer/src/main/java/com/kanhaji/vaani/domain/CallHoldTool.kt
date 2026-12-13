package com.kanhaji.vaani.domain

import kotlinx.serialization.json.*

internal object CallHoldTool {
    const val NAME = "wait_for_caller"
    val declaration = buildJsonObject {
        put("name", NAME)
        put("description", "When the other person actually asks you to wait, signal the hold once. " +
            "Use the meaning of the whole utterance, including negation, in any language.")
        putJsonObject("parameters") {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("seconds") {
                    put("type", "INTEGER")
                    put("description", "Requested waiting time in seconds. Omit if unspecified.")
                }
            }
        }
    }
}
