package com.kanhaji.vaani.telecom.scheduling

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.kanhaji.vaani.dialer.MainActivity
import com.kanhaji.vaani.domain.scheduling.ScheduleAlerts
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall

internal class ScheduleReminder(private val context: Context) : ScheduleAlerts {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun show(call: ScheduledCall) {
        val service = manager ?: return
        if (!service.areNotificationsEnabled()) return
        service.createNotificationChannel(
            NotificationChannel(CHANNEL, "Tasks", NotificationManager.IMPORTANCE_HIGH)
        )
        val (title, message) = when (call.status) {
            ScheduleStatus.EXPIRED -> "Scheduled call expired" to "Open vDialer to review the schedule."
            ScheduleStatus.WAITING_CALLBACK -> "Task waiting for callback" to "The task remains available if the recipient calls back."
            ScheduleStatus.REVIEW_REQUIRED -> "Scheduled call needs review" to "Open vDialer to check the latest attempt."
            else -> "Scheduled call is due" to "Open vDialer to review and dial."
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN
            data = Uri.Builder().scheme("vaani-schedule").authority("open").appendPath(call.id.toString()).build()
        }
        val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        service.notify(call.id.toString(), ID, notice)
    }

    override fun clear(id: Long) { manager?.cancel(id.toString(), ID) }

    companion object {
        const val ACTION_OPEN = "com.kanhaji.vaani.dialer.OPEN_SCHEDULE"
        private const val CHANNEL = "scheduled_call_reminders_v1"
        private const val ID = 1
    }
}
