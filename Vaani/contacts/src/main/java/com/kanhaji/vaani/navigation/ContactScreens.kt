package com.kanhaji.vaani.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.provider.ContactsContract.Contacts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.core.shell.ui.ScreenScaffold
import com.kanhaji.vaani.design.SlidingActionButton
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.design.rememberScrollVisibilityConnection
import com.kanhaji.core.shell.ui.StandardTopBar
import com.kanhaji.vaani.design.SuiteAppearanceSettings
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.ui.components.VaaniPermissionCard
import com.kanhaji.vaani.ui.contacts.ContactsTab
import com.kanhaji.vaani.ui.contacts.ContactsViewModel
import com.kanhaji.vaani.ui.contacts.detail.ContactDetailScreen
import com.kanhaji.vaani.ui.contacts.edit.ContactEditScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel

@Serializable
data object ContactsHomeScreen : NavScreen {
    @Composable override fun Content() {
        val navigator = LocalNavigator.current
        val viewModel: ContactsViewModel = koinViewModel()
        val listState = rememberLazyListState()
        val fabScroll = rememberScrollVisibilityConnection(listState)
        val permission = rememberContactsReadPermission()
        SuiteScrollScaffold(
            title = "vContacts",
            canExpand = { !listState.canScrollBackward },
            actions = { _ ->
                IconButton(onClick = rememberHapticClick { navigator.navigate(ContactsSettingsScreen) }) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            },
            floatingActionButton = {
                SlidingActionButton(permission.granted && fabScroll.visible, Icons.Outlined.PersonAdd, "Add contact") {
                    navigator.navigate(ContactEditNavScreen())
                }
            }
        ) { padding ->
            ContactsPermission(permissionModifier = Modifier.padding(padding), permission = permission) {
                LaunchedEffect(Unit) { viewModel.refresh() }
                ContactsTab(viewModel, Modifier.nestedScroll(fabScroll), listState, padding)
            }
        }
    }
}

@Serializable
data object ContactsSettingsScreen : NavScreen {
    @Composable override fun Content() {
        val navigator = LocalNavigator.current
        SuiteAppearanceSettings {
            androidx.compose.material3.TextButton(onClick = { navigator.navigate(ContactInstructionsScreen) }) {
                androidx.compose.material3.Text("Vaani instructions")
            }
        }
    }
}

@Serializable
data class ContactDetailNavScreen(val contactId: String) : NavScreen {
    @Composable override fun Content() = ContactsPermission { ContactDetailScreen(contactId) }
}

@Serializable
data class ContactEditNavScreen(val contactId: String? = null, val initialPhone: String? = null) : NavScreen {
    @Composable override fun Content() = ContactEditScreen(contactId, initialPhone)
}

@Serializable
data class ContactLookupScreen(val uri: String, val edit: Boolean) : NavScreen {
    @Composable override fun Content() = ContactsPermission {
        val context = LocalContext.current
        val back = LocalSuiteBack.current
        val id by produceState<String?>(null, uri) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    SuiteIntents.contactUri(uri)?.let { incoming ->
                        val resolver = context.contentResolver
                        val lookup = if (incoming.pathSegments.getOrNull(1) == "lookup") incoming
                            else Contacts.getLookupUri(resolver, incoming)
                        Contacts.lookupContact(resolver, lookup)?.lastPathSegment
                    }
                }.getOrNull().orEmpty()
            }
        }
        when (val resolved = id) {
            null -> SuiteScrollScaffold(title = if (edit) "Edit contact" else "Contact details",
                showBack = true, onBack = back, expandable = false, loading = true) { padding ->
                com.kanhaji.vaani.ui.components.VaaniLoadingScreen("Loading contact", Modifier.padding(padding))
            }
            "" -> ScreenScaffold(topBar = { StandardTopBar("Contact not found", true, back, actions = {}) }) { }
            else -> if (edit) ContactEditScreen(resolved) else ContactDetailScreen(resolved)
        }
    }
}

internal data class ContactsReadPermission(val granted: Boolean, val request: () -> Unit)

@Composable
internal fun rememberContactsReadPermission(): ContactsReadPermission {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    return ContactsReadPermission(granted) { launcher.launch(Manifest.permission.READ_CONTACTS) }
}

@Composable
internal fun ContactsPermission(
    permissionModifier: Modifier = Modifier,
    permission: ContactsReadPermission = rememberContactsReadPermission(),
    content: @Composable () -> Unit
) {
    if (permission.granted) content()
    else VaaniPermissionCard(
        "Contacts permission needed", "Allow vContacts to read your contacts.",
        permission.request, permissionModifier.padding(16.dp)
    )
}
