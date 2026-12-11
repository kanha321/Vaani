package com.kanhaji.vaani.data

import android.content.ContentProviderOperation
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import com.kanhaji.vaani.model.ContactDraft
import com.kanhaji.vaani.model.EmailTypeOption
import com.kanhaji.vaani.model.PhoneTypeOption

internal object ContactBatchOpsBuilder {

    fun buildSaveOps(draft: ContactDraft): ArrayList<ContentProviderOperation> {
        val ops = ArrayList<ContentProviderOperation>()
        val rawId = draft.writableRawContactId
        val insertNewRaw = draft.contactId == null || rawId == null

        if (insertNewRaw) {
            ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, null)
                .withValue(RawContacts.ACCOUNT_NAME, null)
                .withValue(RawContacts.STARRED, if (draft.isStarred) 1 else 0)
                .build()
        } else {
            val mimeTypes = arrayOf(
                StructuredName.CONTENT_ITEM_TYPE,
                Phone.CONTENT_ITEM_TYPE,
                Email.CONTENT_ITEM_TYPE,
                Organization.CONTENT_ITEM_TYPE,
                Note.CONTENT_ITEM_TYPE
            )
            val placeholders = mimeTypes.joinToString(",") { "?" }
            ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
                .withSelection("${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} IN ($placeholders)", arrayOf(rawId.toString(), *mimeTypes))
                .build()
        }

        fun ContentProviderOperation.Builder.bindRaw(): ContentProviderOperation.Builder =
            if (insertNewRaw) withValueBackReference(Data.RAW_CONTACT_ID, 0)
            else withValue(Data.RAW_CONTACT_ID, rawId)

        if (draft.givenName.isNotEmpty() || draft.familyName.isNotEmpty()) {
            ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).bindRaw()
                .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.GIVEN_NAME, draft.givenName.ifEmpty { null })
                .withValue(StructuredName.FAMILY_NAME, draft.familyName.ifEmpty { null })
                .build()
        }
        draft.phones.forEach { phone ->
            ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).bindRaw()
                .withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                .withValue(Phone.NUMBER, phone.number)
                .withValue(Phone.TYPE, toAndroidPhoneType(phone.type))
                .build()
        }
        draft.emails.forEach { email ->
            ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).bindRaw()
                .withValue(Data.MIMETYPE, Email.CONTENT_ITEM_TYPE)
                .withValue(Email.ADDRESS, email.address)
                .withValue(Email.TYPE, toAndroidEmailType(email.type))
                .build()
        }
        if (draft.company.isNotEmpty() || draft.jobTitle.isNotEmpty()) {
            ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).bindRaw()
                .withValue(Data.MIMETYPE, Organization.CONTENT_ITEM_TYPE)
                .withValue(Organization.COMPANY, draft.company.ifEmpty { null })
                .withValue(Organization.TITLE, draft.jobTitle.ifEmpty { null })
                .withValue(Organization.TYPE, Organization.TYPE_WORK)
                .build()
        }
        if (draft.note.isNotEmpty()) {
            ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).bindRaw()
                .withValue(Data.MIMETYPE, Note.CONTENT_ITEM_TYPE)
                .withValue(Note.NOTE, draft.note)
                .build()
        }
        if (draft.contactId != null) {
            ops += ContentProviderOperation.newUpdate(Contacts.CONTENT_URI)
                .withSelection("${Contacts._ID} = ?", arrayOf(draft.contactId))
                .withValue(Contacts.STARRED, if (draft.isStarred) 1 else 0)
                .build()
        }
        return ops
    }

    fun mapPhoneType(type: Int): PhoneTypeOption = when (type) {
        Phone.TYPE_HOME -> PhoneTypeOption.HOME
        Phone.TYPE_WORK -> PhoneTypeOption.WORK
        Phone.TYPE_MAIN -> PhoneTypeOption.MAIN
        Phone.TYPE_MOBILE -> PhoneTypeOption.MOBILE
        else -> PhoneTypeOption.OTHER
    }

    private fun toAndroidPhoneType(option: PhoneTypeOption): Int = when (option) {
        PhoneTypeOption.MOBILE -> Phone.TYPE_MOBILE
        PhoneTypeOption.HOME -> Phone.TYPE_HOME
        PhoneTypeOption.WORK -> Phone.TYPE_WORK
        PhoneTypeOption.MAIN -> Phone.TYPE_MAIN
        PhoneTypeOption.OTHER -> Phone.TYPE_OTHER
    }

    fun mapEmailType(type: Int): EmailTypeOption = when (type) {
        Email.TYPE_WORK -> EmailTypeOption.WORK
        Email.TYPE_MOBILE -> EmailTypeOption.MOBILE
        Email.TYPE_HOME -> EmailTypeOption.HOME
        else -> EmailTypeOption.OTHER
    }

    private fun toAndroidEmailType(option: EmailTypeOption): Int = when (option) {
        EmailTypeOption.HOME -> Email.TYPE_HOME
        EmailTypeOption.WORK -> Email.TYPE_WORK
        EmailTypeOption.MOBILE -> Email.TYPE_MOBILE
        EmailTypeOption.OTHER -> Email.TYPE_OTHER
    }
}
