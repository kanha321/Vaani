package com.kanhaji.vaani.ui.recents.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun CallAttachmentIcons(recordingAvailable: Boolean, transcriptAvailable: Boolean) {
    if (recordingAvailable) {
        Icon(
            imageVector = Icons.Outlined.GraphicEq,
            contentDescription = "Recording available",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp)
        )
    }
    if (transcriptAvailable) {
        Icon(
            imageVector = Icons.Outlined.Description,
            contentDescription = "Transcript available",
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(14.dp)
        )
    }
}
