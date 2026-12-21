package com.kanhaji.vaani.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.CancellationSignal
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.Contacts
import android.telephony.PhoneNumberUtils
import androidx.core.content.ContextCompat
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.CellularParty
import com.kanhaji.vaani.domain.ContactCallInstruction
import com.kanhaji.vaani.domain.ContactCallInstructions
import com.kanhaji.vaani.domain.uniqueExactContact
import com.kanhaji.vaani.routes.ContactInstructionContract
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class AndroidContactCallInstructions(
    private val context: Context,
    private val dispatchers: AppDispatchers
) : ContactCallInstructions {
    private val resolver = context.contentResolver

    override suspend fun forParty(party: CellularParty): ContactCallInstruction? = lookup { signal ->
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(party.number))
        val rows = resolver.query(uri, arrayOf(PhoneLookup.LOOKUP_KEY, PhoneLookup.NUMBER), null, null, null, signal)
            ?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val key = cursor.getString(0)?.takeIf(ContactInstructionContract::isValidKey) ?: continue
                        val raw = cursor.getString(1) ?: continue
                        val normalized = raw.takeIf { it.matches(phoneFormat) }
                            ?.let { PhoneNumberUtils.formatNumberToE164(it, party.region) }
                        add(key to normalized)
                    }
                }
            }.orEmpty()
        uniqueExactContact(party.number, rows)?.let { read(it, signal) }
    }

    override suspend fun forContact(key: String): ContactCallInstruction? = lookup { signal ->
        if (!ContactInstructionContract.isValidKey(key)) return@lookup null
        val uri = Uri.withAppendedPath(Contacts.CONTENT_LOOKUP_URI, Uri.encode(key))
        val exists = resolver.query(uri, arrayOf(Contacts.LOOKUP_KEY), null, null, null, signal)
            ?.use { it.moveToFirst() && it.getString(0) == key } == true
        if (exists) read(key, signal) else null
    }

    private fun read(key: String, signal: CancellationSignal): ContactCallInstruction? {
        val text = resolver.query(ContactInstructionContract.uri(key), arrayOf(ContactInstructionContract.COLUMN_TEXT),
            null, null, null, signal)?.use { if (it.moveToFirst()) it.getString(0) else null }
        return text?.takeIf { it.isNotBlank() && it.length <= ContactInstructionContract.MAX_LENGTH }
            ?.let { ContactCallInstruction(key, it) }
    }

    private suspend fun lookup(query: (CancellationSignal) -> ContactCallInstruction?): ContactCallInstruction? =
        withTimeoutOrNull(500) {
            withContext(dispatchers.io) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
                    return@withContext null
                suspendCancellableCoroutine { continuation ->
                    val signal = CancellationSignal()
                    continuation.invokeOnCancellation { signal.cancel() }
                    val result = runCatching { query(signal) }.getOrNull()
                    continuation.resume(result)
                }
            }
        }

    private companion object {
        val phoneFormat = Regex("""\+?[0-9][0-9 ().-]*""")
    }
}
