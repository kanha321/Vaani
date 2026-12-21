package com.kanhaji.vaani.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.kanhaji.vaani.routes.ContactInstructionContract
import com.kanhaji.vaani.routes.SuiteApp

class ContactInstructionProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor {
        if (callingPackage != SuiteApp.DIALER.packageName) throw SecurityException("Only vDialer can read instructions")
        val key = ContactInstructionContract.key(uri) ?: throw IllegalArgumentException("Invalid instruction URI")
        val column = ContactInstructionContract.COLUMN_TEXT
        require((projection == null || projection.toList() == listOf(column)) &&
            selection == null && selectionArgs == null && sortOrder == null)
        val text = ContactInstructionDatabase.get(requireNotNull(context)).instructions().read(key)
        return MatrixCursor(arrayOf(column), 1).apply {
            if (text != null) addRow(arrayOf(text))
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
}
