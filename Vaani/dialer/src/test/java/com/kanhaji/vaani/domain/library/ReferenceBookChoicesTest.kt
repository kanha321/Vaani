package com.kanhaji.vaani.domain.library

import org.junit.Assert.assertEquals
import org.junit.Test

class ReferenceBookChoicesTest {
    private val choices = ReferenceBookChoices(
        listOf("Guide" to "index", "Guide" to "chapter", "Other" to "other", null to "standalone")
    )

    @Test fun documentIds_whenBookIsSelected_includesIndexAndChapters() {
        val selected = choices.documentIds(listOf("Guide"))

        assertEquals(setOf("index", "chapter"), selected)
    }

    @Test fun selectedBooks_withPartialLegacySelection_leavesBookUnchecked() {
        val books = choices.selectedBooks(setOf("chapter", "other", "standalone"))

        assertEquals(listOf("Other"), books)
    }
}
