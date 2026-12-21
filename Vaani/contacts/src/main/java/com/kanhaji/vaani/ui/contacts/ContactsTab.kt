package com.kanhaji.vaani.ui.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.animations.animatedListItem
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.navigation.ContactDetailNavScreen
import com.kanhaji.vaani.ui.contacts.components.ContactRow
import com.kanhaji.vaani.ui.contacts.detail.ContactNumberPickerDialog
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import org.koin.androidx.compose.koinViewModel

@Composable
fun ContactsTab(
    viewModel: ContactsViewModel = koinViewModel(),
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    scaffoldPadding: PaddingValues = PaddingValues()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    com.kanhaji.vaani.design.ReportScreenLoading(state.isLoading)
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val shell = LocalShellController.current
    var pickingFor by remember { mutableStateOf<Contact?>(null) }
    val message: (String) -> Unit = { number ->
        if (!SuiteIntents.open(context, SuiteRoute(SuiteScreen.THREAD, number))) {
            shell.showSnackbar("No messaging app found")
        }
    }

    com.kanhaji.vaani.design.SuitePullRefresh(state.isLoading, scaffoldPadding.calculateTopPadding(), viewModel::refresh) {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(
                top = scaffoldPadding.calculateTopPadding() + 8.dp,
                bottom = scaffoldPadding.calculateBottomPadding() + 82.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "contact_search") {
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
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                )
            }

            state.errorMessage?.let { message -> item(key = "contacts_error") { Text(message, Modifier.padding(16.dp)) } }
            if (!state.isLoading && state.errorMessage == null && state.contacts.isEmpty()) item {
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No contacts found",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(state.contacts, key = { it.id }) { contact ->
                ContactRow(
                    contact = contact,
                    onClick = { navigator.navigate(ContactDetailNavScreen(contact.id)) },
                    onMessage = contact.phones.takeIf { it.isNotEmpty() }?.let { phones ->
                        { if (phones.size == 1) message(phones.single().number) else pickingFor = contact }
                    },
                    modifier = Modifier.animatedListItem(this)
                )
            }
        }
    }

    pickingFor?.let { contact ->
        ContactNumberPickerDialog("Message ${contact.displayName}", contact, { number ->
            pickingFor = null
            message(number)
        }, { pickingFor = null })
    }
}
