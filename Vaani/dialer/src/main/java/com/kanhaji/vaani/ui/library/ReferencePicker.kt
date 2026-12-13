package com.kanhaji.vaani.ui.library

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.ui.components.item.SettingsActionItem
import com.kanhaji.core.ui.components.item.SettingsCardGroup
import com.kanhaji.core.ui.components.item.SettingsSwitchItem
import com.kanhaji.vaani.domain.library.ReferenceLibrary
import com.kanhaji.vaani.domain.library.ReferenceBookChoices

@Composable
internal fun ReferencePicker(
    model: ReferenceLibraryViewModel,
    selected: Set<String>,
    saveForCalls: Boolean = false,
    onSelection: (Set<String>) -> Unit
) {
    val documents by model.documents.collectAsStateWithLifecycle(emptyList())
    val config by model.config.collectAsStateWithLifecycle()
    val choices = remember(documents) { ReferenceBookChoices(documents.map { it.book to it.id }) }
    var pending by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    if (choices.names.isEmpty()) return
    if (!ReferenceLibrary.supports(config.modelId, config.thinkingLevel)) {
        Text("Reference books require Gemini 4 Live with Minimal thinking.")
        return
    }
    val saved = choices.selectedBooks(selected)
    SettingsCardGroup {
        SettingsActionItem(
            "Reference books",
            icon = Icons.Outlined.FolderOpen,
            subtitle = saved.joinToString(", ").ifBlank { "Choose books for Vaani" },
            onClick = { pending = ArrayList(saved) }
        )
    }
    val current = pending ?: return
    AlertDialog(
        onDismissRequest = { pending = null },
        title = { Text("Reference books") },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                if (saveForCalls) item {
                    Text("Saved books are available to Vaani during Practice and live cellular calls.")
                }
                items(choices.names, key = { it }) { book ->
                    SettingsCardGroup {
                        SettingsSwitchItem(book, book in current, icon = Icons.Outlined.MenuBook, onToggle = {
                            pending = ArrayList(if (book in current) current - book else current + book)
                        })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSelection(choices.documentIds(current))
                pending = null
            }) { Text(if (saveForCalls) "Save for calls" else "Done") }
        },
        dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } }
    )
}
