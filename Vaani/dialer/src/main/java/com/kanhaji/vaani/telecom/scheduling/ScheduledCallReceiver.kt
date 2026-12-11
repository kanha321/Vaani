package com.kanhaji.vaani.telecom.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.kanhaji.vaani.domain.scheduling.CallScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.koin.core.context.GlobalContext

class ScheduledCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != ACTION_ALARM && action !in recoveryActions) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeout(8_000) {
                    val scheduler = GlobalContext.get().get<CallScheduler>()
                    if (action == ACTION_ALARM) {
                        val parts = intent.data?.pathSegments.orEmpty()
                        val id = parts.getOrNull(0)?.toLongOrNull() ?: return@withTimeout
                        val revision = parts.getOrNull(1)?.toLongOrNull() ?: return@withTimeout
                        scheduler.onAlarm(id, revision)
                    } else {
                        scheduler.reconcile()
                    }
                }
            } catch (_: Exception) {
                Log.w("ScheduledCall", "Unable to reconcile scheduled call")
            } finally {
                pending.finish()
            }
        }
    }

    internal companion object {
        const val ACTION_ALARM = "com.kanhaji.vaani.dialer.SCHEDULED_CALL_ALARM"
        val recoveryActions = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
    }
}
