package com.kanhaji.vaani.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony.Mms
import android.telephony.SmsManager
import com.google.android.mms.pdu_alt.NotificationInd
import com.google.android.mms.pdu_alt.PduPersister
import com.google.android.mms.pdu_alt.RetrieveConf

internal class IncomingMmsStore(context: Context) {
    private val resolver = context.contentResolver
    private val persister = PduPersister.getPduPersister(context)

    fun record(notification: NotificationInd, subId: Int): PendingMms? {
        val location = location(notification)
        val found = resolver.query(Mms.CONTENT_URI, arrayOf(Mms._ID),
            "${Mms.CONTENT_LOCATION} = ? AND ${Mms.SUBSCRIPTION_ID} = ?",
            arrayOf(location, subId.toString()), null)?.use { it.moveToFirst() } == true
        if (found) return null
        val row = requireNotNull(persister.persist(notification, Mms.Inbox.CONTENT_URI, true, true, null, subId))
        markUnread(row, location)
        return PendingMms(row, location, subId)
    }

    fun find(id: Long): PendingMms {
        val row = ContentUris.withAppendedId(Mms.CONTENT_URI, id)
        val notification = persister.load(row) as? NotificationInd ?: error("Missing MMS notification")
        val subId = resolver.query(row, arrayOf(Mms.SUBSCRIPTION_ID), null, null, null)?.use {
            if (it.moveToFirst()) it.getInt(0) else null
        } ?: SmsManager.getDefaultSmsSubscriptionId()
        return PendingMms(row, location(notification), subId)
    }

    fun save(row: Uri, message: RetrieveConf, subId: Int): String? {
        val notification = persister.load(row) as? NotificationInd ?: return null
        val saved = persister.persist(message, Mms.Inbox.CONTENT_URI, true, true, null, subId) ?: return null
        markUnread(saved, location(notification))
        resolver.delete(row, null, null)
        return message.from?.string
    }

    fun sender(row: Uri): String? = (persister.load(row) as? NotificationInd)?.from?.string

    private fun markUnread(row: Uri, location: String) {
        resolver.update(row, ContentValues().apply {
            put(Mms.CONTENT_LOCATION, location)
            put(Mms.READ, 0)
            put(Mms.SEEN, 0)
        }, null, null)
    }

    private fun location(notification: NotificationInd): String {
        val base = notification.contentLocation.toString(Charsets.ISO_8859_1)
        return if (base.endsWith("=")) base + notification.transactionId.toString(Charsets.ISO_8859_1) else base
    }
}

internal data class PendingMms(val row: Uri, val location: String, val subId: Int)
