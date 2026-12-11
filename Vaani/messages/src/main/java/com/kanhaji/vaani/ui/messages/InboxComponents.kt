package com.kanhaji.vaani.ui.messages

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.InboxConversation

@Composable
internal fun InboxSearch(query: String, onQuery: (String) -> Unit) {
    MessageTextField(
        value = query,
        onValueChange = onQuery,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Search conversations") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search")
            }
        },
        singleLine = true
    )
}

@Composable
internal fun InboxUnreadFilter(unreadOnly: Boolean, onUnread: () -> Unit) {
    FilterChip(
        selected = unreadOnly,
        onClick = onUnread,
        label = { Text("Unread") },
        border = null,
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    )
}

@Composable
internal fun ConversationRow(conversation: InboxConversation, onClick: () -> Unit) {
    val item = conversation.latest
    val unread = item.unread
    val colors = MaterialTheme.colorScheme
    val accent = if (unread) colors.primary else colors.onSurfaceVariant
    val initial = conversation.title.firstOrNull(Char::isLetter)?.uppercaseChar()
    val group = item.recipients.orEmpty().any { it == ',' || it == ';' }
    Surface(
        modifier = Modifier.fillMaxWidth().semantics { if (unread) contentDescription = "Unread" },
        color = if (unread) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(20.dp),
        onClick = onClick
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(15.dp),
                color = if (unread) colors.primaryContainer else colors.secondaryContainer,
                contentColor = if (unread) colors.onPrimaryContainer else colors.onSecondaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (group || initial == null) {
                        Icon(if (group) Icons.Outlined.Group else Icons.Outlined.Person, contentDescription = null)
                    } else {
                        Text(initial.toString(), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        conversation.title, Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        DateUtils.getRelativeTimeSpanString(item.timestampMs).toString(),
                        style = MaterialTheme.typography.labelSmall, color = accent,
                        maxLines = 1
                    )
                }
                Text(
                    item.body.ifBlank { if (item.attachments.isEmpty()) "Message" else "Attachment" },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
