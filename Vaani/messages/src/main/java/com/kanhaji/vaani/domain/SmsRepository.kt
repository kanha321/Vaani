package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface SmsRepository {
    val downloadingMms: Flow<Set<String>> get() = flowOf(emptySet())
    fun observeThread(address: String): Flow<List<SmsMessageItem>>
    suspend fun refreshThread(address: String): DialerResult<Unit>
    suspend fun sendSms(address: String, body: String, subscriptionId: Int? = null): DialerResult<Unit>
    suspend fun sendMms(address: String, body: String, attachment: String?, subscriptionId: Int?): DialerResult<Unit> =
        DialerResult.Failure(DialerError.PlatformFailure("MMS unavailable"))
    suspend fun downloadMms(messageId: String): DialerResult<Unit> =
        DialerResult.Failure(DialerError.PlatformFailure("MMS unavailable"))
    suspend fun retryFailedSms(messageId: String): DialerResult<Unit>
    suspend fun deleteFailedSms(messageId: String)

    object NoOp : SmsRepository {
        override fun observeThread(address: String): Flow<List<SmsMessageItem>> = flowOf(emptyList())
        override suspend fun refreshThread(address: String): DialerResult<Unit> = DialerResult.Success(Unit)
        override suspend fun sendSms(address: String, body: String, subscriptionId: Int?): DialerResult<Unit> =
            DialerResult.Failure(DialerError.PlatformFailure("Messaging unavailable"))
        override suspend fun retryFailedSms(messageId: String): DialerResult<Unit> =
            DialerResult.Failure(DialerError.PlatformFailure("Messaging unavailable"))
        override suspend fun deleteFailedSms(messageId: String) = Unit
    }
}

object SmsThreadMerger {
    private const val DEDUP_WINDOW_MS = 90_000L

    fun merge(
        telephonyMessages: List<SmsMessageItem>,
        localPending: List<SmsMessageItem>
    ): List<SmsMessageItem> {
        val dbOutgoing = telephonyMessages.filter { it.type == SmsMessageType.OUTGOING }
        val unmatchedPending = localPending.filter { pending ->
            pending.status == SmsDeliveryStatus.FAILED ||
                dbOutgoing.none { persisted ->
                    persisted.body.trim() == pending.body.trim() &&
                        PhoneNumberUtils.numbersLikelyMatch(persisted.address, pending.address) &&
                        abs(persisted.timestampMs - pending.timestampMs) <= DEDUP_WINDOW_MS
                }
        }
        return (telephonyMessages + unmatchedPending)
            .sortedWith(compareBy<SmsMessageItem> { it.timestampMs }.thenBy { it.id })
    }
}
