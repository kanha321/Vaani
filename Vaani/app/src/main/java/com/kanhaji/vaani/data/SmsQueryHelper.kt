package com.kanhaji.vaani.data

import android.app.Activity
import android.content.ContentResolver
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType

internal object SmsQueryHelper {

    private const val MAX_THREAD_MESSAGES = 300

    fun queryThread(resolver: ContentResolver, targetAddress: String): List<SmsMessageItem> {
        if (targetAddress.isBlank()) return emptyList()
        val projection = arrayOf(Sms._ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE, Sms.SUBSCRIPTION_ID)
        val results = mutableListOf<SmsMessageItem>()
        resolver.query(Sms.CONTENT_URI, projection, null, null, "${Sms.DATE} DESC")?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(Sms._ID)
            val addrCol = cursor.getColumnIndexOrThrow(Sms.ADDRESS)
            val bodyCol = cursor.getColumnIndexOrThrow(Sms.BODY)
            val dateCol = cursor.getColumnIndexOrThrow(Sms.DATE)
            val typeCol = cursor.getColumnIndexOrThrow(Sms.TYPE)
            val subCol = cursor.getColumnIndex(Sms.SUBSCRIPTION_ID)
            while (cursor.moveToNext() && results.size < MAX_THREAD_MESSAGES) {
                val rawAddr = cursor.getString(addrCol)?.trim().orEmpty()
                if (rawAddr.isEmpty() || !PhoneNumberUtils.numbersLikelyMatch(rawAddr, targetAddress)) continue
                val smsType = cursor.getInt(typeCol)
                if (smsType == Sms.MESSAGE_TYPE_DRAFT) continue
                val body = cursor.getString(bodyCol) ?: continue
                val subId = if (subCol >= 0) cursor.getInt(subCol).takeIf { it >= 0 } else null
                val (msgType, status) = mapTypeAndStatus(smsType)
                results += SmsMessageItem(
                    id = "db_${cursor.getLong(idCol)}",
                    address = rawAddr,
                    body = body,
                    timestampMs = cursor.getLong(dateCol),
                    type = msgType,
                    status = status,
                    subscriptionId = subId
                )
            }
        }
        return results.asReversed()
    }

    private fun mapTypeAndStatus(smsType: Int): Pair<SmsMessageType, SmsDeliveryStatus> = when (smsType) {
        Sms.MESSAGE_TYPE_INBOX -> SmsMessageType.INCOMING to SmsDeliveryStatus.RECEIVED
        Sms.MESSAGE_TYPE_FAILED -> SmsMessageType.OUTGOING to SmsDeliveryStatus.FAILED
        Sms.MESSAGE_TYPE_OUTBOX, Sms.MESSAGE_TYPE_QUEUED -> SmsMessageType.OUTGOING to SmsDeliveryStatus.SENDING
        else -> SmsMessageType.OUTGOING to SmsDeliveryStatus.SENT
    }

    fun mapSendError(resultCode: Int): String = when (resultCode) {
        Activity.RESULT_OK -> ""
        SmsManager.RESULT_ERROR_RADIO_OFF -> "Mobile radio is off"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "No cellular service"
        SmsManager.RESULT_ERROR_NULL_PDU -> "Invalid message PDU"
        SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "SMS rate limit reached"
        SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> "Short code blocked"
        SmsManager.RESULT_RIL_SMS_SEND_FAIL_RETRY -> "Network send failed"
        else -> "Failed to send SMS (code $resultCode)"
    }
}
