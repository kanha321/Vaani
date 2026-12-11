package com.kanhaji.vaani.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.RawContacts
import android.util.Log
import androidx.core.content.ContextCompat
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.ContactDraftValidator
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.model.ContactDraft
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.withContext

class AndroidContactWriteRepository(
    private val context: Context,
    private val contentResolver: ContentResolver,
    private val contactsRepository: ContactsRepository,
    private val dispatchers: AppDispatchers
) : ContactWriteRepository {

    override suspend fun loadDraft(contactId: String): DialerResult<ContactDraft> = withContext(dispatchers.io) {
        runCatching { ContactDraftLoader.load(context, contentResolver, contactId) }
            .getOrElse { DialerResult.Failure(DialerError.PlatformFailure(it.message ?: "Failed to load contact")) }
    }

    override suspend fun saveDraft(draft: ContactDraft): DialerResult<String> = withContext(dispatchers.io) {
        if (!hasWritePermission()) return@withContext DialerResult.Failure(DialerError.MissingPermission)
        val validated = when (val v = ContactDraftValidator.validate(draft)) {
            is DialerResult.Failure -> return@withContext v
            is DialerResult.Success -> v.value
        }
        runCatching {
            val resolvedRawId = validated.writableRawContactId
                ?: validated.contactId?.let { ContactDraftLoader.findPrimaryWritableRawId(contentResolver, it) }
            val ready = validated.copy(writableRawContactId = resolvedRawId)
            val ops = ContactBatchOpsBuilder.buildSaveOps(ready)
            val results = contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            val savedContactId = ready.contactId ?: results.firstOrNull()?.uri?.let(::resolveContactIdFromRawUri).orEmpty()
            contactsRepository.refresh()
            savedContactId
        }.fold(
            onSuccess = { DialerResult.Success(it) },
            onFailure = {
                Log.w(VaaniConstants.TAG_DATA, "Failed to save contact", it)
                DialerResult.Failure(DialerError.PlatformFailure(it.message ?: "Failed to save contact"))
            }
        )
    }

    override suspend fun setStarred(contactId: String, starred: Boolean): DialerResult<Unit> = withContext(dispatchers.io) {
        if (!hasWritePermission()) return@withContext DialerResult.Failure(DialerError.MissingPermission)
        runCatching {
            val values = ContentValues().apply { put(Contacts.STARRED, if (starred) 1 else 0) }
            contentResolver.update(Contacts.CONTENT_URI, values, "${Contacts._ID} = ?", arrayOf(contactId))
            contactsRepository.refresh()
        }.fold(
            onSuccess = { DialerResult.Success(Unit) },
            onFailure = { DialerResult.Failure(DialerError.PlatformFailure(it.message ?: "Failed to update favorite")) }
        )
    }

    override suspend fun deleteContact(contactId: String): DialerResult<Unit> = withContext(dispatchers.io) {
        if (!hasWritePermission()) return@withContext DialerResult.Failure(DialerError.MissingPermission)
        runCatching {
            val uri = Uri.withAppendedPath(Contacts.CONTENT_URI, contactId)
            val deleted = contentResolver.delete(uri, null, null)
            if (deleted == 0) error("Unable to delete contact")
            contactsRepository.refresh()
        }.fold(
            onSuccess = { DialerResult.Success(Unit) },
            onFailure = { DialerResult.Failure(DialerError.PlatformFailure(it.message ?: "Delete failed")) }
        )
    }

    private fun resolveContactIdFromRawUri(rawUri: Uri): String? {
        val rawId = runCatching { ContentUris.parseId(rawUri) }.getOrNull() ?: return null
        contentResolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.CONTACT_ID),
            "${RawContacts._ID} = ?",
            arrayOf(rawId.toString()),
            null
        )?.use { c ->
            if (c.moveToFirst()) return c.getString(c.getColumnIndexOrThrow(RawContacts.CONTACT_ID))
        }
        return null
    }

    private fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
}
