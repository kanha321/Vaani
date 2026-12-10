package com.kanhaji.vaani.data

import android.content.ContentResolver
import android.provider.CallLog
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry

object CallLogQueryHelper {

    fun queryCallLog(
        contentResolver: ContentResolver,
        contactsRepository: ContactsRepository,
        simProvider: AndroidSimProvider
    ): List<CallLogEntry> {
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID
        )
        val list = mutableListOf<CallLogEntry>()
        contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(CallLog.Calls._ID)
            val numCol = cursor.getColumnIndex(CallLog.Calls.NUMBER)
            val nameCol = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val typeCol = cursor.getColumnIndex(CallLog.Calls.TYPE)
            val dateCol = cursor.getColumnIndex(CallLog.Calls.DATE)
            val durCol = cursor.getColumnIndex(CallLog.Calls.DURATION)
            val acctCol = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)

            while (cursor.moveToNext() && list.size < VaaniConstants.CALL_LOG_QUERY_LIMIT) {
                val number = cursor.getString(numCol)?.trim().orEmpty()
                val contact = if (number.isNotEmpty()) contactsRepository.lookupByNumber(number) else null
                val cachedName = cursor.getString(nameCol)?.takeIf { it.isNotBlank() }
                list.add(
                    CallLogEntry(
                        id = cursor.getLong(idCol),
                        number = number,
                        displayName = contact?.displayName ?: cachedName,
                        photoUri = contact?.photoUri,
                        direction = mapCallType(cursor.getInt(typeCol)),
                        timestampMs = cursor.getLong(dateCol),
                        durationSeconds = cursor.getLong(durCol),
                        simSlot = simProvider.resolveSimSlot(cursor.getString(acctCol))
                    )
                )
            }
        }
        return list
    }

    private fun mapCallType(type: Int): CallDirection = when (type) {
        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
        CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
        CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
        CallLog.Calls.REJECTED_TYPE -> CallDirection.REJECTED
        else -> CallDirection.UNKNOWN
    }
}
