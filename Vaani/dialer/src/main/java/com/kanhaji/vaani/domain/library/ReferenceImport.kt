package com.kanhaji.vaani.domain.library

import com.kanhaji.vaani.domain.assistant.AssistantPrivacy

internal object ReferenceImport {
    private val headingLine = Regex("^#{1,6}\\s+(.+)$")

    fun supportsName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in setOf("md", "txt")

    fun parse(name: String, bytes: ByteArray, id: String, importedAt: Long): ReferenceDocument {
        if (!supportsName(name)) {
            throw ReferenceAccessException("Choose a Markdown (.md) or plain-text (.txt) file.")
        }
        if (bytes.size > ReferenceLibrary.MAX_FILE_BYTES) {
            throw ReferenceAccessException("Split this file into documents of 8 KiB or less.")
        }
        val body = runCatching { bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF") }
            .getOrElse { throw ReferenceAccessException("Save the file as UTF-8 text and import it again.") }
        if (body.isBlank() || body.any { it.isISOControl() && it !in "\t\r\n" }) {
            throw ReferenceAccessException("Choose a file containing readable text.")
        }
        if (AssistantPrivacy.redact(body).encodeToByteArray().size > ReferenceLibrary.MAX_FILE_BYTES) {
            throw ReferenceAccessException("Split this file into smaller documents so it fits after redaction.")
        }
        val heading = if (name.endsWith(".md", true)) body.lineSequence()
            .mapNotNull { headingLine.matchEntire(it.trim())?.groupValues?.get(1) }.firstOrNull() else null
        val title = (heading ?: name.substringBeforeLast('.')).take(ReferenceLibrary.MAX_TITLE)
        val summary = body.lineSequence().map(String::trim)
            .firstOrNull { it.isNotBlank() && !it.startsWith("#") }.orEmpty().take(ReferenceLibrary.MAX_SUMMARY)
        return ReferenceDocument(id, title.ifBlank { "Reference" }, summary, body, importedAt)
    }
}
