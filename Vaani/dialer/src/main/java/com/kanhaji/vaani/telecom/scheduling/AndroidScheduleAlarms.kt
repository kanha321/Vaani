package com.kanhaji.vaani.telecom.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.kanhaji.vaani.domain.scheduling.ScheduleAlarms
import com.kanhaji.vaani.model.scheduling.ScheduledCall

internal class AndroidScheduleAlarms(private val context: Context) : ScheduleAlarms {
    private val alarm = context.getSystemService(AlarmManager::class.java)

    override fun hasAccess() = alarm?.canScheduleExactAlarms() == true

    override fun register(call: ScheduledCall, at: Long): Boolean {
        if (!hasAccess()) return false
        return try {
            val operation = pendingIntent(call, PendingIntent.FLAG_UPDATE_CURRENT) ?: return false
            alarm?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun cancel(call: ScheduledCall) {
        pendingIntent(call, PendingIntent.FLAG_NO_CREATE)?.let {
            alarm?.cancel(it)
            it.cancel()
        }
    }

    private fun pendingIntent(call: ScheduledCall, flags: Int): PendingIntent? =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, ScheduledCallReceiver::class.java).apply {
                action = ScheduledCallReceiver.ACTION_ALARM
                data = Uri.Builder().scheme("vaani-schedule").authority("alarm")
                    .appendPath(call.id.toString()).appendPath(call.revision.toString()).build()
            },
            flags or PendingIntent.FLAG_IMMUTABLE
        )
}
