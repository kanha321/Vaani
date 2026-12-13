package com.kanhaji.vaani.domain.library

import com.kanhaji.vaani.domain.GeminiFunctionCall
import com.kanhaji.vaani.domain.GeminiProtocol
import com.kanhaji.vaani.domain.GeminiSetupConfig
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class ReferenceLibraryTest {
    private val setup = GeminiSetupConfig("gemini-4-live", "MINIMAL", "Aoede", "Base", personalAssistant = true)
    private val doc = ReferenceDocument("approved", "Meeting", "Call 9876543210", "Use the east entrance. Call 9876543210.", 0)
    private fun call(id: String) = GeminiFunctionCall("request", ReferenceLibrary.READ,
        arguments = buildJsonObject { put("document_id", id) })

    @Test fun supportsName_forChapterFolder_acceptsMarkdownAndTextExtensions() {
        val names = listOf("Chapter One.md", "Chapter Two.MD", "Chapter 3.txt", "archive.zip", "README")

        val supported = names.filter(ReferenceImport::supportsName)

        assertEquals(names.take(3), supported)
    }

    @Test fun parse_markdownImport_extractsMetadataAndPreservesBody() {
        val text = "# Pickup\nUse the east entrance."
        val doc = ReferenceImport.parse("pickup.md", text.encodeToByteArray(), "id", 1)
        assertEquals("Pickup", doc.title)
        assertEquals("Use the east entrance.", doc.summary)
        assertEquals(text, doc.body)
    }

    @Test fun parse_invalidOrOversizedInput_rejectsImport() {
        assertThrows(ReferenceAccessException::class.java) {
            ReferenceImport.parse("sheet.txt", byteArrayOf(0xC3.toByte(), 0x28), "id", 0)
        }
        assertThrows(ReferenceAccessException::class.java) {
            ReferenceImport.parse("sheet.txt", ByteArray(8193) { 65 }, "id", 0)
        }
    }

    @Test fun configure_emptySelection_preservesOriginalSetup() {
        assertEquals(setup, SessionReferences(emptyList()).configure(setup))
    }

    @Test fun configure_selectedDocument_exposesOnlyRedactedIndexAndKeepsAssistantTools() {
        val payload = GeminiProtocol.buildSetupJson(SessionReferences(listOf(doc)).configure(setup))
        assertTrue(payload.contains(ReferenceLibrary.READ))
        assertTrue(payload.contains("BLOCKING"))
        assertTrue(payload.contains("confirm_reviewed_call"))
        assertTrue(payload.contains("3210"))
        assertFalse(payload.contains("9876543210"))
        assertFalse(payload.contains("east entrance"))
    }

    @Test fun configure_bookSelection_listsOnlyApprovedChaptersAndRedactsBookName() {
        val chapter = doc.copy(book = "Project 9876543210")
        val session = SessionReferences(listOf(chapter))
        val prompt = session.configure(setup).systemInstruction
        assertTrue(prompt.contains("\"chapters\""))
        assertTrue(prompt.contains("Project"))
        assertFalse(prompt.contains("9876543210"))
        assertFalse(session.read(call("other-chapter")).contains("east entrance"))
    }

    @Test fun configure_selectedBookIndex_isDiscoverableAndRemainsAnExplicitRead() {
        val index = doc.copy(id = "book-index", book = "Project", bookIndex = true, body = "Outline of the chapters")
        val chapter = doc.copy(book = "Project")
        val session = SessionReferences(listOf(index, chapter))
        val prompt = session.configure(setup).systemInstruction
        assertTrue(prompt.contains("\"index\":{\"id\":\"book-index\""))
        assertTrue(prompt.contains("\"chapters\":[{\"id\":\"approved\""))
        assertFalse(prompt.contains(index.body))
        assertTrue(session.read(call(index.id)).contains(index.body))
        assertFalse(SessionReferences(listOf(chapter)).read(call(index.id)).contains(index.body))
    }

    @Test fun configure_selectedReferences_providesCatalogAndInstructsOnDemandReads() {
        val session = SessionReferences(listOf(doc.copy(book = "Project handbook")))

        val prompt = session.configure(setup).systemInstruction

        assertTrue(prompt.contains("Project handbook"))
        assertTrue(prompt.contains("use read_library_file before answering about a capability or how it works"))
        assertTrue(prompt.contains("Do not open files at startup"))
        assertFalse(prompt.contains("Use the east entrance"))
    }

    @Test fun configure_internalCatalog_instructsAssistantToKeepLookupDetailsPrivate() {
        val session = SessionReferences(listOf(doc.copy(book = "Project handbook")))

        val prompt = session.configure(setup).systemInstruction

        assertTrue(prompt.contains("In spoken and written replies, give the factual answer directly."))
        assertTrue(prompt.contains("If asked to list available books or explain the reference lookup system itself"))
        assertTrue(prompt.contains("Invite the person to ask about a topic instead."))
    }

    @Test fun read_exactSelectionOnly_returnsRedactedReference() {
        val session = SessionReferences(listOf(doc))
        val result = session.read(call("approved"))
        assertTrue(result.contains("east entrance"))
        assertFalse(result.contains("9876543210"))
        for (path in listOf("unselected", "../approved", "/approved")) {
            assertFalse(session.read(call(path)).contains("east entrance"))
        }
    }

    @Test fun read_twelveRecentReads_limitsAndThenAllowsReread() {
        var now = 0L
        val session = SessionReferences(listOf(doc)) { now }
        repeat(12) { assertTrue(session.read(call(doc.id)).contains("east entrance")) }
        assertTrue(session.read(call(doc.id)).contains("limit"))
        now = 60_000
        assertTrue(session.read(call(doc.id)).contains("east entrance"))
    }

    @Test fun configure_unsupportedThinkingMode_rejectsSelectedFiles() {
        assertThrows(ReferenceAccessException::class.java) {
            SessionReferences(listOf(doc)).configure(setup.copy(thinkingLevel = "HIGH"))
        }
    }

    @Test fun create_oversizedIndex_rejectsSelection() {
        val longSummary = "क".repeat(240)
        assertThrows(ReferenceAccessException::class.java) {
            SessionReferences(List(10) { doc.copy(id = "file-$it", summary = longSummary) })
        }
    }
}
