package com.kanhaji.vaani.ui.scheduling

import androidx.compose.runtime.Composable
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
internal data class ScheduleWizardNavScreen(
    val draft: ScheduleDraft,
    val step: ScheduleWizardStep = ScheduleWizardStep.RECIPIENT,
    val flowId: String = UUID.randomUUID().toString(),
    val entryId: String = UUID.randomUUID().toString(),
    val recipientName: String? = null,
    val originalId: Long? = null,
    val originalRevision: Long? = null
) : NavScreen {
    @Composable
    override fun Content() = ScheduleCallWizardScreen(this)

    fun next(nextStep: ScheduleWizardStep, updatedDraft: ScheduleDraft, name: String?) =
        copy(
            draft = updatedDraft,
            step = nextStep,
            entryId = UUID.randomUUID().toString(),
            recipientName = name
        )

    companion object {
        fun edit(call: ScheduledCall) = ScheduleWizardNavScreen(
            draft = call.draft,
            recipientName = null,
            originalId = call.id,
            originalRevision = call.revision
        )
    }
}
