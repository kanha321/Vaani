package com.kanhaji.vaani.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.Telephony.Sms
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType

internal object SmsQueryHelper {
    fun queryThread(resolver: ContentResolver, address: String): List<SmsMessageItem> {
        val thread = address.removePrefix("thread:").takeIf { address.startsWith("thread:") }?.toLongOrNull()
        val matches = if (thread != null) allMessages(resolver, thread) else {
            val targets = address.split(',', ';').map(String::trim).filter(String::isNotEmpty)
            val groupRecipients = mutableMapOf<Long, String?>()
            allMessages(resolver).filter { row ->
                val resolved = row.threadId?.let { id ->
                    groupRecipients.getOrPut(id) { ThreadRecipients.forThread(resolver, id) }
                }
                val participants = resolved?.split(',') ?: listOf(row.address)
                participants.size == targets.size &&
                    targets.all { target -> participants.any { PhoneNumberUtils.numbersLikelyMatch(target, it) } }
            }
        }
        val recipients = thread?.let { ThreadRecipients.forThread(resolver, it) }
        return matches.sortedBy { it.timestampMs }.map { it.copy(recipients = recipients) }
    }

    fun queryInbox(resolver: ContentResolver): List<SmsMessageItem> = allMessages(resolver)
        .sortedByDescending { it.timestampMs }
        .groupBy { it.threadId?.toString() ?: it.address }.values
        .map { rows ->
            val last = rows.first()
            last.copy(unread = rows.any(SmsMessageItem::unread), recipients = last.threadId?.let { ThreadRecipients.forThread(resolver, it) })
        }

    private fun allMessages(resolver: ContentResolver, thread: Long? = null) =
        querySms(resolver, thread = thread) + MmsQuery.read(resolver, thread)

    fun querySms(resolver: ContentResolver, uri: Uri = Sms.CONTENT_URI, thread: Long? = null): List<SmsMessageItem> {
        val projection = arrayOf(Sms._ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE, Sms.SUBSCRIPTION_ID,
            Sms.THREAD_ID, Sms.READ, Sms.ERROR_CODE)
        val selection = thread?.let { "${Sms.THREAD_ID} = ?" }
        val args = thread?.let { arrayOf(it.toString()) }
        return resolver.query(uri, projection, selection, args, "${Sms.DATE} DESC")?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val type = cursor.getInt(4)
                    if (type == Sms.MESSAGE_TYPE_DRAFT) continue
                    val address = cursor.getString(1) ?: continue
                    add(SmsMessageItem(
                        id = cursor.getLong(0).toString(), address = address, body = cursor.getString(2).orEmpty(),
                        timestampMs = cursor.getLong(3),
                        type = if (type == Sms.MESSAGE_TYPE_INBOX) SmsMessageType.INCOMING else SmsMessageType.OUTGOING,
                        status = when (type) {
                            Sms.MESSAGE_TYPE_INBOX -> SmsDeliveryStatus.RECEIVED
                            Sms.MESSAGE_TYPE_FAILED -> SmsDeliveryStatus.FAILED
                            Sms.MESSAGE_TYPE_OUTBOX, Sms.MESSAGE_TYPE_QUEUED -> SmsDeliveryStatus.SENDING
                            else -> SmsDeliveryStatus.SENT
                        },
                        subscriptionId = cursor.getInt(5).takeIf { it >= 0 },
                        errorMessage = "SMS send failed (${cursor.getInt(8)})".takeIf { type == Sms.MESSAGE_TYPE_FAILED },
                        threadId = cursor.getLong(6).takeIf { it > 0 },
                        unread = cursor.getInt(7) == 0
                    ))
                }
            }
        }.orEmpty()
    }
}
