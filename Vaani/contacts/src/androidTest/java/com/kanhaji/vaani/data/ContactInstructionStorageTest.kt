package com.kanhaji.vaani.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kanhaji.vaani.routes.ContactInstructionContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContactInstructionStorageTest {
    @Test fun saveReassignAndRemove_forSelectedContact_preservesOtherInstructions() = runBlocking(Dispatchers.IO) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, ContactInstructionDatabase::class.java).build()
        try {
            val dao = database.instructions()
            dao.save(ContactInstructionRow("old", "Speak Hindi"))
            dao.save(ContactInstructionRow("occupied", "Keep it brief"))
            assertEquals(0, dao.reassign("old", "occupied"))
            assertEquals(1, dao.reassign("old", "new"))
            assertNull(dao.read("old"))
            assertEquals("Speak Hindi", dao.read("new"))
            dao.remove("new")
            assertNull(dao.read("new"))
            assertEquals("Keep it brief", dao.read("occupied"))
        } finally {
            database.close()
        }
    }

    @Test fun query_fromPackageOtherThanVDialer_isRejected() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertThrows(SecurityException::class.java) {
            context.contentResolver.query(ContactInstructionContract.uri("test"), null, null, null, null)?.close()
        }
    }
}
