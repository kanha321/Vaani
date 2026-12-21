package com.kanhaji.vaani.ui.contacts.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.navigation.ContactEditNavScreen
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import androidx.compose.material3.TextButton
import org.koin.androidx.compose.koinViewModel

@Composable
fun ContactDetailScreen(contactId: String, viewModel: ContactDetailViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val shell = LocalShellController.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(contactId) { viewModel.selectContact(contactId) }
    LaunchedEffect(state.errorMessage) { state.errorMessage?.let { shell.showSnackbar(it); viewModel.clearError() } }
    DisposableEffect(lifecycleOwner, contactId) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.selectContact(contactId) }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val contact = state.contact
    val back = LocalSuiteBack.current
    val openMessage: (String) -> Unit = { number ->
        if (!SuiteIntents.open(context, SuiteRoute(SuiteScreen.THREAD, number))) shell.showSnackbar("No messaging app found")
    }
    val dial: (String) -> Unit = { number ->
        if (!SuiteIntents.open(context, SuiteRoute(SuiteScreen.KEYPAD, number))) shell.showSnackbar("No dialer found")
    }
    val listState = rememberLazyListState()
    SuiteScrollScaffold(
        title = contact?.displayName ?: "Contact details",
        loading = state.isLoading,
        showBack = true,
        onBack = back,
        canExpand = { !listState.canScrollBackward },
        actions = { _ ->
            if (contact != null) {
                IconButton(onClick = rememberHapticClick { navigator.navigate(ContactEditNavScreen(contactId = contact.id)) }) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit contact")
                }
            }
        }
    ) { innerPadding ->
        if (contact == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                if (state.isLoading) com.kanhaji.vaani.ui.components.VaaniLoadingScreen("Loading contact")
                else Text("Contact not found", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 12.dp,
                    bottom = innerPadding.calculateBottomPadding() + 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item("hero") {
                    ContactDetailHeroHeader(
                        contact = contact,
                        organization = state.extraInfo.organization,
                        onCall = {
                            if (contact.phones.size == 1) dial(contact.phones.single().number)
                            else if (contact.phones.size > 1) viewModel.pickNumber(NumberPickerPurpose.CALL)
                        },
                        onMessage = {
                            if (contact.phones.size == 1) openMessage(contact.phones.first().number)
                            else if (contact.phones.size > 1) viewModel.pickNumber(NumberPickerPurpose.MESSAGE)
                        },
                        onToggleStarred = viewModel::toggleStarred
                    )
                }
                if (contact.phones.isNotEmpty()) {
                    item("vaani-instructions") {
                        com.kanhaji.vaani.ui.contacts.instructions.ContactInstructionCard(contact.lookupKey)
                    }
                    item("phones") {
                        ContactPhonesCard(contact.phones, dial, openMessage) { num ->
                            context.copyPhoneToClipboard(num); shell.showSnackbar("Copied $num")
                        }
                    }
                }
                if (state.extraInfo.emails.isNotEmpty() || state.extraInfo.note != null) {
                    item("about") {
                        ContactAboutCard(state.extraInfo) { email ->
                            context.launchSafeIntent(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(email)}")), "No email app found")
                        }
                    }
                }
                if (contact.phones.isNotEmpty()) item("call_history") {
                    TextButton(onClick = {
                        val route = SuiteRoute(SuiteScreen.RECENTS, numbers = contact.phones.map { it.number }.take(32))
                        if (!SuiteIntents.openPreferred(context, route)) {
                            if (SuiteIntents.openSystem(context, route)) shell.showSnackbar("Contact call history is unavailable")
                            else shell.showSnackbar("No dialer found")
                        }
                    }) { Text("Call history") }
                }
            }
        }
    }

    val purpose = state.numberPickerPurpose
    if (purpose != null && contact != null) {
        val title = if (purpose == NumberPickerPurpose.CALL) "Call ${contact.displayName}" else "Message ${contact.displayName}"
        ContactNumberPickerDialog(title, contact, { num ->
            viewModel.dismissNumberPicker()
            if (purpose == NumberPickerPurpose.CALL) dial(num) else openMessage(num)
        }, viewModel::dismissNumberPicker)
    }
}
