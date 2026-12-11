package com.kanhaji.vaani.data

import android.app.Activity
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import com.kanhaji.vaani.messages.MessagingRole
import com.kanhaji.vaani.messages.SmsSentReceiver

internal class SmsTransport(private val context: Context) {
    private val resolver = context.contentResolver
    private val trackers = context.getSharedPreferences("sms_sends", Context.MODE_PRIVATE)

    fun send(address: String, body: String, subscriptionId: Int?, existing: Uri? = null) {
        check(MessagingRole.canSend(context))
        val base = requireNotNull(context.getSystemService(SmsManager::class.java))
        val manager = subscriptionId?.takeIf { it >= 0 }?.let(base::createForSubscriptionId) ?: base
        val parts = manager.divideMessage(body)
        require(parts.isNotEmpty())
        val values = ContentValues().apply {
            put(Sms.ADDRESS, address)
            put(Sms.BODY, body)
            put(Sms.DATE, System.currentTimeMillis())
            put(Sms.TYPE, Sms.MESSAGE_TYPE_OUTBOX)
            put(Sms.READ, 1)
            put(Sms.SEEN, 1)
            subscriptionId?.let { put(Sms.SUBSCRIPTION_ID, it) }
        }
        val row = if (existing == null) requireNotNull(resolver.insert(Sms.CONTENT_URI, values)) else {
            check(resolver.update(existing, values, "${Sms.TYPE} = ?", arrayOf(Sms.MESSAGE_TYPE_FAILED.toString())) == 1)
            existing
        }
        val generation = java.util.UUID.randomUUID().toString()
        val key = row.toString()
        try {
            check(trackers.edit().putString(key, generation).commit())
            val callbacks = ArrayList(parts.indices.map { index ->
                val callback = Intent(context, SmsSentReceiver::class.java).apply {
                    data = row.buildUpon().fragment("$generation:$index").build()
                    putExtra("parts", parts.size)
                }
                PendingIntent.getBroadcast(context, 0, callback, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
            })
            if (parts.size == 1) manager.sendTextMessage(address, null, body, callbacks.single(), null)
            else manager.sendMultipartTextMessage(address, null, parts, callbacks, null)
        } catch (error: Exception) {
            finish(row, generation, Sms.MESSAGE_TYPE_FAILED, SmsManager.RESULT_ERROR_GENERIC_FAILURE)
            throw error
        }
    }

    fun sent(callback: Intent, result: Int) = synchronized(lock) {
        if (!MessagingRole.held(context)) return@synchronized
        val data = callback.data ?: return@synchronized
        val (generation, part) = data.fragment?.split(':', limit = 2)?.takeIf { it.size == 2 } ?: return@synchronized
        val row = data.buildUpon().fragment(null).build()
        val key = row.toString()
        if (trackers.getString(key, null) != generation) return@synchronized
        if (result != Activity.RESULT_OK) {
            finish(row, generation, Sms.MESSAGE_TYPE_FAILED, result)
            return@synchronized
        }
        val delivered = trackers.getStringSet(generation, emptySet()).orEmpty() + part
        if (delivered.size == callback.getIntExtra("parts", 0)) {
            finish(row, generation, Sms.MESSAGE_TYPE_SENT, 0)
        } else trackers.edit().putStringSet(generation, delivered).commit()
    }

    private fun finish(row: Uri, generation: String, type: Int, errorCode: Int) {
        resolver.update(row, ContentValues().apply {
            put(Sms.TYPE, type)
            put(Sms.ERROR_CODE, errorCode)
        }, "${Sms.TYPE} = ?", arrayOf(Sms.MESSAGE_TYPE_OUTBOX.toString()))
        trackers.edit().remove(row.toString()).remove(generation).commit()
    }

    private companion object { val lock = Any() }
}
