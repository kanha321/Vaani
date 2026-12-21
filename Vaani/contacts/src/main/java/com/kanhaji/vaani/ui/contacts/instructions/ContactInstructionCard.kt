package com.kanhaji.vaani.ui.contacts.instructions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.ui.components.item.SettingsActionItem
import com.kanhaji.core.ui.components.item.SettingsCardGroup
import com.kanhaji.core.ui.components.item.SettingsDivider
import com.kanhaji.vaani.routes.ContactInstructionContract
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import org.koin.androidx.compose.koinViewModel

@Composable
internal fun ContactInstructionCard(key: String, model: ContactInstructionsViewModel = koinViewModel()) {
    val rows by model.rows.collectAsStateWithLifecycle()
    val ready by model.directoryReady.collectAsStateWithLifecycle()
    val saving by model.saving.collectAsStateWithLifecycle()
    val feedback by model.feedback.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    var expanded by rememberSaveable(key) { mutableStateOf(false) }
    var draft by rememberSaveable(key) { mutableStateOf<String?>(null) }
    var confirmRemove by rememberSaveable(key) { mutableStateOf(false) }
    val stored = rows?.firstOrNull { it.contactKey == key }?.text
    LaunchedEffect(key, expanded) { if (expanded) model.refresh() }

    com.kanhaji.vaani.design.ReportScreenLoading(expanded && (rows == null || ready == null || saving))
    SettingsCardGroup {
        SettingsActionItem(
            title = "Vaani instructions",
            icon = Icons.Outlined.EditNote,
            subtitle = when {
                rows == null -> null
                stored != null -> "Custom instructions saved"
                else -> "Add call instructions"
            },
            trailingContent = {
                Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse instructions" else "Expand instructions")
            },
            onClick = {
                if (expanded) focus.clearFocus()
                expanded = !expanded
            }
        )
        ExpandableContent(visible = expanded) {
            Column {
                SettingsDivider()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    when {
                        rows == null || ready == null -> ContactInstructionFields(draft.orEmpty(), stored, true, {}, {})
                        ready == false -> Text("Contact access is unavailable.")
                        else -> {
                            val value = draft ?: stored.orEmpty()
                            ContactInstructionFields(value, stored, saving, { draft = it }) {
                                model.save(key, value) { draft = null; focus.clearFocus() }
                            }
                        }
                    }
                    if (stored != null) TextButton(onClick = { confirmRemove = true }, enabled = !saving) {
                        Text("Remove instructions")
                    }
                    feedback?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    if (confirmRemove) AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text("Remove Vaani instructions?") },
        confirmButton = { TextButton(onClick = {
            confirmRemove = false
            model.remove(key) { draft = null; focus.clearFocus() }
        }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } }
    )
}

@Composable
internal fun ContactInstructionFields(
    value: String,
    stored: String?,
    saving: Boolean,
    onChange: (String) -> Unit,
    onSave: () -> Unit
) {
    val tooLong = value.length > ContactInstructionContract.MAX_LENGTH
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(),
        label = { Text("Instructions for calls with this contact") },
        minLines = 4, maxLines = 8, enabled = !saving, isError = tooLong
    )
    VaaniOutlinedButton(
        onClick = onSave,
        modifier = Modifier.padding(top = 8.dp),
        enabled = !saving && value.isNotBlank() && value.trim() != stored && !tooLong
    ) { Text("Save instructions") }
}
