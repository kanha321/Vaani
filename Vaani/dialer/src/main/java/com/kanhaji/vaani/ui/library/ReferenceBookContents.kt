package com.kanhaji.vaani.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kanhaji.core.ui.components.item.SettingsActionItem
import com.kanhaji.core.ui.components.item.SettingsCardGroup
import com.kanhaji.vaani.data.library.ReferenceSummary
import com.kanhaji.vaani.design.SuiteScrollScaffold

@Composable
internal fun ReferenceBookContents(
    title: String,
    files: List<ReferenceSummary>?,
    list: LazyListState,
    expandable: Boolean,
    busy: Boolean,
    status: String?,
    onBack: () -> Unit,
    onOpenFile: (String) -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit
) {
    SuiteScrollScaffold(
        title = title, showBack = true, onBack = onBack,
        expandable = expandable, canExpand = { !list.canScrollBackward }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            state = list,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (busy || files == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            status?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            if (files?.isEmpty() == true) item { Text("This book has no files.") }
            if (!files.isNullOrEmpty()) item(key = "book-actions") {
                SettingsCardGroup {
                    SettingsActionItem("Update book", icon = Icons.Outlined.EditNote,
                        subtitle = "Replace the index and chapters", onClick = onUpdate)
                    SettingsActionItem("Delete book", icon = Icons.Outlined.DeleteOutline, onClick = onDelete)
                }
            }
            referenceFiles("Index", files.orEmpty().filter { it.bookIndex }, onOpenFile)
            referenceFiles("Chapters", files.orEmpty().filterNot { it.bookIndex }, onOpenFile)
        }
    }
}

internal fun LazyListScope.referenceFiles(
    section: String,
    files: List<ReferenceSummary>,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (files.isEmpty()) return
    item(key = "section:$section") {
        Text(
            section,
            modifier.padding(top = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium
        )
    }
    items(files, key = { it.id }) { reference ->
        Box(modifier) {
            SettingsCardGroup {
                SettingsActionItem(
                    reference.title, icon = Icons.Outlined.Description,
                    subtitle = reference.summary.ifBlank { null }, onClick = { onOpenFile(reference.id) }
                )
            }
        }
    }
}
