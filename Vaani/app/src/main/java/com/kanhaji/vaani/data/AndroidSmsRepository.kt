package com.kanhaji.vaani.data

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.domain.SmsRepository
import com.kanhaji.vaani.domain.SmsThreadMerger
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AndroidSmsRepository(
    private val context: Context,
    private val contentResolver: ContentResolver,
    private val dispatchers: AppDispatchers
) : SmsRepository {

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val refreshTick = MutableStateFlow(0L)
    private val localPending = MutableStateFlow<List<SmsMessageItem>>(emptyList())
    private val requestCodeSeq = AtomicInteger(5000)
    @Volatile private var observerRegistered = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { refreshTick.update { it + 1 } }
    }

    override fun observeThread(address: String): Flow<List<SmsMessageItem>> {
        ensureObserver()
        return combine(refreshTick, localPending) { _, pending ->
            val dbRows = if (hasPerm(Manifest.permission.READ_SMS)) runCatching { SmsQueryHelper.queryThread(contentResolver, address) }.getOrDefault(emptyList()) else emptyList()
            SmsThreadMerger.merge(dbRows, pending.filter { PhoneNumberUtils.numbersLikelyMatch(it.address, address) })
        }.flowOn(dispatchers.io)
    }

    override suspend fun refreshThread(address: String): DialerResult<Unit> = withContext(dispatchers.io) {
        if (!hasPerm(Manifest.permission.READ_SMS)) return@withContext DialerResult.Failure(DialerError.MissingPermission)
        ensureObserver()
        refreshTick.update { it + 1 }
        DialerResult.Success(Unit)
    }

    override suspend fun sendSms(address: String, body: String, subscriptionId: Int?): DialerResult<Unit> = withContext(dispatchers.io) {
        val cleanAddr = address.trim()
        val cleanBody = body.trim()
        if (cleanAddr.isEmpty() || cleanBody.isEmpty()) return@withContext DialerResult.Failure(DialerError.PlatformFailure("Empty message"))
        if (!hasPerm(Manifest.permission.SEND_SMS)) return@withContext DialerResult.Failure(DialerError.MissingPermission)
        val baseManager = context.getSystemService(SmsManager::class.java)
            ?: return@withContext DialerResult.Failure(DialerError.PlatformFailure("SMS service unavailable"))
        val smsManager = if (subscriptionId != null && subscriptionId >= 0) baseManager.createForSubscriptionId(subscriptionId) else baseManager

        val localId = "local_${UUID.randomUUID()}"
        localPending.update { it + SmsMessageItem(localId, cleanAddr, cleanBody, System.currentTimeMillis(), SmsMessageType.OUTGOING, SmsDeliveryStatus.SENDING, subscriptionId) }

        return@withContext runCatching {
            val parts = smsManager.divideMessage(cleanBody)
            val sentIntents = registerSendTracker(localId, parts.size)
            if (parts.size <= 1) smsManager.sendTextMessage(cleanAddr, null, cleanBody, sentIntents.first(), null)
            else smsManager.sendMultipartTextMessage(cleanAddr, null, parts, sentIntents, null)
        }.fold(
            onSuccess = { DialerResult.Success(Unit) },
            onFailure = { error ->
                Log.w(VaaniConstants.TAG_DATA, "Failed to dispatch SMS", error)
                val msg = error.message ?: "Failed to send SMS"
                updateLocalStatus(localId, SmsDeliveryStatus.FAILED, msg)
                DialerResult.Failure(DialerError.PlatformFailure(msg))
            }
        )
    }

    override suspend fun retryFailedSms(messageId: String): DialerResult<Unit> {
        val failed = localPending.value.firstOrNull { it.id == messageId && it.status == SmsDeliveryStatus.FAILED }
            ?: return DialerResult.Failure(DialerError.PlatformFailure("Message not found"))
        deleteFailedSms(messageId)
        return sendSms(failed.address, failed.body, failed.subscriptionId)
    }

    override suspend fun deleteFailedSms(messageId: String) {
        localPending.update { list -> list.filterNot { it.id == messageId } }
    }

    private fun registerSendTracker(localId: String, partCount: Int): ArrayList<PendingIntent> {
        val action = "${context.packageName}.SMS_SENT.$localId"
        val remaining = AtomicInteger(partCount)
        var firstError: Int? = null
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (resultCode != Activity.RESULT_OK && firstError == null) firstError = resultCode
                if (remaining.decrementAndGet() <= 0) {
                    runCatching { context.unregisterReceiver(this) }
                    val err = firstError
                    if (err == null) {
                        updateLocalStatus(localId, SmsDeliveryStatus.SENT, null)
                        scope.launch { delay(500); refreshTick.update { it + 1 }; delay(1500); refreshTick.update { it + 1 } }
                    } else updateLocalStatus(localId, SmsDeliveryStatus.FAILED, SmsQueryHelper.mapSendError(err))
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        scope.launch { delay(45_000L); runCatching { context.unregisterReceiver(receiver) } }
        return ArrayList((0 until partCount).map {
            PendingIntent.getBroadcast(context, requestCodeSeq.incrementAndGet(), Intent(action).setPackage(context.packageName), PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE)
        })
    }

    private fun updateLocalStatus(localId: String, status: SmsDeliveryStatus, error: String?) {
        localPending.update { list -> list.map { if (it.id == localId) it.copy(status = status, errorMessage = error) else it } }
    }

    private fun ensureObserver() {
        if (!observerRegistered && hasPerm(Manifest.permission.READ_SMS)) {
            runCatching { contentResolver.registerContentObserver(Sms.CONTENT_URI, true, observer); observerRegistered = true }
        }
    }

    private fun hasPerm(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
