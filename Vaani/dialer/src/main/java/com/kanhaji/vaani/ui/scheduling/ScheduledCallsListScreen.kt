package com.kanhaji.vaani.ui.scheduling

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.design.SlidingActionButton
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.model.scheduling.CallTaskOrigin
import com.kanhaji.vaani.domain.scheduling.ScheduledVerification
import kotlinx.coroutines.delay
import com.kanhaji.vaani.ui.components.VaaniLoading

@Composable
internal fun ScheduledCallsListScreen(
    scheduleId: Long?,
    schedules: List<ScheduledCall>?,
    contactNames: Map<Long, String>,
    availability: ScheduleAvailability,
    feedback: String?,
    working: Boolean,
    notifications: Boolean,
    viewModel: ScheduledCallsViewModel,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onPractice: () -> Unit,
    onEdit: (ScheduledCall) -> Unit,
    onAllowExactAlarms: () -> Unit,
    onAllowNotifications: () -> Unit
) {
    val list = rememberLazyListState()
    var expandedId by rememberSaveable(scheduleId) { mutableStateOf(scheduleId) }
    val sections = remember(schedules) { groupTasks(schedules.orEmpty()) }
    val linkedPosition = scheduleId?.let { taskListPosition(sections, it) }
    LaunchedEffect(scheduleId, linkedPosition != null) {
        linkedPosition?.let { list.scrollToItem(it) }
    }
    val targetDeadline = schedules.orEmpty().asSequence()
        .filter { it.origin == CallTaskOrigin.IMMEDIATE }.mapNotNull(ScheduledVerification::deadline).minOrNull()
    LaunchedEffect(targetDeadline) {
        if (targetDeadline != null) {
            delay((targetDeadline - System.currentTimeMillis()).coerceAtLeast(0L))
            viewModel.refreshImmediateTasks()
        }
    }
    SuiteScrollScaffold(
        title = "Tasks",
        showBack = true,
        onBack = onBack,
        expandedHeight = 144.dp,
        canExpand = { !list.canScrollBackward },
        floatingActionButton = { SlidingActionButton(true, Icons.Outlined.Add, "Schedule a call", onCreate) }
    ) { padding ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.kanhaji.vaani.ui.components.VaaniOutlinedButton(onClick = onPractice) {
                        androidx.compose.material3.Text("Practice call")
                    }
                    ScheduleAccessCard(
                        needsExactAlarmAccess = availability.exactAlarms == false,
                        needsNotificationAccess = Build.VERSION.SDK_INT >= 33 && !notifications,
                        onAllowExactAlarms = onAllowExactAlarms,
                        onAllowNotifications = onAllowNotifications
                    )
                    ScheduleFeedback(feedback)
                }
            }
            if (schedules == null) item { VaaniLoading("Loading schedules") }
            if (schedules?.isEmpty() == true) item { ScheduleEmptyState(onAdd = onCreate) }
            TaskSection.entries.forEach { section ->
                val tasks = sections[section].orEmpty()
                if (tasks.isNotEmpty()) {
                    item(key = section.name) { ScheduleListHeader(section.title, tasks.size) }
                    items(tasks, key = { it.id }) { call ->
                        ScheduledCallCard(
                            call = call,
                            recipientName = contactNames[call.id],
                            viewModel = viewModel,
                            expanded = expandedId == call.id,
                            working = working,
                            onExpand = { expandedId = if (expandedId == call.id) null else call.id },
                            onEdit = { onEdit(call) }
                        )
                    }
                }
            }
            item { Column(Modifier.padding(bottom = 80.dp)) {} }
        }
    }
}
