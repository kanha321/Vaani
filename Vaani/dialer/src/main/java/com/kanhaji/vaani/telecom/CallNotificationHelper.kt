package com.kanhaji.vaani.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.kanhaji.vaani.dialer.R
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AudioRoute
import com.kanhaji.vaani.ui.incall.InCallActivity

class CallNotificationHelper(
    private val context: Context,
    private val token: ByteArray
) {

    companion object {
        const val ACTION_ANSWER = "com.kanhaji.vaani.action.ANSWER"
        const val ACTION_DECLINE = "com.kanhaji.vaani.action.DECLINE"
        const val ACTION_TOGGLE_MUTE = "com.kanhaji.vaani.action.TOGGLE_MUTE"
        const val ACTION_TOGGLE_SPEAKER = "com.kanhaji.vaani.action.TOGGLE_SPEAKER"
        const val EXTRA_TOKEN = "extra_token"
    }

    fun ensureChannels() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val incoming = NotificationChannel(
            VaaniConstants.CHANNEL_INCOMING_CALLS,
            "Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
        }
        val ongoing = NotificationChannel(
            VaaniConstants.CHANNEL_ONGOING_CALLS,
            "Ongoing Calls",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannels(listOf(incoming, ongoing))
    }

    fun buildNotification(state: ActiveCallState): Notification {
        ensureChannels()
        val isRinging = state.phase == ActiveCallPhase.RINGING
        val channelId = if (isRinging) VaaniConstants.CHANNEL_INCOMING_CALLS else VaaniConstants.CHANNEL_ONGOING_CALLS
        val callerLabel = state.contactName?.takeIf { it.isNotBlank() }
            ?: state.number.ifBlank { "Unknown" }

        val fullScreenIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, InCallActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val person = Person.Builder().setName(callerLabel).setImportant(true).build()
        val declinePi = actionPendingIntent(1, ACTION_DECLINE)
        val answerPi = actionPendingIntent(2, ACTION_ANSWER)
        val mutePi = actionPendingIntent(3, ACTION_TOGGLE_MUTE)
        val speakerPi = actionPendingIntent(4, ACTION_TOGGLE_SPEAKER)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_call_notif)
            .setContentTitle(callerLabel)
            .setContentText(subtitleForPhase(state.phase, state.simLabel))
            .setPriority(if (isRinging) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(fullScreenIntent, true)
            .setContentIntent(fullScreenIntent)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setStyle(
                if (isRinging) {
                    NotificationCompat.CallStyle.forIncomingCall(person, declinePi, answerPi)
                } else {
                    NotificationCompat.CallStyle.forOngoingCall(person, declinePi)
                }
            )

        val connectedAt = state.connectTimeMs
        if (!isRinging && connectedAt != null && connectedAt > 0L) {
            builder.setWhen(connectedAt)
                .setShowWhen(true)
                .setUsesChronometer(true)
        } else {
            builder.setShowWhen(false)
        }

        if (!isRinging) {
            builder.addAction(
                0,
                if (state.isMuted) "Unmute" else "Mute",
                mutePi
            )
            builder.addAction(
                0,
                if (state.activeRoute == AudioRoute.SPEAKER) "Earpiece" else "Speaker",
                speakerPi
            )
        }
        return builder.build()
    }

    private fun subtitleForPhase(phase: ActiveCallPhase, simLabel: String?): String {
        val status = when (phase) {
            ActiveCallPhase.SELECT_SIM -> "Choose SIM"
            ActiveCallPhase.DIALING -> "Dialing..."
            ActiveCallPhase.RINGING -> "Incoming call"
            ActiveCallPhase.ACTIVE -> "Ongoing call"
            ActiveCallPhase.HOLDING -> "On hold"
            ActiveCallPhase.DISCONNECTING -> "Disconnecting..."
            ActiveCallPhase.DISCONNECTED -> "Call ended"
        }
        return if (simLabel.isNullOrBlank()) status else "$status · $simLabel"
    }

    private fun actionPendingIntent(requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, VaaniInCallService::class.java).apply {
            this.action = action
            putExtra(EXTRA_TOKEN, token)
        }
        return PendingIntent.getService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
