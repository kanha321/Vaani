package com.kanhaji.vaani.ui.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.toUserMessage
import com.kanhaji.vaani.ui.components.VaaniLoading
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.design.SlidingActionButton
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.design.rememberScrollVisibilityConnection
import com.kanhaji.vaani.data.AndroidSmsRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.InboxConversation
import com.kanhaji.vaani.domain.filterConversations
import com.kanhaji.vaani.messages.MessagingRole
import com.kanhaji.vaani.messages.RolePrompt
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
data object MessageInboxScreen : NavScreen {
    @Composable override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.current
        var ready by remember { mutableStateOf(MessagingRole.canRead(context)) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { ready = MessagingRole.canRead(context) }

        val listState = rememberLazyListState()
        val composeScroll = rememberScrollVisibilityConnection(listState)
        SuiteScrollScaffold(
            title = "vMessages",
            canExpand = { !listState.canScrollBackward },
            actions = { _ ->
                IconButton(onClick = rememberHapticClick { navigator.navigate(MessageSettingsScreen) }) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            },
            floatingActionButton = {
                SlidingActionButton(
                    visible = !ready || composeScroll.visible,
                    icon = Icons.Outlined.AddComment,
                    label = "New message"
                ) {
                    navigator.navigate(MessageComposeScreen())
                }
            }
        ) { padding ->
            if (ready) {
                ConversationList(listState, padding, Modifier.nestedScroll(composeScroll)) {
                    navigator.navigate(MessageThreadScreen(it))
                }
            } else {
                Column(Modifier.padding(padding).padding(16.dp)) {
                    RolePrompt(SuiteRoute(SuiteScreen.INBOX)) { ready = MessagingRole.canRead(context) }
                }
            }
        }
    }
}

@Composable
private fun ConversationList(
    listState: LazyListState,
    padding: PaddingValues,
    modifier: Modifier,
    openThread: (String) -> Unit
) {
    val repository: AndroidSmsRepository = koinInject()
    val contacts: ContactsRepository = koinInject()
    val flow = remember(repository) { repository.observeInbox().trackMessageLoading() }
    val inbox by flow.collectAsStateWithLifecycle(null)
    val contactList by contacts.contacts.collectAsStateWithLifecycle()
    LaunchedEffect(contacts) { contacts.refresh() }
    var query by rememberSaveable { mutableStateOf("") }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    val conversations = remember(inbox, contactList) {
        (inbox as? DialerResult.Success)?.value.orEmpty().map { item ->
            val address = item.recipients ?: item.address
            val title = address.split(',', ';').joinToString(", ") { number ->
                val normalized = number.trim()
                contacts.lookupByNumber(normalized)?.displayName ?: normalized
            }.ifBlank { "Unknown sender" }
            InboxConversation(item, title)
        }
    }
    val visible = remember(conversations, query, unreadOnly) {
        filterConversations(conversations, query, unreadOnly)
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        state = listState,
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 82.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "conversation_search") { InboxSearch(query) { query = it } }
        item(key = "unread_filter") { InboxUnreadFilter(unreadOnly) { unreadOnly = !unreadOnly } }
        if (inbox == null) item(key = "loading_messages") { VaaniLoading("Loading conversations") }
        if (inbox != null && visible.isEmpty()) item {
            val message = when {
                inbox is DialerResult.Failure -> (inbox as DialerResult.Failure).error.toUserMessage()
                query.isNotBlank() -> "No matching conversations"
                unreadOnly -> "No unread conversations"
                else -> "No conversations"
            }
            Text(message, Modifier.padding(vertical = 16.dp))
        }
        items(visible, key = { it.route }) { conversation ->
            ConversationRow(conversation) { openThread(conversation.route) }
        }
    }
}
