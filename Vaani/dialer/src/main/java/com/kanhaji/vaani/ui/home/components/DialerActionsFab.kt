package com.kanhaji.vaani.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.design.SlidingActions
import com.kanhaji.vaani.design.SuiteActionButton

@Composable
internal fun DialerActionsFab(visible: Boolean, onOpenAssistant: () -> Unit, onOpenKeypad: () -> Unit) {
    SlidingActions(visible) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SuiteActionButton(Icons.Filled.AutoAwesome, "Vaani Assistant", onOpenAssistant, secondary = true)
            SuiteActionButton(Icons.Filled.Dialpad, "Open keypad", onOpenKeypad)
        }
    }
}
