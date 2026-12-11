package com.kanhaji.vaani.data

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.provider.Telephony.Mms
import com.google.android.mms.pdu_alt.PduHeaders
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType

internal object MmsQuery {
    fun read(resolver: ContentResolver, thread: Long?): List<SmsMessageItem> {
        val columns = arrayOf(Mms._ID, Mms.THREAD_ID, Mms.DATE, Mms.MESSAGE_BOX, Mms.READ, Mms.SUBSCRIPTION_ID,
            Mms.MESSAGE_TYPE)
        val selection = thread?.let { "${Mms.THREAD_ID} = ?" }
        val args = thread?.let { arrayOf(it.toString()) }
        return resolver.query(Mms.CONTENT_URI, columns, selection, args, null)?.use { rows ->
            buildList {
                while (rows.moveToNext()) {
                    val id = rows.getLong(0)
                    val box = rows.getInt(3)
                    val messageType = rows.getInt(6)
                    if (messageType !in setOf(PduHeaders.MESSAGE_TYPE_SEND_REQ, PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF,
                            PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND)) continue
                    val incoming = box == Mms.MESSAGE_BOX_INBOX
                    if (box == Mms.MESSAGE_BOX_DRAFTS) continue
                    val address = address(resolver, id, incoming) ?: continue
                    val (text, attachments) = parts(resolver, id)
                    add(SmsMessageItem(
                        id = "mms:$id", address = address,
                        body = text.ifBlank { if (messageType == PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND) "MMS download pending" else "Multimedia message" },
                        timestampMs = rows.getLong(2) * 1000,
                        type = if (incoming) SmsMessageType.INCOMING else SmsMessageType.OUTGOING,
                        status = when (box) {
                            Mms.MESSAGE_BOX_INBOX -> SmsDeliveryStatus.RECEIVED
                            Mms.MESSAGE_BOX_OUTBOX -> SmsDeliveryStatus.SENDING
                            Mms.MESSAGE_BOX_FAILED -> SmsDeliveryStatus.FAILED
                            else -> SmsDeliveryStatus.SENT
                        },
                        subscriptionId = rows.getInt(5).takeIf { it >= 0 },
                        threadId = rows.getLong(1).takeIf { it > 0 },
                        unread = rows.getInt(4) == 0, attachments = attachments,
                        downloadPending = messageType == PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND
                    ))
                }
            }
        }.orEmpty()
    }

    private fun address(resolver: ContentResolver, id: Long, incoming: Boolean): String? {
        val uri = ContentUris.withAppendedId(Mms.CONTENT_URI, id).buildUpon().appendPath("addr").build()
        val type = if (incoming) PduHeaders.FROM else PduHeaders.TO
        return resolver.query(uri, arrayOf("address"), "type = ?", arrayOf(type.toString()), null)?.use {
            buildList {
                while (it.moveToNext()) it.getString(0)?.takeUnless { value -> value == "insert-address-token" }?.let(::add)
            }.joinToString(",").takeIf(String::isNotBlank)
        }
    }

    private fun parts(resolver: ContentResolver, id: Long): Pair<String, List<String>> {
        val uri = ContentUris.withAppendedId(Mms.CONTENT_URI, id).buildUpon().appendPath("part").build()
        val text = mutableListOf<String>()
        val attachments = mutableListOf<String>()
        resolver.query(uri, arrayOf("_id", "ct", "text"), null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val part = Uri.parse("content://mms/part/${cursor.getLong(0)}")
                when (cursor.getString(1)) {
                    "application/smil" -> Unit
                    "text/plain" -> text.add(cursor.getString(2) ?: runCatching {
                        resolver.openInputStream(part)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull().orEmpty())
                    else -> attachments.add(part.toString())
                }
            }
        }
        return text.joinToString("\n") to attachments
    }
}
