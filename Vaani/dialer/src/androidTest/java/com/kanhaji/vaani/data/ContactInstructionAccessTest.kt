package com.kanhaji.vaani.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kanhaji.vaani.routes.ContactInstructionContract
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContactInstructionAccessTest {
    @Test fun query_fromSignedVDialerForUnknownContact_returnsEmptyCursor() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uri = ContactInstructionContract.uri(UUID.randomUUID().toString())

        context.contentResolver.query(uri, arrayOf(ContactInstructionContract.COLUMN_TEXT), null, null, null).use {
            assertNotNull(it)
            assertEquals(0, it?.count)
        }
    }
}
