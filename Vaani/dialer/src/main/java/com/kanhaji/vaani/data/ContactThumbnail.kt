package com.kanhaji.vaani.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Reads the thumbnail URI supplied by ContactsContract.Contacts.PHOTO_THUMBNAIL_URI. */
internal suspend fun loadContactThumbnail(resolver: ContentResolver, address: String?): Bitmap? {
    val uri = address?.let(Uri::parse) ?: return null
    if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority != ContactsContract.AUTHORITY) return null
    return withContext(Dispatchers.IO) {
        try {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
