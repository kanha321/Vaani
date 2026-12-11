package com.kanhaji.vaani.ui.incall.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.AudioRoute

@Composable
fun CallActionFab(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FloatingActionButton(
            onClick = onClick,
            shape = CircleShape,
            containerColor = containerColor,
            contentColor = contentColor,
            modifier = Modifier.size(72.dp)
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(30.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun CallToggleControl(
    checked: Boolean,
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val accent = MaterialTheme.colorScheme.primary
        val borderColor = when {
            !enabled -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            checked -> accent
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        }
        OutlinedIconToggleButton(
            checked = checked,
            enabled = enabled,
            onCheckedChange = { onClick() },
            border = BorderStroke(if (checked) 1.5.dp else 1.dp, borderColor),
            colors = IconButtonDefaults.outlinedIconToggleButtonColors(
                containerColor = Color.Transparent,
                checkedContainerColor = Color.Transparent,
                checkedContentColor = accent
            ),
            modifier = Modifier.size(56.dp)
        ) {
            Icon(icon, contentDescription = label)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun audioRouteIcon(route: AudioRoute): ImageVector = when (route) {
    AudioRoute.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
    AudioRoute.BLUETOOTH -> Icons.Filled.BluetoothAudio
    AudioRoute.WIRED_HEADSET -> Icons.Filled.Headset
    AudioRoute.EARPIECE -> Icons.Filled.PhoneInTalk
}

fun audioRouteLabel(route: AudioRoute): String = when (route) {
    AudioRoute.SPEAKER -> "Speaker"
    AudioRoute.BLUETOOTH -> "Bluetooth"
    AudioRoute.WIRED_HEADSET -> "Headset"
    AudioRoute.EARPIECE -> "Earpiece"
}
