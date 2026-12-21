package com.kanhaji.vaani.ui.contacts.edit

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import com.kanhaji.vaani.ui.components.VaaniLoadingScreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.navigation.ContactDetailNavScreen
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import com.kanhaji.vaani.ui.components.VaaniPermissionCard
import com.kanhaji.vaani.design.LocalSuiteBack
import org.koin.androidx.compose.koinViewModel

@Composable
fun ContactEditScreen(
    contactId: String? = null,
    initialPhone: String? = null,
    viewModel: ContactEditViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val back = LocalSuiteBack.current
    val shell = LocalShellController.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { viewModel.refreshPermission() }

    LaunchedEffect(contactId, initialPhone) { viewModel.initialize(contactId, initialPhone) }
    LaunchedEffect(state.savedContactId) {
        if (state.savedContactId != null) { shell.showSnackbar("Contact saved"); back() }
    }
    LaunchedEffect(state.deleted) {
        if (state.deleted) {
            shell.showSnackbar("Contact deleted")
            back()
            if (navigator.currentRoute is ContactDetailNavScreen) navigator.pop()
        }
    }
    LaunchedEffect(state.errorMessage) { state.errorMessage?.let { shell.showSnackbar(it); viewModel.clearError() } }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) viewModel.refreshPermission() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val listState = rememberLazyListState()
    SuiteScrollScaffold(
        title = if (state.isEditMode) "Edit contact" else "New contact",
        showBack = true,
        loading = state.isLoading,
        onBack = back,
        canExpand = { !listState.canScrollBackward },
        actions = { compact ->
            if (!compact && state.isEditMode && state.hasWritePermission) {
                IconButton(onClick = rememberHapticClick(viewModel::requestDelete), enabled = !state.isSaving) { Icon(Icons.Outlined.DeleteOutline, "Delete contact") }
            }
            if (state.hasWritePermission) {
                IconButton(onClick = rememberHapticClick(viewModel::save), enabled = !state.isSaving && !state.isLoading) { if (state.isSaving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Check, "Save contact") }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().consumeWindowInsets(innerPadding).imePadding()) {
            when {
                !state.hasWritePermission -> VaaniPermissionCard(
                    title = "Contacts Write Permission Needed",
                    description = "Allow Vaani to create, edit, and delete contacts in-app.",
                    onGrant = { permLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) },
                    modifier = Modifier.align(Alignment.Center).padding(innerPadding).padding(16.dp)
                )
                state.isLoading -> VaaniLoadingScreen("Loading contact", Modifier.padding(innerPadding))
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item("identity") {
                        EditIdentityCard(
                            draft = state.draft,
                            onGivenName = { v -> viewModel.updateDraft { it.copy(givenName = v) } },
                            onFamilyName = { v -> viewModel.updateDraft { it.copy(familyName = v) } },
                            onToggleStarred = { viewModel.updateDraft { it.copy(isStarred = !it.isStarred) } }
                        )
                    }
                    item("phones") {
                        EditableListSectionCard("Phone numbers", state.draft.phones, "Add phone", viewModel::addPhone) { phone ->
                            val canRemove = state.draft.phones.size > 1 || phone.number.isNotEmpty()
                            EditableTypedRow(phone.number, { viewModel.updatePhone(phone.localId, it) }, "Phone", phone.type.label, { viewModel.cyclePhoneType(phone.localId) }, if (canRemove) ({ viewModel.removePhone(phone.localId) }) else null, KeyboardType.Phone)
                        }
                    }
                    item("emails") {
                        EditableListSectionCard("Email addresses", state.draft.emails, "Add email", viewModel::addEmail) { email ->
                            EditableTypedRow(email.address, { viewModel.updateEmail(email.localId, it) }, "Email", email.type.label, { viewModel.cycleEmailType(email.localId) }, { viewModel.removeEmail(email.localId) }, KeyboardType.Email)
                        }
                    }
                    item("work") {
                        EditWorkAndNotesCard(
                            draft = state.draft,
                            onCompany = { v -> viewModel.updateDraft { it.copy(company = v) } },
                            onJobTitle = { v -> viewModel.updateDraft { it.copy(jobTitle = v) } },
                            onNote = { v -> viewModel.updateDraft { it.copy(note = v) } }
                        )
                    }
                    item("save_btn") {
                        VaaniOutlinedButton(onClick = viewModel::save, active = true, enabled = !state.isSaving, contentPadding = PaddingValues(vertical = 14.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(if (state.isSaving) "Updating contact…" else "Save Contact", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
    if (state.showDeleteConfirm) DeleteContactDialog(viewModel::confirmDelete, viewModel::dismissDelete)
}
