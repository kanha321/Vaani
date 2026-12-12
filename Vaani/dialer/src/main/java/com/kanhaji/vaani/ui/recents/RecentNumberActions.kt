package com.kanhaji.vaani.ui.recents

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.vaani.routes.ContactLookup
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.SavedCallRecording
import com.kanhaji.vaani.model.SavedCallTranscript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun RecentNumberActions(
    entry: CallLogEntry,
    recording: SavedCallRecording?,
    transcript: SavedCallTranscript?
) {
    val number = entry.number
    val context = LocalContext.current
    val shell = LocalShellController.current
    val scope = rememberCoroutineScope()
    val navigator = com.kanhaji.core.navigation.navigator.LocalNavigator.current
    var showInfo by remember(entry.id, entry.timestampMs) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionIcon(Icons.Outlined.Message, "Message") {
            if (!SuiteIntents.open(context, SuiteRoute(SuiteScreen.THREAD, number))) shell.showSnackbar("No messaging app found")
        }
        ActionIcon(if (entry.contactKey == null) Icons.Outlined.PersonAdd else Icons.Outlined.Person, if (entry.contactKey == null) "Add contact" else "View contact") {
            scope.launch {
                val uri = withContext(Dispatchers.IO) { ContactLookup.byNumber(context.contentResolver, number) }
                val route = if (uri == null) SuiteRoute(SuiteScreen.CONTACT_NEW, number)
                    else SuiteRoute(SuiteScreen.CONTACT_VIEW, uri.toString())
                if (!SuiteIntents.open(context, route)) shell.showSnackbar("No contacts app found")
            }
        }
        ActionIcon(Icons.Outlined.History, "Call history") {
            navigator.navigate(CallHistoryScreen(entry.numberKey, entry.contactKey, entry.displayName ?: number))
        }
        ActionIcon(Icons.Outlined.Info, "Call details") { showInfo = true }
    }
    if (showInfo) {
        RecentCallInfoDialog(entry, recording, transcript) { showInfo = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RowScope.ActionIcon(icon: ImageVector, label: String, click: () -> Unit) {
    Box(Modifier.weight(1f)) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(label) } },
            state = rememberTooltipState()
        ) {
            VaaniOutlinedButton(click, Modifier.fillMaxWidth().heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) {
                Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp))
            }
        }
    }
}
