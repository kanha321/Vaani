package com.kanhaji.vaani.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.SmsRepository
import com.kanhaji.vaani.messages.MessagingRole
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class AndroidSmsRepository(
    private val context: Context,
    private val contentResolver: ContentResolver,
    private val dispatchers: AppDispatchers
) : SmsRepository {
    private val transport = SmsTransport(context)
    override val downloadingMms = MmsDownloads.activeIds

    private fun changes() = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        if (MessagingRole.canRead(context)) {
            contentResolver.registerContentObserver(Sms.CONTENT_URI, true, observer)
            contentResolver.registerContentObserver(Mms.CONTENT_URI, true, observer)
        }
        trySend(Unit)
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    override fun observeThread(address: String) = changes().map {
        if (MessagingRole.canRead(context)) SmsQueryHelper.queryThread(contentResolver, address) else emptyList()
    }.flowOn(dispatchers.io)

    fun observeInbox() = changes().map {
        if (MessagingRole.canRead(context)) SmsQueryHelper.queryInbox(contentResolver) else emptyList()
    }.flowOn(dispatchers.io)

    override suspend fun refreshThread(address: String): DialerResult<Unit> = execute {
        val unread = SmsQueryHelper.queryThread(contentResolver, address).filter(SmsMessageItem::unread)
        unread.forEach {
            val id = it.id.substringAfter(':').toLongOrNull() ?: return@forEach
            val table = if (it.id.startsWith("mms:")) Mms.CONTENT_URI else Sms.CONTENT_URI
            contentResolver.update(ContentUris.withAppendedId(table, id), ContentValues().apply {
                put(Sms.READ, 1)
                put(Sms.SEEN, 1)
            }, null, null)
        }
    }

    override suspend fun sendSms(address: String, body: String, subscriptionId: Int?) = execute {
        require(address.isNotBlank() && body.isNotBlank())
        transport.send(address, body, subscriptionId)
    }

    override suspend fun sendMms(address: String, body: String, attachment: String?, subscriptionId: Int?) = execute {
        MmsTransport(context).send(address.split(',').map(String::trim).filter(String::isNotEmpty), body,
            attachment?.let(android.net.Uri::parse), subscriptionId)
    }

    override suspend fun downloadMms(messageId: String) = execute {
        MmsTransport(context).retryDownload(requireNotNull(messageId.substringAfter(':').toLongOrNull()))
    }

    override suspend fun retryFailedSms(messageId: String) = execute {
        if (messageId.startsWith("mms:")) {
            MmsTransport(context).retry(requireNotNull(messageId.substringAfter(':').toLongOrNull()))
            return@execute
        }
        val id = requireNotNull(messageId.toLongOrNull())
        val row = ContentUris.withAppendedId(Sms.CONTENT_URI, id)
        val failed = requireNotNull(SmsQueryHelper.querySms(contentResolver, row).singleOrNull()
            ?.takeIf { it.status == SmsDeliveryStatus.FAILED })
        transport.send(failed.address, failed.body, failed.subscriptionId, row)
    }

    override suspend fun deleteFailedSms(messageId: String) {
        execute {
            if (messageId.startsWith("mms:")) {
                val id = requireNotNull(messageId.substringAfter(':').toLongOrNull())
                contentResolver.delete(ContentUris.withAppendedId(Mms.CONTENT_URI, id),
                    "${Mms.MESSAGE_BOX} = ?", arrayOf(Mms.MESSAGE_BOX_FAILED.toString()))
                return@execute
            }
            val id = requireNotNull(messageId.toLongOrNull())
            contentResolver.delete(ContentUris.withAppendedId(Sms.CONTENT_URI, id),
                "${Sms.TYPE} = ?", arrayOf(Sms.MESSAGE_TYPE_FAILED.toString()))
        }
    }

    private suspend fun execute(action: () -> Unit): DialerResult<Unit> = withContext(dispatchers.io) {
        if (!MessagingRole.canRead(context)) return@withContext DialerResult.Failure(DialerError.MissingPermission)
        try {
            action()
            DialerResult.Success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (_: SecurityException) {
            DialerResult.Failure(DialerError.MissingPermission)
        } catch (_: Exception) {
            DialerResult.Failure(DialerError.PlatformFailure("Messaging operation failed"))
        }
    }
}
