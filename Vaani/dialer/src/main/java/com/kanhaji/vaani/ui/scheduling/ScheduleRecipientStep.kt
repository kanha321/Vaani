package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.assistant.ContactMatcher
import com.kanhaji.vaani.model.ContactPhone
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniLoading

@Composable
internal fun ScheduleRecipientStep(
    query: String,
    selectedName: String?,
    existingNumber: String,
    searchOpen: Boolean,
    suggestions: List<ContactMatcher.Candidate>,
    contactsGranted: Boolean,
    loading: Boolean,
    problem: String?,
    onQueryChange: (String) -> Unit,
    onGrantContacts: () -> Unit,
    onSelect: (String, ContactPhone) -> Unit,
    onChangeRecipient: () -> Unit
) {
    val showExisting = selectedName == null && existingNumber.isNotBlank() && !searchOpen && query.isBlank()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (selectedName != null || showExisting) {
            VaaniOutlinedCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(selectedName ?: "Current recipient", style = MaterialTheme.typography.titleMedium)
                    Text(existingNumber, style = MaterialTheme.typography.bodyMedium)
                    VaaniOutlinedButton(onClick = onChangeRecipient) { Text("Change contact") }
                }
            }
        }
        if (!contactsGranted) {
            VaaniOutlinedCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Allow contacts access to search by name.", style = MaterialTheme.typography.bodyMedium)
                    VaaniOutlinedButton(onClick = onGrantContacts, active = true) { Text("Allow contacts") }
                }
            }
        } else if (selectedName == null && !showExisting) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Who should Vaani call?") },
                placeholder = { Text("Type a contact name") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search)
            )
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (loading) VaaniLoading("Searching contacts")
            else if (query.trim().length >= 2 && suggestions.isEmpty()) {
                Text(
                    "No close matches. Try another spelling.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            suggestions.forEach { candidate ->
                ScheduleContactSuggestion(contact = candidate.contact) { contact, phone ->
                    onSelect(contact.displayName, phone)
                }
            }
        }
    }
}
