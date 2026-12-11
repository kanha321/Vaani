package com.kanhaji.vaani.domain.assistant

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import org.junit.Test

class SpokenReviewTest {
    private val home = AssistantRecipient("a", "Alex", "Home", "5550001234")
    private val work = AssistantRecipient("b", "Alex", "Work", "5550004321")
    private val choices = listOf(home, work)

    @Test fun choice_duplicateName_requiresAnUnambiguousAnswer() {
        assertThat(SpokenReview.choice("Alex", choices)).isNull()
        assertThat(SpokenReview.choice("the second one", choices)).isEqualTo(work)
        assertThat(SpokenReview.choice("Alex work", choices)).isEqualTo(work)
        assertThat(SpokenReview.choice("ending in 1234", choices)).isEqualTo(home)
    }

    @Test fun confirmedSim_multipleSubscriptions_requiresExplicitOption() {
        val sims = listOf(ScheduledSim(7, "SIM 1"), ScheduledSim(9, "SIM 2"))
        assertThat(SpokenReview.confirmedSim("yes", sims)).isNull()
        assertThat(SpokenReview.confirmedSim("yes use SIM two", sims)).isEqualTo(sims.last())
        assertThat(SpokenReview.confirmedSim("don't use SIM two", sims)).isNull()
    }

    @Test fun dictatedNumber_standaloneDigits_extractsLocalRecipient() {
        assertThat(SpokenReview.dictatedNumber("five five five zero zero zero one two three four")).isEqualTo(home.number)
        assertThat(SpokenReview.dictatedNumber("Call in five minutes")).isNull()
    }
}
