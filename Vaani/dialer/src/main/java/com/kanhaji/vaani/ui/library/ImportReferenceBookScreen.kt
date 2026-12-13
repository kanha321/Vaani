package com.kanhaji.vaani.ui.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.core.ui.components.item.*
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.domain.library.ReferenceBookSelection
import com.kanhaji.vaani.domain.library.ReferenceLibrary
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton

// File providers may label Markdown differently. ReferenceImport validates the selected files.
private val documentPickerTypes = arrayOf("*/*")

@Composable
internal fun ImportReferenceBookScreen(
    replacing: String?,
    chapters: List<Uri>,
    status: String?,
    busy: Boolean,
    expandable: Boolean,
    onBack: () -> Unit,
    onChapterFiles: (List<Uri>) -> Unit,
    onChapterFolder: (Uri) -> Unit,
    onImport: (String, ReferenceBookSelection<Uri>) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var index by rememberSaveable { mutableStateOf<Uri?>(null) }
    val indexPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) index = uri
    }
    val chapterPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(), onChapterFiles
    )
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onChapterFolder(uri)
    }
    val selection = ReferenceBookSelection(index, chapters)
    val scroll = rememberScrollState()
    val goBack = { if (!busy) onBack() }
    BackHandler(enabled = busy) {}
    SuiteScrollScaffold(
        title = if (replacing == null) "Import book" else "Update book",
        showBack = true,
        onBack = goBack,
        expandable = expandable,
        canExpand = { !scroll.canScrollBackward }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp)) {
            Column(
                Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (replacing != null) {
                    Text(replacing, style = MaterialTheme.typography.titleMedium)
                    Text("Select a new index and the complete set of chapters to replace this book’s files.")
                }
                SettingsSection("Book files", icon = Icons.Outlined.MenuBook) {
                    SettingsCardGroup {
                        SettingsActionItem(
                            "Upload index", icon = Icons.Outlined.Description,
                            subtitle = if (index == null) "Required · Select one .md or .txt file" else "Index selected",
                            onClick = { if (!busy) indexPicker.launch(documentPickerTypes) }
                        )
                        SettingsActionItem(
                            "Upload chapters", icon = Icons.Outlined.FolderOpen,
                            subtitle = when (chapters.size) {
                                0 -> "Required · Select one or more .md or .txt files"
                                1 -> "1 chapter selected"
                                else -> "${chapters.size} chapters selected"
                            },
                            onClick = { if (!busy) chapterPicker.launch(documentPickerTypes) }
                        )
                        SettingsActionItem(
                            "Choose chapter folder", icon = Icons.Outlined.FolderOpen,
                            subtitle = "Use the .md and .txt files directly inside a folder",
                            onClick = { if (!busy) folderPicker.launch(null) }
                        )
                    }
                }
                if (replacing == null) OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(ReferenceLibrary.MAX_BOOK) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    label = { Text("Book name (optional)") },
                    supportingText = { Text("Uses the index title if left blank.") },
                    singleLine = true
                )
                val message = status ?: selection.error?.takeIf { index != null && chapters.isNotEmpty() }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            VaaniOutlinedButton(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                enabled = !busy && selection.error == null,
                onClick = { onImport(name, selection) }
            ) { Text(if (replacing == null) "Add book" else "Update book") }
        }
    }
}
