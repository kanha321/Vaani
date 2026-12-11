package com.kanhaji.vaani.messages

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony.Sms
import androidx.core.app.NotificationCompat
import com.kanhaji.vaani.data.SmsTransport
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import java.util.concurrent.Executors

class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Sms.Intents.SMS_DELIVER_ACTION || !MessagingRole.held(context)) return
        val messages = Sms.Intents.getMessagesFromIntent(intent)
        val first = messages.firstOrNull() ?: return
        val address = first.originatingAddress ?: return
        val body = messages.joinToString("") { it.messageBody.orEmpty() }
        val subscription = intent.getIntExtra("subscription", -1)
        runAsync {
            val inserted = context.contentResolver.insert(Sms.Inbox.CONTENT_URI, ContentValues().apply {
                put(Sms.ADDRESS, address)
                put(Sms.BODY, body)
                put(Sms.DATE, System.currentTimeMillis())
                put(Sms.DATE_SENT, first.timestampMillis)
                put(Sms.READ, 0)
                put(Sms.SEEN, 0)
                put(Sms.SUBSCRIPTION_ID, subscription)
            })
            if (inserted != null) notifyMessage(context, address, body)
        }
    }
}

class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = resultCode
        runAsync { SmsTransport(context).sent(intent, result) }
    }
}

internal fun BroadcastReceiver.runAsync(action: () -> Unit) {
    val pending = goAsync()
    receiverExecutor.execute {
        try {
            action()
        } catch (error: Exception) {
            android.util.Log.w("vMessages", "Message handler failed", error)
        } finally {
            pending.finish()
        }
    }
}

private val receiverExecutor = Executors.newSingleThreadExecutor()

internal fun notifyMessage(context: Context, address: String, body: String) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val channel = "incoming_messages"
    manager.createNotificationChannel(NotificationChannel(channel, "Incoming messages", NotificationManager.IMPORTANCE_HIGH))
    val id = address.hashCode()
    val open = PendingIntent.getActivity(context, id, SuiteIntents.intent(SuiteRoute(SuiteScreen.THREAD, address)),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    manager.notify(id, NotificationCompat.Builder(context, channel)
        .setSmallIcon(android.R.drawable.sym_action_chat).setContentTitle(address).setContentText(body)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true).setContentIntent(open).build())
}
