package com.kanhaji.vaani.routes

import android.content.ContentResolver
import android.net.Uri
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.PhoneLookup

object ContactLookup {
    fun byNumber(resolver: ContentResolver, number: String): Uri? {
        val query = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            resolver.query(query, arrayOf(PhoneLookup._ID, PhoneLookup.LOOKUP_KEY), null, null, null)?.use {
                if (it.moveToFirst()) Contacts.getLookupUri(it.getLong(0), it.getString(1)) else null
            }
        }.getOrNull()
    }
}
