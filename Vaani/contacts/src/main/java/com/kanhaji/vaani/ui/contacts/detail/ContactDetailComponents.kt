package com.kanhaji.vaani.ui.contacts.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconBox
import com.kanhaji.vaani.ui.components.VaaniStatusPill

@Composable
fun ContactDetailHeroHeader(
    contact: Contact,
    organization: String?,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onToggleStarred: () -> Unit
) {
    val initial = contact.displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        VaaniOutlinedIconBox(size = 84.dp, cornerRadius = 24.dp) {
            Text(initial, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(14.dp))
        Text(contact.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (contact.isStarred || organization != null) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (contact.isStarred) VaaniStatusPill("Favorite")
                if (organization != null) Text(organization, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DetailActionTile(Icons.Filled.Call, "Call", contact.phones.isNotEmpty(), false, onCall, Modifier.weight(1f))
            DetailActionTile(Icons.AutoMirrored.Outlined.Chat, "Message", contact.phones.isNotEmpty(), false, onMessage, Modifier.weight(1f))
            DetailActionTile(
                icon = if (contact.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                label = if (contact.isStarred) "Starred" else "Favorite",
                enabled = true,
                active = contact.isStarred,
                onClick = onToggleStarred,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DetailActionTile(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    VaaniOutlinedButton(onClick = onClick, enabled = enabled, active = active, contentPadding = PaddingValues(vertical = 10.dp), modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun ContactPhonesCard(
    phones: List<ContactPhone>,
    onCallPhone: (String) -> Unit,
    onMessagePhone: (String) -> Unit,
    onCopyPhone: (String) -> Unit
) {
    VaaniOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            Text("Contact info", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            phones.forEachIndexed { idx, phone ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                Surface(onClick = rememberHapticClick { onCallPhone(phone.number) }, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(phone.number, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(phone.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (phones.size > 1 && idx == 0) VaaniStatusPill("Default")
                            }
                        }
                        IconButton(onClick = rememberHapticClick { onCopyPhone(phone.number) }) { Icon(Icons.Outlined.ContentCopy, "Copy number", modifier = Modifier.size(18.dp)) }
                        IconButton(onClick = rememberHapticClick { onMessagePhone(phone.number) }) { Icon(Icons.AutoMirrored.Outlined.Chat, "Message", modifier = Modifier.size(18.dp)) }
                        IconButton(onClick = rememberHapticClick { onCallPhone(phone.number) }) { Icon(Icons.Filled.Call, "Call", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
                    }
                }
            }
        }
    }
}
