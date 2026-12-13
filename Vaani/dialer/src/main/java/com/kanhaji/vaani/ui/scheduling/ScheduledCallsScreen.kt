package com.kanhaji.vaani.ui.scheduling

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.display.ScreenNavDisplay
import com.kanhaji.core.navigation.navigator.AppNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.domain.scheduling.ScheduleDraftDefaults
import com.kanhaji.vaani.domain.scheduling.ScheduleSimSelection
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel
import java.time.ZoneId

@Serializable
internal data class ScheduledCallsNavScreen(val scheduleId: Long? = null) : NavScreen {
    @Composable
    override fun Content() {
        val rootNavigator = LocalNavigator.current
        val scheduleNavigator = remember(scheduleId) {
            AppNavigator(ScheduleCallsListNavScreen(scheduleId))
        }
        CompositionLocalProvider(
            LocalScheduleRootNavigator provides rootNavigator,
            LocalNavigator provides scheduleNavigator
        ) {
            val onSystemBack = { if (!scheduleNavigator.pop()) rootNavigator.pop() }
            val wizard = scheduleNavigator.currentRoute as? ScheduleWizardNavScreen
            if (wizard == null) {
                ScreenNavDisplay(
                    navigator = scheduleNavigator,
                    modifier = Modifier.fillMaxSize(),
                    onBack = onSystemBack
                )
            } else {
                ScheduleWizardParentShell(wizard, onBack = { scheduleNavigator.pop() }) { modifier ->
                    ScreenNavDisplay(
                        navigator = scheduleNavigator,
                        modifier = modifier,
                        onBack = onSystemBack
                    )
                }
            }
        }
    }
}

@Serializable
internal data class ScheduleCallsListNavScreen(val scheduleId: Long? = null) : NavScreen {
    @Composable override fun Content() = ScheduledCallsScreen(scheduleId)
}

@Composable
internal fun ScheduledCallsScreen(scheduleId: Long?, viewModel: ScheduledCallsViewModel = koinViewModel()) {
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()
    val contactNames by viewModel.contactNames.collectAsStateWithLifecycle()
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val working by viewModel.working.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val rootBack = LocalScheduleRootNavigator.current?.let { root -> { root.pop(); Unit } }
        ?: LocalSuiteBack.current
    var notifications by remember { mutableStateOf(context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    val allowAlarms = {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))
        )
    }
    val allowNotifications = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
    val createSchedule = {
        viewModel.clearFeedback()
        val simId = ScheduleSimSelection.resolve(availability.sims, null) ?: -1
        val draft = ScheduleDraftDefaults.create(System.currentTimeMillis(), ZoneId.systemDefault(), simId)
        navigator.navigate(ScheduleWizardNavScreen(draft))
    }
    val editSchedule: (ScheduledCall) -> Unit = {
        viewModel.clearFeedback()
        navigator.navigate(ScheduleWizardNavScreen.edit(it))
    }
    ScheduledCallsListScreen(
        scheduleId = scheduleId,
        schedules = schedules,
        contactNames = contactNames,
        availability = availability,
        feedback = feedback,
        working = working,
        notifications = notifications,
        viewModel = viewModel,
        onBack = rootBack,
        onCreate = createSchedule,
        onPractice = { navigator.navigate(PracticeCallScreen) },
        onEdit = editSchedule,
        onAllowExactAlarms = allowAlarms,
        onAllowNotifications = allowNotifications
    )
}
