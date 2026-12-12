package com.kanhaji.vaani.ui.scheduling

import androidx.compose.runtime.Composable
import com.kanhaji.vaani.domain.assistant.ContactMatcher
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import com.kanhaji.vaani.model.ContactPhone

internal data class ScheduleWizardPageState(
    val draft: ScheduleDraft,
    val window: ScheduleWindowSelection,
    val recipientName: String?,
    val recipientQuery: String,
    val recipientSearchOpen: Boolean,
    val suggestions: List<ContactMatcher.Candidate>,
    val contactsGranted: Boolean,
    val contactsLoading: Boolean,
    val contactsProblem: String?,
    val sims: List<ScheduledSim>,
    val exactAlarms: Boolean?,
    val needsNotifications: Boolean,
    val hasValidWindow: Boolean,
    val timeError: String?,
    val feedback: String?
) {
    val hasRecipient: Boolean
        get() = draft.number.isNotBlank() &&
            (recipientName != null || (!recipientSearchOpen && recipientQuery.isBlank()))
    val hasCallingSim: Boolean
        get() = sims.any { it.subscriptionId == draft.subscriptionId }
    val canSave: Boolean
        get() = hasRecipient && hasCallingSim && exactAlarms == true && hasValidWindow
}

internal data class ScheduleWizardPageActions(
    val onQueryChange: (String) -> Unit,
    val onGrantContacts: () -> Unit,
    val onSelectRecipient: (String, ContactPhone) -> Unit,
    val onChangeRecipient: () -> Unit,
    val onDraftChange: (ScheduleDraft) -> Unit,
    val onWindowChange: (ScheduleWindowSelection) -> Unit,
    val onAllowExactAlarms: () -> Unit,
    val onAllowNotifications: () -> Unit
)

@Composable
internal fun ScheduleWizardPageContent(
    step: ScheduleWizardStep,
    state: ScheduleWizardPageState,
    actions: ScheduleWizardPageActions,
    viewModel: ScheduledCallsViewModel
) {
    when (step) {
        ScheduleWizardStep.RECIPIENT -> ScheduleRecipientStep(
            query = state.recipientQuery,
            selectedName = state.recipientName,
            existingNumber = state.draft.number,
            searchOpen = state.recipientSearchOpen,
            suggestions = state.suggestions,
            contactsGranted = state.contactsGranted,
            loading = state.contactsLoading,
            problem = state.contactsProblem,
            onQueryChange = actions.onQueryChange,
            onGrantContacts = actions.onGrantContacts,
            onSelect = actions.onSelectRecipient,
            onChangeRecipient = actions.onChangeRecipient
        )
        ScheduleWizardStep.WHEN -> ScheduleTimingStep(
            draft = state.draft,
            window = state.window,
            sims = state.sims,
            error = state.timeError,
            onSimChange = { actions.onDraftChange(state.draft.copy(subscriptionId = it)) },
            onWindowChange = actions.onWindowChange
        )
        ScheduleWizardStep.GOAL -> ScheduleGoalStep(state.draft, actions.onDraftChange)
        ScheduleWizardStep.REVIEW -> ScheduleReviewStep(
            draft = state.draft,
            recipientName = state.recipientName,
            viewModel = viewModel,
            needsExactAlarmAccess = state.exactAlarms == false,
            checkingExactAlarmAccess = state.exactAlarms == null,
            needsNotificationAccess = state.needsNotifications,
            hasCallingSim = state.hasCallingSim,
            feedback = state.feedback,
            onAllowExactAlarms = actions.onAllowExactAlarms,
            onAllowNotifications = actions.onAllowNotifications
        )
    }
}
