package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType
import org.junit.Test

class SmsThreadMergerTest {

    @Test
    fun merge_whenSentPendingMatchesTelephonyRow_deduplicatesPendingCopy() {
        val db = listOf(
            SmsMessageItem("db_10", "+919876543210", "Hey there", 10_500L, SmsMessageType.OUTGOING, SmsDeliveryStatus.SENT)
        )
        val pending = listOf(
            SmsMessageItem("local_1", "9876543210", "Hey there", 10_000L, SmsMessageType.OUTGOING, SmsDeliveryStatus.SENT)
        )

        val merged = SmsThreadMerger.merge(db, pending)

        assertThat(merged.map { it.id }).containsExactly("db_10")
    }

    @Test
    fun merge_failedPendingMessage_isPreservedAndSortedChronologically() {
        val db = listOf(
            SmsMessageItem("db_1", "9876543210", "Hi", 5_000L, SmsMessageType.INCOMING, SmsDeliveryStatus.RECEIVED)
        )
        val pending = listOf(
            SmsMessageItem("local_fail", "9876543210", "Hi", 6_000L, SmsMessageType.OUTGOING, SmsDeliveryStatus.FAILED, errorMessage = "No service")
        )

        val merged = SmsThreadMerger.merge(db, pending)

        assertThat(merged.map { it.id }).containsExactly("db_1", "local_fail").inOrder()
    }
}
