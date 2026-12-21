package com.kanhaji.vaani.routes

import android.net.Uri

object ContactInstructionContract {
    const val AUTHORITY = "com.kanhaji.vaani.contacts.instructions"
    const val COLUMN_TEXT = "instruction"
    const val MAX_LENGTH = 2000

    fun isValidKey(key: String) = key.isNotBlank() && key.length <= 2048 && key.none(Char::isISOControl)

    fun uri(key: String): Uri = Uri.Builder().scheme("content").authority(AUTHORITY)
        .appendPath("v1").appendPath(key).build()

    fun key(uri: Uri): String? {
        val segments = uri.pathSegments
        return segments.getOrNull(1)?.takeIf {
            uri.scheme == "content" && uri.authority == AUTHORITY && segments.size == 2 &&
                segments.first() == "v1" && uri.query == null && uri.fragment == null && isValidKey(it)
        }
    }
}
