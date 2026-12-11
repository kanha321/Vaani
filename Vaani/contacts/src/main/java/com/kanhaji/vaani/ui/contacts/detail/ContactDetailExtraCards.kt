package com.kanhaji.vaani.ui.contacts.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactExtraInfo
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard

@Composable
fun ContactAboutCard(extraInfo: ContactExtraInfo, onEmailClick: (String) -> Unit) {
    VaaniOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            Text("More info", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            extraInfo.emails.forEachIndexed { idx, email ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                Surface(onClick = rememberHapticClick { onEmailClick(email.value) }, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.Email, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(email.value, style = MaterialTheme.typography.bodyMedium)
                            Text(email.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            extraInfo.note?.let { note ->
                if (extraInfo.emails.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 16.dp))
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

@Composable
fun ContactNumberPickerDialog(
    title: String,
    contact: Contact,
    onSelectNumber: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                contact.phones.forEach { phone ->
                    ListItem(onClick = { onSelectNumber(phone.number) }, supportingContent = { Text(phone.label) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent)) {
                        Text(phone.number)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

internal fun Context.launchSafeIntent(intent: Intent, fallbackMsg: String) {
    if (runCatching { startActivity(intent) }.isFailure) Toast.makeText(this, fallbackMsg, Toast.LENGTH_SHORT).show()
}

internal fun Context.copyPhoneToClipboard(number: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Phone", number))
}
