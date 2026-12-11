package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType
import org.junit.Test

class InboxConversationsTest {
    private val alice = conversation("Alice", "+1 (202) 555-0123", "On my way", unread = true)
    private val bob = conversation("Bob", "+1 (202) 555-0142", "Meeting tomorrow", unread = false)
    private val inbox = listOf(alice, bob)

    @Test
    fun filterConversations_withNameOrPreview_returnsMatchingConversation() {
        assertThat(filterConversations(inbox, " alice ", false)).containsExactly(alice)
        assertThat(filterConversations(inbox, "Tomorrow", false)).containsExactly(bob)
    }

    @Test
    fun filterConversations_withPhoneDigits_matchesFormattedAddress() {
        assertThat(filterConversations(inbox, "2025550142", false)).containsExactly(bob)
    }

    @Test
    fun filterConversations_withUnreadEnabled_combinesUnreadAndSearch() {
        assertThat(filterConversations(inbox, "", true)).containsExactly(alice)
        assertThat(filterConversations(inbox, "Bob", true)).isEmpty()
    }

    private fun conversation(title: String, address: String, body: String, unread: Boolean) =
        InboxConversation(SmsMessageItem(address, address, body, 0, SmsMessageType.INCOMING, unread = unread), title)
}
