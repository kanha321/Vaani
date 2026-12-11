package com.kanhaji.vaani.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import androidx.core.content.ContextCompat
import com.kanhaji.vaani.model.ContactDraft
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.EditableEmailField
import com.kanhaji.vaani.model.EditablePhoneField

internal object ContactDraftLoader {

    fun load(
        context: Context,
        resolver: ContentResolver,
        contactId: String
    ): DialerResult<ContactDraft> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return DialerResult.Failure(DialerError.MissingPermission)
        }
        val summary = queryContactSummary(resolver, contactId)
            ?: return DialerResult.Failure(DialerError.PlatformFailure("Contact not found"))
        val writableRawId = findPrimaryWritableRawId(resolver, contactId)
        val selection = if (writableRawId != null) "${Data.RAW_CONTACT_ID} = ?" else "${Data.CONTACT_ID} = ?"
        val args = arrayOf(writableRawId?.toString() ?: contactId)
        val parsed = queryDataRows(resolver, selection, args)
        val fallbackDisplay = summary.first.takeIf { parsed.givenName.isBlank() && parsed.familyName.isBlank() }.orEmpty()
        val phones = parsed.phones.ifEmpty {
            if (writableRawId != null) queryDataRows(resolver, "${Data.CONTACT_ID} = ?", arrayOf(contactId)).phones else emptyList()
        }.ifEmpty { listOf(EditablePhoneField("phone_0")) }

        return DialerResult.Success(
            ContactDraft(
                contactId = contactId,
                writableRawContactId = writableRawId,
                givenName = parsed.givenName.ifBlank { fallbackDisplay },
                familyName = parsed.familyName,
                company = parsed.company,
                jobTitle = parsed.jobTitle,
                phones = phones,
                emails = parsed.emails,
                note = parsed.note,
                isStarred = summary.second
            )
        )
    }

    private fun queryContactSummary(resolver: ContentResolver, contactId: String): Pair<String, Boolean>? {
        val projection = arrayOf(Contacts.DISPLAY_NAME_PRIMARY, Contacts.STARRED)
        resolver.query(Contacts.CONTENT_URI, projection, "${Contacts._ID} = ?", arrayOf(contactId), null)?.use { c ->
            if (!c.moveToFirst()) return null
            val name = c.getString(c.getColumnIndexOrThrow(Contacts.DISPLAY_NAME_PRIMARY)).orEmpty()
            val starred = c.getInt(c.getColumnIndexOrThrow(Contacts.STARRED)) == 1
            return name to starred
        }
        return null
    }

    internal fun findPrimaryWritableRawId(resolver: ContentResolver, contactId: String): Long? {
        val projection = arrayOf(RawContacts._ID, RawContacts.RAW_CONTACT_IS_READ_ONLY, RawContacts.ACCOUNT_TYPE)
        var fallbackWritable: Long? = null
        resolver.query(
            RawContacts.CONTENT_URI,
            projection,
            "${RawContacts.CONTACT_ID} = ? AND ${RawContacts.DELETED} = 0",
            arrayOf(contactId),
            null
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(RawContacts._ID)
            val roCol = c.getColumnIndexOrThrow(RawContacts.RAW_CONTACT_IS_READ_ONLY)
            val acctCol = c.getColumnIndexOrThrow(RawContacts.ACCOUNT_TYPE)
            while (c.moveToNext()) {
                if (c.getInt(roCol) == 0) {
                    val id = c.getLong(idCol)
                    val acct = c.getString(acctCol)
                    if (acct == null || acct.contains("google", ignoreCase = true)) return id
                    if (fallbackWritable == null) fallbackWritable = id
                }
            }
        }
        return fallbackWritable
    }

    private data class ParsedData(
        var givenName: String = "",
        var familyName: String = "",
        var company: String = "",
        var jobTitle: String = "",
        var note: String = "",
        val phones: MutableList<EditablePhoneField> = mutableListOf(),
        val emails: MutableList<EditableEmailField> = mutableListOf()
    )

    private fun queryDataRows(resolver: ContentResolver, selection: String, args: Array<String>): ParsedData {
        val out = ParsedData()
        val projection = arrayOf(Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4)
        resolver.query(Data.CONTENT_URI, projection, selection, args, null)?.use { c ->
            val mimeCol = c.getColumnIndexOrThrow(Data.MIMETYPE)
            val d1Col = c.getColumnIndexOrThrow(Data.DATA1)
            val d2Col = c.getColumnIndexOrThrow(Data.DATA2)
            val d3Col = c.getColumnIndexOrThrow(Data.DATA3)
            val d4Col = c.getColumnIndexOrThrow(Data.DATA4)
            while (c.moveToNext()) {
                when (c.getString(mimeCol)) {
                    StructuredName.CONTENT_ITEM_TYPE -> {
                        if (out.givenName.isBlank()) out.givenName = c.getString(d2Col)?.trim().orEmpty()
                        if (out.familyName.isBlank()) out.familyName = c.getString(d3Col)?.trim().orEmpty()
                    }
                    Phone.CONTENT_ITEM_TYPE -> {
                        val num = c.getString(d1Col)?.trim().orEmpty()
                        if (num.isNotEmpty() && out.phones.none { it.number == num }) {
                            out.phones += EditablePhoneField("p_${out.phones.size}", num, ContactBatchOpsBuilder.mapPhoneType(c.getInt(d2Col)))
                        }
                    }
                    Email.CONTENT_ITEM_TYPE -> {
                        val addr = c.getString(d1Col)?.trim().orEmpty()
                        if (addr.isNotEmpty() && out.emails.none { it.address.equals(addr, true) }) {
                            out.emails += EditableEmailField("e_${out.emails.size}", addr, ContactBatchOpsBuilder.mapEmailType(c.getInt(d2Col)))
                        }
                    }
                    Organization.CONTENT_ITEM_TYPE -> {
                        if (out.company.isBlank()) out.company = c.getString(d1Col)?.trim().orEmpty()
                        if (out.jobTitle.isBlank()) out.jobTitle = c.getString(d4Col)?.trim().orEmpty()
                    }
                    Note.CONTENT_ITEM_TYPE -> if (out.note.isBlank()) out.note = c.getString(d1Col)?.trim().orEmpty()
                }
            }
        }
        return out
    }
}
