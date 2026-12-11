package com.kanhaji.vaani.data

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.provider.Telephony.Threads

internal object ThreadRecipients {
    private val conversations = Threads.CONTENT_URI.buildUpon().appendQueryParameter("simple", "true").build()
    private val canonicalAddresses = Uri.parse("content://mms-sms/canonical-address")

    fun forThread(resolver: ContentResolver, threadId: Long): String? = runCatching {
        val recipients = resolver.query(
            conversations, arrayOf(Threads.RECIPIENT_IDS), "_id = ?", arrayOf(threadId.toString()), null
        )?.use { rows -> if (rows.moveToFirst()) rows.getString(0) else null } ?: return null
        val ids = recipients.split(' ').mapNotNull(String::toLongOrNull)
        if (ids.isEmpty()) return null
        ids.map { id ->
            resolver.query(ContentUris.withAppendedId(canonicalAddresses, id), arrayOf("address"),
                null, null, null)?.use { rows ->
                if (rows.moveToFirst()) rows.getString(0)?.takeIf(String::isNotBlank) else null
            } ?: return null
        }.joinToString(",")
    }.getOrNull()
}
