package com.kanhaji.vaani.messages

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.kanhaji.vaani.data.SmsTransport
import com.kanhaji.vaani.data.MmsTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class RespondViaMessageService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val address = intent?.data?.schemeSpecificPart
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        scope.launch {
            try {
                if (intent?.action == "android.intent.action.RESPOND_VIA_MESSAGE" && !address.isNullOrBlank() &&
                    !text.isNullOrBlank() && MessagingRole.canSend(this@RespondViaMessageService)) {
                    val recipients = address.split(',', ';').map(String::trim).filter(String::isNotBlank)
                    if (intent.data?.scheme in setOf("mms", "mmsto") || recipients.size > 1) {
                        MmsTransport(this@RespondViaMessageService).send(recipients, text, null, null)
                    } else SmsTransport(this@RespondViaMessageService).send(address, text, null)
                }
            } catch (error: Exception) {
                android.util.Log.w("vMessages", "Could not send call reply", error)
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
