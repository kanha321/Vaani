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

    private var refreshJob: kotlinx.coroutines.Job? = null
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            refreshJob?.cancel()
            refreshJob = scope.launch { kotlinx.coroutines.delay(2000); refresh() }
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
                Log.w("VaaniData", "Failed to query contacts", error)
                DialerResult.Failure(DialerError.PlatformFailure(error.message ?: "Contacts query failed"))
            }
        )
    }

    override fun lookupByNumber(number: String): Contact? = index.lookup(number)

    private fun queryContacts(): List<Contact> {
        val byId = LinkedHashMap<String, MutableContactBuilder>()
        val projection = arrayOf(
            ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.PHOTO_THUMBNAIL_URI, ContactsContract.Contacts.STARRED, ContactsContract.Contacts.LOOKUP_KEY
        )
        contentResolver.query(ContactsContract.Contacts.CONTENT_URI, projection, null, null, null)?.use { rows ->
            while (rows.moveToNext()) {
                val id = rows.getString(0) ?: continue
                byId[id] = MutableContactBuilder(id, rows.getString(1).orEmpty(), rows.getString(2), rows.getInt(3) == 1, rows.getString(4) ?: id)
            }
        }
        val phoneProjection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY, ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER
        )
        contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, phoneProjection, null, null, null)?.use { rows ->
            while (rows.moveToNext()) {
                val builder = byId[rows.getString(0)] ?: continue
                val number = rows.getString(1)?.trim()?.takeIf(String::isNotBlank) ?: continue
                val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                    context.resources, rows.getInt(2), rows.getString(3)
                ).toString()
                builder.addPhone(number, label, rows.getInt(2), rows.getInt(4) != 0, rows.getString(5))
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
        val isStarred: Boolean, val lookupKey: String
    ) {
        private val byNumber = linkedMapOf<String, ContactPhone>()
        private val phones get() = byNumber.values

        fun addPhone(number: String, label: String, type: Int, primary: Boolean, normalized: String?) {
            val key = normalized?.takeIf(String::isNotBlank) ?: PhoneNumberUtils.extractDigits(number).ifEmpty { number }
            if (primary || key !in byNumber) byNumber[key] = ContactPhone(number, label, primary, type)
        }

        fun build(): Contact {
            val name = displayName.ifBlank { phones.firstOrNull()?.number ?: "Unnamed contact" }
            return Contact(id, name, phones.toList(), photoUri, isStarred, lookupKey)
        }
    }
}
