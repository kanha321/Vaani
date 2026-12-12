package com.kanhaji.vaani.domain.scheduling

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import org.junit.Test

class ScheduleSimSelectionTest {
    @Test
    fun resolve_oneSim_selectsAutomatically() {
        val sim = ScheduledSim(4, "SIM 1")

        val selected = ScheduleSimSelection.resolve(listOf(sim), null)

        assertThat(selected).isEqualTo(sim.subscriptionId)
    }

    @Test
    fun resolve_multipleSimsWithoutSelection_requiresChoice() {
        val sims = listOf(ScheduledSim(4, "SIM 1"), ScheduledSim(7, "SIM 2"))

        val selected = ScheduleSimSelection.resolve(sims, null)

        assertThat(selected).isNull()
    }

    @Test
    fun resolve_multipleSimsWithValidSelection_preservesChoice() {
        val sims = listOf(ScheduledSim(4, "SIM 1"), ScheduledSim(7, "SIM 2"))

        val selected = ScheduleSimSelection.resolve(sims, 7)

        assertThat(selected).isEqualTo(7)
    }
}
