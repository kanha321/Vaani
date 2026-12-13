package com.kanhaji.vaani.data.library

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.kanhaji.vaani.data.scheduling.ScheduleDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class ReferenceBookPersistenceTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        ScheduleDatabase::class.java
    ).build()
    private val dao = db.references()

    @After fun closeDatabase() = db.close()

    @Test fun replaceBook_withCompleteRevision_replacesOnlyTheChosenBook() = runBlocking {
        dao.addBook("Guide", listOf(row("old-index", "Guide", true), row("old-chapter", "Guide")))
        dao.addBook("Other", listOf(row("other", "Other", true)))
        val revision = listOf(row("new-index", "Guide", true), row("new-chapter", "Guide"))

        dao.replaceBook("Guide", revision)

        assertEquals(setOf("new-index", "new-chapter", "other"), dao.observe().first().map { it.id }.toSet())
    }

    @Test fun replaceBook_whenInsertFails_keepsOriginalVersion() = runBlocking {
        dao.addBook("Guide", listOf(row("old-index", "Guide", true), row("old-chapter", "Guide")))
        dao.addBook("Other", listOf(row("duplicate-id", "Other", true)))

        try {
            dao.replaceBook("Guide", listOf(row("new-index", "Guide", true), row("duplicate-id", "Guide")))
            fail("Expected a primary-key collision")
        } catch (_: SQLiteConstraintException) {
            assertEquals(setOf("old-index", "old-chapter", "duplicate-id"), dao.observe().first().map { it.id }.toSet())
        }
    }

    @Test fun removeBook_withStandaloneFiles_keepsStandaloneAndOtherBook() = runBlocking {
        dao.addBook("Guide", listOf(row("index", "Guide", true), row("chapter", "Guide")))
        dao.addBook("Other", listOf(row("other", "Other", true)))
        dao.save(row("standalone", null))

        dao.removeBook("Guide")

        assertEquals(setOf("standalone", "other"), dao.observe().first().map { it.id }.toSet())
    }

    private fun row(id: String, book: String?, index: Boolean = false) =
        ReferenceRow(id, id, "", "Body", 0L, book, index)
}
