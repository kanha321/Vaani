package com.kanhaji.vaani.ui.components

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun VaaniContactMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onMessage: (() -> Unit)?,
    onOpenContact: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (onMessage != null) {
            DropdownMenuItem(
                text = { Text("Message") },
                onClick = {
                    onDismiss()
                    onMessage()
                }
            )
        }
        DropdownMenuItem(
            text = { Text("Open contact") },
            onClick = {
                onDismiss()
                onOpenContact()
            }
        )
    }
}
