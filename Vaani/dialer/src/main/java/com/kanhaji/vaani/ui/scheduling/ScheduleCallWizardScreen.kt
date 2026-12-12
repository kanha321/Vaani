package com.kanhaji.vaani.ui.scheduling

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.navigation.navigator.AppNavigator
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import org.koin.androidx.compose.koinViewModel

@Composable
internal fun ScheduleCallWizardScreen(route: ScheduleWizardNavScreen) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val viewModel: ScheduledCallsViewModel = koinViewModel()
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val working by viewModel.working.collectAsStateWithLifecycle()
    var notifications by remember { mutableStateOf(context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    LaunchedEffect(route.entryId) { viewModel.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    val permissionActions = SchedulePermissionActions(
        onAllowExactAlarms = {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))
            )
        },
        onAllowNotifications = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
    )
    val recipient = if (route.step == ScheduleWizardStep.RECIPIENT) {
        rememberScheduleWizardRecipientSession(route.draft.number, route.recipientName, route.flowId, route.entryId)
    } else null
    val form = rememberScheduleWizardDraftSession(route, availability.sims)
    val draft = form.draft.copy(number = recipient?.number ?: route.draft.number)
    val name = recipient?.name ?: route.recipientName
    val state = ScheduleWizardPageState(
        draft = draft,
        window = form.window,
        recipientName = name,
        recipientQuery = recipient?.query.orEmpty(),
        recipientSearchOpen = recipient?.searchOpen == true,
        suggestions = recipient?.suggestions.orEmpty(),
        contactsGranted = recipient?.granted == true,
        contactsLoading = recipient?.loading == true,
        contactsProblem = recipient?.problem,
        sims = availability.sims,
        exactAlarms = availability.exactAlarms,
        needsNotifications = Build.VERSION.SDK_INT >= 33 && !notifications,
        hasValidWindow = form.hasValidWindow,
        timeError = form.timeError,
        feedback = feedback
    )
    val actions = ScheduleWizardPageActions(
        onQueryChange = recipient?.onQueryChange ?: {},
        onGrantContacts = recipient?.onGrant ?: {},
        onSelectRecipient = recipient?.onSelect ?: { _, _ -> },
        onChangeRecipient = recipient?.onChange ?: {},
        onDraftChange = form.onDraftChange,
        onWindowChange = form.onWindowChange,
        onAllowExactAlarms = permissionActions.onAllowExactAlarms,
        onAllowNotifications = permissionActions.onAllowNotifications
    )
    val back: () -> Unit = {
        viewModel.stopDryRun()
        navigator.pop()
    }
    val advance: () -> Unit = {
        if (route.step == ScheduleWizardStep.REVIEW) {
            viewModel.save(
                route.originalId,
                route.originalRevision,
                draft.trimForSaving()
            ) {
                viewModel.stopDryRun()
                navigator.popToScheduledCalls()
            }
        } else if (route.step == ScheduleWizardStep.WHEN && !form.hasValidWindow) {
            form.onInvalidWindow()
        } else {
            ScheduleWizardStep.entries.getOrNull(route.step.ordinal + 1)?.let { next ->
                navigator.navigate(route.next(next, draft, name))
            }
        }
        Unit
    }
    ScheduleWizardLayout(
        step = route.step,
        working = working,
        canContinue = when (route.step) {
            ScheduleWizardStep.RECIPIENT -> state.hasRecipient
            ScheduleWizardStep.REVIEW -> state.canSave
            else -> true
        },
        onBack = back,
        onContinue = advance
    ) { ScheduleWizardPageContent(route.step, state, actions, viewModel) }
}

private data class SchedulePermissionActions(
    val onAllowExactAlarms: () -> Unit,
    val onAllowNotifications: () -> Unit
)

private fun ScheduleDraft.trimForSaving() = copy(
    goal = goal.trim(),
    allowedInfo = allowedInfo.trim(),
    endCondition = endCondition.trim(),
    voicemail = voicemail.trim()
)

private fun AppNavigator.popToScheduledCalls() {
    while (canPop && currentRoute !is ScheduleCallsListNavScreen) pop()
}
