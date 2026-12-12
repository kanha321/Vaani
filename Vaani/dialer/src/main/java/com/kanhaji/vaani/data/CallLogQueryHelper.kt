package com.kanhaji.vaani.data

import android.content.ContentResolver
import android.provider.CallLog
import android.telephony.PhoneNumberUtils
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry

object CallLogQueryHelper {

    fun queryCallLog(
        contentResolver: ContentResolver,
        contactsRepository: ContactsRepository,
        simProvider: AndroidSimProvider, country: String
    ): List<CallLogEntry> {
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID, CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.MISSED_REASON
        )
        val slots = simProvider.getSimAccounts().associate { it.id to it.slotIndex }
        val list = mutableListOf<CallLogEntry>()
        contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC, ${CallLog.Calls._ID} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(CallLog.Calls._ID)
            val numCol = cursor.getColumnIndex(CallLog.Calls.NUMBER)
            val nameCol = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val typeCol = cursor.getColumnIndex(CallLog.Calls.TYPE)
            val dateCol = cursor.getColumnIndex(CallLog.Calls.DATE)
            val durCol = cursor.getColumnIndex(CallLog.Calls.DURATION)
            val acctCol = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)

            while (cursor.moveToNext()) {
                val visible = cursor.getInt(cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER_PRESENTATION)) == CallLog.Calls.PRESENTATION_ALLOWED
                val number = if (visible) cursor.getString(numCol)?.trim().orEmpty() else ""
                val type = cursor.getInt(typeCol)
                val duration = cursor.getLong(durCol)
                val key = canonical(number, country)
                val contact = contactsRepository.lookupByNumber(number)?.takeIf { number.isNotBlank() && it.phones.any { phone -> canonical(phone.number, country) == key } }
                val cachedName = cursor.getString(nameCol)?.takeIf { it.isNotBlank() }
                list.add(
                    CallLogEntry(
                        id = cursor.getLong(idCol),
                        number = number,
                        displayName = if (visible) contact?.displayName ?: cachedName else "Private or unavailable",
                        numberLabel = contact?.phones?.firstOrNull { canonical(it.number, country) == key }?.label,
                        account = cursor.getString(acctCol).orEmpty(), numberKey = key, contactKey = contact?.lookupKey,
                        outcome = when (type) {
                            CallLog.Calls.MISSED_TYPE -> if ((cursor.getLong(cursor.getColumnIndexOrThrow(CallLog.Calls.MISSED_REASON)) and CallLog.Calls.USER_MISSED_DND_MODE) != 0L) "Missed · Do Not Disturb was on" else "Missed"
                            CallLog.Calls.REJECTED_TYPE -> "Declined"
                            CallLog.Calls.BLOCKED_TYPE -> "Blocked"
                            CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> "Answered elsewhere"
                            CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail"
                            CallLog.Calls.INCOMING_TYPE -> "Connected"
                            else -> if (duration > 0) "Connected" else "Outcome unavailable"
                        },
                        photoUri = contact?.photoUri,
                        direction = mapCallType(cursor.getInt(typeCol)),
                        timestampMs = cursor.getLong(dateCol),
                        durationSeconds = cursor.getLong(durCol),
                        simSlot = slots[cursor.getString(acctCol)] ?: -1
                    )
                )
            }
        }
        return list
    }

    fun canonical(number: String, country: String): String =
        PhoneNumberUtils.formatNumberToE164(number, country)?.takeIf { number.count(Char::isDigit) >= 7 }
            ?: PhoneNumberUtils.stripSeparators(number)

    private fun mapCallType(type: Int): CallDirection = when (type) {
        CallLog.Calls.BLOCKED_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE, CallLog.Calls.VOICEMAIL_TYPE,
        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
        CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
        CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
        CallLog.Calls.REJECTED_TYPE -> CallDirection.REJECTED
        else -> CallDirection.UNKNOWN
    }
}
