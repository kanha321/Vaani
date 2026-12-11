package com.kanhaji.vaani.ui.settings.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.kanhaji.core.ui.components.item.SettingsActionItem
import com.kanhaji.core.ui.components.item.SettingsCardGroup
import com.kanhaji.core.ui.components.item.SettingsDivider
import com.kanhaji.core.ui.components.item.SettingsSection
import com.kanhaji.core.ui.components.item.SettingsSwitchItem
import com.kanhaji.vaani.data.SafRecordingStorage
import com.kanhaji.vaani.domain.CallRecordingNaming
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.settings.OpenPersistentDocumentTree

@Composable
fun RecordingSettingsGroup(
    config: GeminiConfig,
    onToggleAutoRecord: (Boolean) -> Unit,
    onSelectRecordingDir: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(OpenPersistentDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (SafRecordingStorage.takeFolderPermission(context, uri, config.recordingDirUri)) {
            onSelectRecordingDir(uri.toString())
        } else {
            Toast.makeText(context, "Could not persist access for this folder", Toast.LENGTH_SHORT).show()
        }
    }

    SettingsSection(
        title = "Call Recording",
        icon = Icons.Outlined.RadioButtonChecked,
        modifier = modifier
    ) {
        SettingsCardGroup {
            SettingsSwitchItem(
                checked = config.autoRecordCalls,
                onToggle = { onToggleAutoRecord(!config.autoRecordCalls) },
                title = "Auto-Record All Calls",
                subtitle = "Save .m4a recordings of both human and Gemini calls",
                icon = Icons.Outlined.RadioButtonChecked
            )
            SettingsDivider()
            SettingsActionItem(
                title = "Recording Folder",
                subtitle = CallRecordingNaming.formatRecordingDirDisplay(config.recordingDirUri),
                icon = Icons.Outlined.FolderOpen,
                onClick = { folderPicker.launch(config.recordingDirUri?.let(Uri::parse)) }
            )
            val customUri = config.recordingDirUri
            var lastCustomUri by remember { mutableStateOf(customUri) }
            if (customUri != null) lastCustomUri = customUri
            ExpandableContent(visible = customUri != null) {
                val activeUri = lastCustomUri ?: return@ExpandableContent
                Column {
                    SettingsDivider()
                    SettingsActionItem(
                        title = "Open Recording Folder",
                        subtitle = "Browse saved .m4a call recordings",
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        onClick = {
                            val intent = SafRecordingStorage.openFolderIntent(activeUri)
                            if (intent == null || runCatching { context.startActivity(intent) }.isFailure) {
                                Toast.makeText(context, "No file browser found for this folder", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsActionItem(
                        title = "Reset to App Private Storage",
                        subtitle = "Save new recordings inside Vaani's private folder",
                        icon = Icons.Outlined.RestartAlt,
                        onClick = {
                            SafRecordingStorage.releaseFolderPermission(context, activeUri)
                            onSelectRecordingDir(null)
                        }
                    )
                }
            }
        }
    }
}
