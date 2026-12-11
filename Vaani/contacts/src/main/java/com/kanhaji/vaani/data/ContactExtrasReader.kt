package com.kanhaji.vaani.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.Data
import androidx.core.content.ContextCompat
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.model.ContactExtraInfo
import com.kanhaji.vaani.model.ContactLabeledValue
import kotlinx.coroutines.withContext

interface ContactExtrasReader {
    suspend fun load(contactId: String): ContactExtraInfo

    object Empty : ContactExtrasReader {
        override suspend fun load(contactId: String): ContactExtraInfo = ContactExtraInfo()
    }
}

class AndroidContactExtrasReader(
    private val context: Context,
    private val contentResolver: ContentResolver,
    private val dispatchers: AppDispatchers
) : ContactExtrasReader {

    override suspend fun load(contactId: String): ContactExtraInfo = withContext(dispatchers.io) {
        val perm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        if (perm != PackageManager.PERMISSION_GRANTED || contactId.isBlank()) return@withContext ContactExtraInfo()

        val emails = mutableListOf<ContactLabeledValue>()
        var org: String? = null
        var note: String? = null
        val projection = arrayOf(Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4)
        val selection = "${Data.CONTACT_ID} = ? AND ${Data.MIMETYPE} IN (?, ?, ?)"
        val args = arrayOf(contactId, Email.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE, Note.CONTENT_ITEM_TYPE)

        runCatching {
            contentResolver.query(Data.CONTENT_URI, projection, selection, args, null)?.use { cursor ->
                val mimeCol = cursor.getColumnIndex(Data.MIMETYPE)
                val d1Col = cursor.getColumnIndex(Data.DATA1)
                val d2Col = cursor.getColumnIndex(Data.DATA2)
                val d3Col = cursor.getColumnIndex(Data.DATA3)
                val d4Col = cursor.getColumnIndex(Data.DATA4)
                while (cursor.moveToNext()) {
                    when (cursor.getString(mimeCol)) {
                        Email.CONTENT_ITEM_TYPE -> {
                            val addr = cursor.getString(d1Col)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                            val label = Email.getTypeLabel(context.resources, cursor.getInt(d2Col), cursor.getString(d3Col)).toString()
                            if (emails.none { it.value.equals(addr, ignoreCase = true) }) emails.add(ContactLabeledValue(addr, label))
                        }
                        Organization.CONTENT_ITEM_TYPE -> if (org == null) {
                            val company = cursor.getString(d1Col)?.trim().orEmpty()
                            val title = cursor.getString(d4Col)?.trim().orEmpty()
                            org = listOf(title, company).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { null }
                        }
                        Note.CONTENT_ITEM_TYPE -> if (note == null) {
                            note = cursor.getString(d1Col)?.trim()?.takeIf { it.isNotEmpty() }
                        }
                    }
                }
            }
        }
        ContactExtraInfo(emails = emails, organization = org, note = note)
    }
}
