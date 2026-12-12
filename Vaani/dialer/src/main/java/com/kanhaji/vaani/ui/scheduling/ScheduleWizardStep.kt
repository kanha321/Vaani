package com.kanhaji.vaani.ui.scheduling

import kotlinx.serialization.Serializable

@Serializable
internal enum class ScheduleWizardStep(val heading: String, val hint: String) {
    RECIPIENT("Who should Vaani call?", "Choose a person from your contacts."),
    WHEN("When should Vaani call?", "The suggested time can be changed or kept."),
    GOAL("What should Vaani do?", "A simple goal is already filled in."),
    REVIEW("Ready to schedule?", "Check the details before authorizing the call.")
}
