package com.kanhaji.vaani.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.core.ui.components.item.*
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.domain.library.ReferenceDocument
import com.kanhaji.vaani.domain.library.ReferenceLibrary
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton

@Composable
internal fun ReferenceEditorWithRemoval(
    document: ReferenceDocument,
    books: List<String>,
    status: String?,
    busy: Boolean,
    expandable: Boolean,
    model: ReferenceLibraryViewModel,
    onBack: () -> Unit
) {
    var confirmingRemoval by rememberSaveable(document.id) { mutableStateOf(false) }
    ReferenceEditor(
        document, books, status, busy, expandable, onBack,
        onSave = { title, summary, book, bookIndex -> model.save(title, summary, book, bookIndex, onBack) },
        onRemove = { confirmingRemoval = true }
    )
    if (confirmingRemoval) {
        AlertDialog(
            onDismissRequest = { confirmingRemoval = false },
            title = { Text("Remove ${document.title}?") },
            confirmButton = {
                TextButton(onClick = { model.remove(document.id, onBack); confirmingRemoval = false }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmingRemoval = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ReferenceEditor(
    document: ReferenceDocument,
    books: List<String>,
    status: String?,
    busy: Boolean,
    expandable: Boolean,
    onBack: () -> Unit,
    onSave: (String, String, String, Boolean) -> Unit,
    onRemove: () -> Unit
) {
    var title by rememberSaveable(document.id) { mutableStateOf(document.title) }
    var summary by rememberSaveable(document.id) { mutableStateOf(document.summary) }
    var book by rememberSaveable(document.id) { mutableStateOf(document.book.orEmpty()) }
    var bookIndex by rememberSaveable(document.id) { mutableStateOf(document.bookIndex) }
    val scroll = key(document.id) { rememberScrollState() }
    BackHandler(enabled = busy) {}
    SuiteScrollScaffold(title = "Edit reference", showBack = true,
        onBack = { if (!busy) onBack() }, expandable = expandable, loading = busy,
        canExpand = { !scroll.canScrollBackward }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SettingsSection("Details", icon = Icons.Outlined.EditNote) {
                    SettingsCardGroup {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            BookNameField(book, books) { book = it }
                            SettingsSwitchItem("Book index", bookIndex, icon = Icons.Outlined.List,
                                subtitle = "Use this file as the guide to the book’s chapters",
                                onToggle = { bookIndex = !bookIndex })
                            OutlinedTextField(title, { title = it.take(ReferenceLibrary.MAX_TITLE) },
                                Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
                            OutlinedTextField(summary, { summary = it.take(ReferenceLibrary.MAX_SUMMARY) },
                                Modifier.fillMaxWidth(), label = { Text("Summary") })
                        }
                    }
                }
                SettingsSection("File contents", icon = Icons.Outlined.Description) {
                    SettingsCardGroup {
                        Text(document.body, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                SettingsCardGroup {
                    SettingsActionItem("Remove reference", icon = Icons.Outlined.DeleteOutline,
                        onClick = { if (!busy) onRemove() })
                }
                status?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            VaaniOutlinedButton(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                enabled = !busy && title.isNotBlank() && (title != document.title || summary != document.summary || book.trim() != document.book.orEmpty() || bookIndex != document.bookIndex),
                onClick = { onSave(title, summary, books.firstOrNull { it.equals(book.trim(), ignoreCase = true) } ?: book, bookIndex) }
            ) { Text("Save changes") }
        }
    }
}
