package com.kanhaji.vaani.ui.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.animations.animatedListItem
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.navigation.ContactDetailNavScreen
import com.kanhaji.vaani.navigation.ContactEditNavScreen
import com.kanhaji.vaani.ui.components.VaaniOutlinedIconButton
import com.kanhaji.vaani.ui.contacts.components.ContactRow
import org.koin.androidx.compose.koinViewModel

@Composable
fun ContactsTab(
    viewModel: ContactsViewModel = koinViewModel(),
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                placeholder = { Text("Search contacts") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            VaaniOutlinedIconButton(
                onClick = { navigator.navigate(ContactEditNavScreen()) },
                icon = Icons.Outlined.PersonAdd,
                contentDescription = "New contact",
                size = 52.dp,
                cornerRadius = 14.dp
            )
        }

        if (state.contacts.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No contacts found",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.contacts, key = { it.id }) { contact ->
                    ContactRow(
                        contact = contact,
                        onClick = { navigator.navigate(ContactDetailNavScreen(contact.id)) },
                        modifier = Modifier.animatedListItem(this)
                    )
                }
            }
        }
    }

    state.pendingNumberPickerContact?.let { contact ->
        NumberPickerDialog(
            contact = contact,
            onSelectNumber = viewModel::dialNumber,
            onDismiss = viewModel::dismissNumberPicker
        )
    }
}

@Composable
private fun NumberPickerDialog(
    contact: Contact,
    onSelectNumber: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(contact.displayName) },
        text = {
            Column {
                contact.phones.forEach { phone ->
                    ListItem(
                        onClick = { onSelectNumber(phone.number) },
                        supportingContent = { Text(phone.label) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    ) {
                        Text(phone.number)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
