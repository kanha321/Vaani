package com.kanhaji.vaani.ui.home.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.vaani.model.DialerTab

@Composable
fun DialerBottomBar(
    selectedTab: DialerTab,
    onSelectTab: (DialerTab) -> Unit
) {
    NavigationBar {
        NavigationBarItem(
            selected = selectedTab == DialerTab.KEYPAD,
            onClick = rememberHapticClick { onSelectTab(DialerTab.KEYPAD) },
            icon = { Icon(Icons.Filled.Dialpad, contentDescription = "Keypad") },
            label = { Text("Keypad") }
        )
        NavigationBarItem(
            selected = selectedTab == DialerTab.RECENTS,
            onClick = rememberHapticClick { onSelectTab(DialerTab.RECENTS) },
            icon = { Icon(Icons.Filled.History, contentDescription = "Recents") },
            label = { Text("Recents") }
        )
        NavigationBarItem(
            selected = selectedTab == DialerTab.CONTACTS,
            onClick = rememberHapticClick { onSelectTab(DialerTab.CONTACTS) },
            icon = { Icon(Icons.Filled.People, contentDescription = "Contacts") },
            label = { Text("Contacts") }
        )
    }
}
