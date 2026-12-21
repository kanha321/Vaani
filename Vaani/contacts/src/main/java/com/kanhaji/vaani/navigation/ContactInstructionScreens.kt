package com.kanhaji.vaani.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.core.ui.components.item.SettingsActionItem
import com.kanhaji.core.ui.components.item.SettingsCardGroup
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.ui.contacts.instructions.ContactInstructionFields
import com.kanhaji.vaani.ui.contacts.instructions.ContactInstructionsViewModel
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel

@Serializable
internal data object ContactInstructionsScreen : NavScreen {
    @Composable override fun Content() {
        val model: ContactInstructionsViewModel = koinViewModel()
        val navigator = LocalNavigator.current
        val rows by model.rows.collectAsStateWithLifecycle()
        val contacts by model.available.collectAsStateWithLifecycle()
        val ready by model.directoryReady.collectAsStateWithLifecycle()
        val feedback by model.feedback.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { model.refresh() }
        InstructionScaffold("Vaani instructions", rows == null || ready == null) {
            feedback?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (rows != null && ready != null) {
                val names = contacts.associate { it.lookupKey to it.displayName }
                if (rows.orEmpty().isEmpty()) Text("Open a contact to add instructions for Vaani.")
                else SettingsCardGroup {
                    rows.orEmpty().forEach { row ->
                        SettingsActionItem(names[row.contactKey] ?: "Unavailable contact",
                            onClick = { navigator.navigate(ContactInstructionEditor(row.contactKey)) })
                    }
                }
            }
        }
    }
}

@Serializable
internal data class ContactInstructionEditor(val contactKey: String) : NavScreen {
    @Composable override fun Content() {
        val model: ContactInstructionsViewModel = koinViewModel()
        val back = LocalSuiteBack.current
        val rows by model.rows.collectAsStateWithLifecycle()
        val contacts by model.available.collectAsStateWithLifecycle()
        val ready by model.directoryReady.collectAsStateWithLifecycle()
        val saving by model.saving.collectAsStateWithLifecycle()
        val feedback by model.feedback.collectAsStateWithLifecycle()
        var draft by rememberSaveable(contactKey) { mutableStateOf<String?>(null) }
        var confirmRemove by rememberSaveable(contactKey) { mutableStateOf(false) }
        var reassignKey by rememberSaveable(contactKey) { mutableStateOf<String?>(null) }
        LaunchedEffect(contactKey) { model.refresh() }
        val contact = contacts.firstOrNull { it.lookupKey == contactKey && it.phones.isNotEmpty() }
        val stored = rows?.firstOrNull { it.contactKey == contactKey }?.text
        InstructionScaffold(contact?.displayName ?: "Vaani instructions", rows == null || ready == null || saving) {
            when {
                rows == null || ready == null -> Unit
                ready == false -> Text("Contact access is unavailable. Allow access in Android settings to edit or reassign instructions.")
                contact != null -> {
                    val value = draft ?: stored.orEmpty()
                    ContactInstructionFields(value, stored, saving, { draft = it }) { model.save(contactKey, value, back) }
                }
                stored != null -> {
                    Text("This contact is unavailable. Reassign the instruction or remove it.")
                    Text(stored)
                    val assigned = rows.orEmpty().mapTo(mutableSetOf()) { it.contactKey }
                    ReassignContact(contacts.filter { it.lookupKey !in assigned && it.phones.isNotEmpty() }, !saving) {
                        reassignKey = it
                    }
                }
                else -> Text("Contact unavailable")
            }
            if (stored != null) TextButton(onClick = { confirmRemove = true }, enabled = !saving) { Text("Remove instructions") }
            feedback?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        if (confirmRemove) AlertDialog(onDismissRequest = { confirmRemove = false },
            title = { Text("Remove Vaani instructions?") },
            confirmButton = { TextButton(onClick = { confirmRemove = false; model.remove(contactKey, back) }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } })
        reassignKey?.let { key ->
            val target = contacts.firstOrNull { it.lookupKey == key }
            AlertDialog(onDismissRequest = { reassignKey = null }, title = { Text("Reassign Vaani instructions?") },
                text = { Text(target?.displayName.orEmpty()) },
                confirmButton = { TextButton(enabled = target != null, onClick = {
                    reassignKey = null
                    model.reassign(contactKey, key, back)
                }) { Text("Reassign") } },
                dismissButton = { TextButton(onClick = { reassignKey = null }) { Text("Cancel") } })
        }
    }
}

@Composable
private fun ReassignContact(contacts: List<Contact>, enabled: Boolean, onSelect: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Find a contact to reassign") })
    if (query.isNotBlank()) contacts.filter { it.displayName.contains(query.trim(), true) }.take(20).forEach {
        TextButton(enabled = enabled, onClick = { onSelect(it.lookupKey) }) { Text(it.displayName) }
    }
}

@Composable
private fun InstructionScaffold(title: String, loading: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    SuiteScrollScaffold(title = title, loading = loading, showBack = true, onBack = LocalSuiteBack.current, canExpand = { !scroll.canScrollBackward }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
