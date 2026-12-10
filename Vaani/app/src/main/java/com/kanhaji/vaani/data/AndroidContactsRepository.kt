package com.kanhaji.vaani.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AndroidContactsRepository(
    private val context: Context,
    private val contentResolver: ContentResolver,
    private val dispatchers: AppDispatchers
) : ContactsRepository {

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    override val contacts: StateFlow<List<Contact>> = _contacts.asStateFlow()

    private val index = ContactsIndex()
    @Volatile private var observerRegistered = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            scope.launch { refresh() }
        }
    }

    override suspend fun refresh(): DialerResult<Unit> = withContext(dispatchers.io) {
        if (!hasPermission()) {
            _contacts.value = emptyList()
            return@withContext DialerResult.Failure(DialerError.MissingPermission)
        }
        ensureObserver()
        runCatching {
            val loaded = queryContacts()
            index.rebuild(loaded)
            _contacts.value = loaded
        }.fold(
            onSuccess = { DialerResult.Success(Unit) },
            onFailure = { error ->
                Log.w(VaaniConstants.TAG_DATA, "Failed to query contacts", error)
                DialerResult.Failure(DialerError.PlatformFailure(error.message ?: "Contacts query failed"))
            }
        )
    }

    override fun lookupByNumber(number: String): Contact? = index.lookup(number)

    private fun queryContacts(): List<Contact> {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )
        val byId = LinkedHashMap<String, MutableContactBuilder>()
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val typeCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
            val labelCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)
            val photoCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
            val starredCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.STARRED)
            while (cursor.moveToNext()) {
                val id = cursor.getString(idCol) ?: continue
                val rawNum = cursor.getString(numCol)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: rawNum
                val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                    context.resources,
                    cursor.getInt(typeCol),
                    cursor.getString(labelCol)
                ).toString()
                val builder = byId.getOrPut(id) {
                    MutableContactBuilder(
                        id = id,
                        displayName = name,
                        photoUri = cursor.getString(photoCol),
                        isStarred = cursor.getInt(starredCol) == 1
                    )
                }
                builder.addPhone(rawNum, label)
            }
        }
        return byId.values.map { it.build() }
    }

    private fun ensureObserver() {
        if (!observerRegistered && hasPermission()) {
            runCatching {
                contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
                observerRegistered = true
            }
        }
    }

    private fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    private class MutableContactBuilder(
        val id: String,
        val displayName: String,
        val photoUri: String?,
        val isStarred: Boolean
    ) {
        private val seenDigits = HashSet<String>()
        private val phones = mutableListOf<ContactPhone>()

        fun addPhone(number: String, label: String) {
            val key = PhoneNumberUtils.extractDigits(number).ifEmpty { number }
            if (seenDigits.add(key)) phones.add(ContactPhone(number, label))
        }

        fun build() = Contact(id, displayName, phones.toList(), photoUri, isStarred)
    }
}
