package com.kanhaji.vaani.model

enum class SmsMessageType {
    INCOMING,
    OUTGOING
}

enum class SmsDeliveryStatus {
    RECEIVED,
    SENDING,
    SENT,
    FAILED
}

data class SmsMessageItem(
    val id: String,
    val address: String,
    val body: String,
    val timestampMs: Long,
    val type: SmsMessageType,
    val status: SmsDeliveryStatus = SmsDeliveryStatus.RECEIVED,
    val subscriptionId: Int? = null,
    val errorMessage: String? = null,
    val threadId: Long? = null,
    val unread: Boolean = false,
    val recipients: String? = null,
    val downloadPending: Boolean = false,
    val attachments: List<String> = emptyList()
)
