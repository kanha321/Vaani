package com.kanhaji.vaani.ui.scheduling

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.design.SlidingActionButton
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.ui.components.VaaniLoading
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel

@Serializable
internal data class ScheduledCallsNavScreen(val scheduleId: Long? = null) : NavScreen {
    @Composable override fun Content() = ScheduledCallsScreen(scheduleId)
}

@Composable
internal fun ScheduledCallsScreen(scheduleId: Long?, viewModel: ScheduledCallsViewModel = koinViewModel()) {
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val working by viewModel.working.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val context = LocalContext.current
    val back = LocalSuiteBack.current
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var expandedId by rememberSaveable(scheduleId) { mutableStateOf(scheduleId) }
    var notifications by remember { mutableStateOf(context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    SuiteScrollScaffold(
        title = "Scheduled calls",
        showBack = true,
        onBack = back,
        expandedHeight = 144.dp,
        canExpand = { !list.canScrollBackward },
        floatingActionButton = {
            SlidingActionButton(true, Icons.Outlined.Add, "Schedule a call") { creating = true }
        }
    ) { padding ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column {
                    Text("Saved calls dial automatically within their time window.")
                    if (availability.exactAlarms == false) {
                        TextButton(onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))
                            )
                        }) { Text("Allow exact alarms") }
                    }
                    if (Build.VERSION.SDK_INT >= 33 && !notifications) {
                        TextButton(onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Allow reminder notifications")
                        }
                    }
                    feedback?.let { Text(it) }
                }
            }
            if (schedules == null) item { VaaniLoading("Loading schedules") }
            if (schedules?.isEmpty() == true) item { Text("No scheduled calls") }
            items(schedules.orEmpty(), key = { it.id }) { call ->
                ScheduledCallCard(
                    call, viewModel, expandedId == call.id, working,
                    onExpand = { expandedId = if (expandedId == call.id) null else call.id },
                    onEdit = { editId = call.id }
                )
            }
            item { Column(Modifier.padding(bottom = 80.dp)) {} }
        }
    }
    val original = schedules?.firstOrNull { it.id == editId }
    if (creating || original != null) {
        ScheduleEditor(
            original, availability.sims, working, feedback,
            viewModel = viewModel,
            onDismiss = { creating = false; editId = null; viewModel.clearFeedback(); viewModel.stopDryRun() },
            onSave = { draft ->
                viewModel.save(original, draft) { creating = false; editId = null; viewModel.stopDryRun() }
            }
        )
    }
}
