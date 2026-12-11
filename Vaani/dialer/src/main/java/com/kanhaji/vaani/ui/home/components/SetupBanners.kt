package com.kanhaji.vaani.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.ui.components.ExpandableContent
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconBox
import com.kanhaji.vaani.ui.home.DialerHomeUiState

@Composable
fun SetupBanners(
    state: DialerHomeUiState,
    onReturnToCall: () -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        ExpandableContent(visible = state.activeCall != null) {
            state.activeCall?.let {
                Column(modifier = Modifier.padding(bottom = 8.dp)) { ActiveCallReturnBanner(call = it, onClick = onReturnToCall) }
            }
        }
        ExpandableContent(visible = !state.isDefaultDialer) {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                PromptCard(Icons.Outlined.PhoneAndroid, "Set vDialer as Default Phone App", "Required to answer and manage calls.", "Set Default", onRequestDefaultDialer)
            }
        }
        ExpandableContent(visible = state.isDefaultDialer && state.needsRuntimePermissions) {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                PromptCard(Icons.Outlined.Security, "Permissions Needed", "Allow Contacts, Call Log, and Phone access.", "Grant", onRequestPermissions)
            }
        }
        ExpandableContent(visible = state.autoAnswerMissingKey) {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                PromptCard(Icons.Outlined.AutoAwesome, "Auto-Answer Needs API Key", "Add a Gemini API key in Settings.", "Settings", onOpenSettings)
            }
        }
    }
}

@Composable
private fun ActiveCallReturnBanner(call: ActiveCallState, onClick: () -> Unit) {
    val label = call.contactName?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Active call" }
    VaaniOutlinedCard(onClick = onClick, highlighted = true, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VaaniOutlinedIconBox(icon = Icons.Filled.Call, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                Text("Tap to return to call", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PromptCard(icon: ImageVector, title: String, body: String, buttonLabel: String, onClick: () -> Unit) {
    VaaniOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VaaniOutlinedIconBox(icon = icon, contentDescription = null, size = 36.dp, cornerRadius = 10.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            VaaniOutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Text(buttonLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
