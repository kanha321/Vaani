package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.SmsMessageItem

internal data class InboxConversation(val latest: SmsMessageItem, val title: String) {
    val route: String get() = latest.threadId?.let { "thread:$it" } ?: latest.address
}

internal fun filterConversations(
    conversations: List<InboxConversation>,
    query: String,
    unreadOnly: Boolean
): List<InboxConversation> {
    val text = query.trim()
    val digits = PhoneNumberUtils.extractDigits(text)
    val phoneQuery = digits.isNotEmpty() && text.all { it.isDigit() || it in "+-(). " }
    return conversations.filter { row ->
        val address = row.latest.recipients ?: row.latest.address
        (!unreadOnly || row.latest.unread) && (
            text.isEmpty() ||
                row.title.contains(text, ignoreCase = true) ||
                row.latest.body.contains(text, ignoreCase = true) ||
                address.contains(text, ignoreCase = true) ||
                (phoneQuery && PhoneNumberUtils.extractDigits(address).contains(digits))
            )
    }
}
