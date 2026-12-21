package com.kanhaji.vaani.ui.scheduling

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun PracticeContactPicker(model: ScheduledCallsViewModel, key: String?, onSelect: (String?) -> Unit) {
    val contacts by model.practiceContacts.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val selected = contacts.firstOrNull { it.lookupKey == key }
    TextButton(onClick = {
        query = ""
        model.refreshPracticeContacts()
        open = true
    }) { Text(selected?.displayName ?: "Choose a practice contact (optional)") }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Practice contact") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Search contacts") }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(contacts.filter { it.phones.isNotEmpty() && it.displayName.contains(query.trim(), true) }, key = { it.id }) {
                        TextButton(onClick = { onSelect(it.lookupKey); open = false }) { Text(it.displayName) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSelect(null); open = false }) { Text("Use general instructions") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}
