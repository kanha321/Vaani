package com.kanhaji.vaani.ui.recents.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.animations.animatedListItem
import com.kanhaji.vaani.domain.KeypadSearchResults
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.keypad.KeypadViewModel
import com.kanhaji.vaani.ui.recents.RecentsUiState
import com.kanhaji.vaani.ui.recents.RecentsViewModel

internal fun LazyListScope.keypadSearchCards(
    matches: KeypadSearchResults,
    state: RecentsUiState,
    recents: RecentsViewModel,
    keypad: KeypadViewModel,
    expandedKey: String?,
    toggle: (String) -> Unit,
    showEmpty: Boolean
) {
    if (showEmpty && matches.calls.isEmpty() && matches.contacts.isEmpty()) item(key = "no_matches") {
        Box(Modifier.animatedListItem(this).fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text("No matching calls or contacts", style = MaterialTheme.typography.bodyLarge)
        }
    }
    items(matches.calls, key = { it.id }) { entry ->
        CallLogEntryRow(
            entry = entry,
            state = state,
            viewModel = recents,
            expanded = expandedKey == entry.expansionKey,
            onToggle = { toggle(entry.expansionKey) },
            onDial = { keypad.placeCall(entry.number) },
            onSelectNumber = { keypad.setNumber(entry.number) },
            modifier = Modifier.animatedListItem(this)
        )
    }
    items(matches.contacts, key = { "contact:${it.contact.id}:${it.phone.number}" }) { match ->
        val number = match.phone.number
        VaaniOutlinedCard(
            onClick = { keypad.setNumber(number) },
            modifier = Modifier.animatedListItem(this).fillMaxWidth()
        ) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                RecentNumberCardHeader(
                    title = match.contact.displayName,
                    number = number,
                    icon = Icons.Outlined.Person,
                    metadata = match.phone.label,
                    onDial = { keypad.placeCall(number) }
                )
            }
        }
    }
}
