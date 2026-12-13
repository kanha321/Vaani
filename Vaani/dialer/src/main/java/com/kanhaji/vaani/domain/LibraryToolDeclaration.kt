package com.kanhaji.vaani.domain

import com.kanhaji.vaani.domain.library.ReferenceLibrary
import kotlinx.serialization.json.*

internal fun withLibraryTool(existing: JsonArray): JsonArray = buildJsonArray {
    existing.forEach { add(it) }
    add(buildJsonObject { put("functionDeclarations", JsonArray(listOf(ReferenceLibrary.declaration))) })
}
