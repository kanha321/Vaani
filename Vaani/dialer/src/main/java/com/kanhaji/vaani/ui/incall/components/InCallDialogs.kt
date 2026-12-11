package com.kanhaji.vaani.ui.incall.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.kanhaji.vaani.model.AudioRoute
import com.kanhaji.vaani.model.SimAccount

@Composable
fun AudioRouteDialog(
    activeRoute: AudioRoute,
    availableRoutes: Set<AudioRoute>,
    onSelect: (AudioRoute) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Audio Output") },
        text = {
            Column {
                availableRoutes.forEach { route ->
                    val label = when (route) {
                        AudioRoute.EARPIECE -> "Phone Earpiece"
                        AudioRoute.SPEAKER -> "Speaker"
                        AudioRoute.BLUETOOTH -> "Bluetooth"
                        AudioRoute.WIRED_HEADSET -> "Wired Headset"
                    }
                    ListItem(
                        selected = route == activeRoute,
                        onClick = { onSelect(route) },
                        trailingContent = {
                            RadioButton(selected = route == activeRoute, onClick = { onSelect(route) })
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                            selectedContainerColor = Color.Transparent
                        )
                    ) {
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun SimSelectDialog(
    sims: List<SimAccount>,
    onSelectSim: (String) -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Select SIM") },
        text = {
            Column {
                sims.forEach { sim ->
                    ListItem(
                        onClick = { onSelectSim(sim.id) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    ) {
                        Text(sim.label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}
