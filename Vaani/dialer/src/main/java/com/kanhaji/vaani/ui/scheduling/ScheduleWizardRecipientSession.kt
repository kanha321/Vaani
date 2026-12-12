package com.kanhaji.vaani.ui.scheduling

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.vaani.domain.assistant.ContactMatcher
import com.kanhaji.vaani.model.ContactPhone
import org.koin.androidx.compose.koinViewModel

internal data class ScheduleWizardRecipientSession(
    val number: String,
    val name: String?,
    val query: String,
    val searchOpen: Boolean,
    val suggestions: List<ContactMatcher.Candidate>,
    val granted: Boolean,
    val loading: Boolean,
    val problem: String?,
    val onQueryChange: (String) -> Unit,
    val onGrant: () -> Unit,
    val onSelect: (String, ContactPhone) -> Unit,
    val onChange: () -> Unit
)

@Composable
internal fun rememberScheduleWizardRecipientSession(
    initialNumber: String,
    initialName: String?,
    flowId: String,
    entryId: String
): ScheduleWizardRecipientSession {
    val context = LocalContext.current
    val search: ScheduleRecipientSearchViewModel = koinViewModel()
    val suggestions by search.suggestions.collectAsStateWithLifecycle()
    val loading by search.loading.collectAsStateWithLifecycle()
    val problem by search.problem.collectAsStateWithLifecycle()
    var number by rememberSaveable(flowId, entryId) { mutableStateOf(initialNumber) }
    var name by rememberSaveable(flowId, entryId) { mutableStateOf(initialName) }
    var query by rememberSaveable(flowId, entryId) { mutableStateOf("") }
    var searchOpen by rememberSaveable(flowId, entryId) {
        mutableStateOf(initialNumber.isBlank() && initialName == null)
    }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(granted) { if (granted) search.refreshContacts() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    }
    return ScheduleWizardRecipientSession(
        number, name, query, searchOpen, suggestions, granted, loading, problem,
        onQueryChange = {
            query = it
            searchOpen = true
            name = null
            search.updateQuery(it)
        },
        onGrant = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
        onSelect = { selectedName, phone ->
            name = selectedName
            number = phone.number
            query = ""
            searchOpen = false
            search.updateQuery("")
        },
        onChange = {
            name = null
            query = ""
            searchOpen = true
            search.updateQuery("")
        }
    )
}
