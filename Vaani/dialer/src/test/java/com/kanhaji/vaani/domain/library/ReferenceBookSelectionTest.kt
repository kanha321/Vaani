package com.kanhaji.vaani.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReferenceBookSelectionTest {
    @Test fun error_withoutIndex_requiresIndex() {
        val selection = ReferenceBookSelection(null, listOf("chapter.md"))

        assertEquals("Select one index file.", selection.error)
    }

    @Test fun error_withoutChapters_requiresChapter() {
        val selection = ReferenceBookSelection("index.txt", emptyList())

        assertEquals("Select at least one chapter file.", selection.error)
    }

    @Test fun error_withIndexAlsoSelectedAsChapter_rejectsOverlap() {
        val selection = ReferenceBookSelection("index.txt", listOf("chapter.md", "index.txt"))

        assertEquals("Choose different files for the index and chapters.", selection.error)
    }

    @Test fun error_withIndexAndChapters_acceptsSelection() {
        val selection = ReferenceBookSelection("index.txt", listOf("one.md", "two.md"))

        assertNull(selection.error)
    }
}
