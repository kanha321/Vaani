package com.kanhaji.vaani.ui.recents.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconBox

@Composable
internal fun RecentNumberCardHeader(
    title: String,
    number: String,
    icon: ImageVector,
    onDial: () -> Unit,
    count: Int = 1,
    expanded: Boolean? = null,
    leading: (@Composable () -> Unit)? = null,
    iconDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    metadata: String? = null,
    recordingAvailable: Boolean = false,
    transcriptAvailable: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (leading != null) leading() else VaaniOutlinedIconBox(icon = icon, contentDescription = iconDescription, tint = tint, size = 38.dp, iconSize = 19.dp)
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (count > 1) Text("($count)", style = MaterialTheme.typography.labelMedium)
                CallAttachmentIcons(recordingAvailable, transcriptAvailable)
            }
            if (expanded == null && number != title && number.isNotBlank()) {
                Text(number, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!metadata.isNullOrBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (leading != null) Icon(icon, iconDescription, Modifier.size(14.dp), tint = tint)
                    Text(metadata, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (expanded != null) com.kanhaji.vaani.ui.components.AnimatedExpandChevron(expanded, if (expanded) "Collapse details" else "Expand details")
        if (number.isNotBlank()) IconButton(onClick = rememberHapticClick(onDial), enabled = number.isNotBlank()) {
            Icon(
                imageVector = Icons.Filled.Call,
                contentDescription = "Call",
                tint = if (number.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}
