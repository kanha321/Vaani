package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.GeminiProtocol
import com.kanhaji.vaani.domain.library.ReferenceDocument
import com.kanhaji.vaani.domain.library.SessionReferences
import com.kanhaji.vaani.domain.scheduling.ScheduleDraftDefaults
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.GeminiConfig
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallPracticeParityTest {
    @Test fun liveSetup_sameOutboundTask_matchesBetweenPracticeAndCellular() {
        val draft = ScheduleDraftDefaults.create(0, ZoneId.of("Asia/Kolkata"), 1)
        val activation = CallActivation.Scheduled(draft)
        val config = GeminiConfig()
        val references = SessionReferences(listOf(ReferenceDocument("a", "Guide", "Summary", "Contents", 0L)))
        val active = ActiveCallState("carrier-call", "+919876543210", "Recipient", ActiveCallPhase.ACTIVE)

        val practice = GeminiProtocol.buildSetupJson(activation.liveSetup(config, references))
        val cellular = GeminiProtocol.buildSetupJson(activation.liveSetup(config, references, active))

        assertEquals(cellular, practice)
        assertTrue(practice.contains("end_call"))
        assertTrue(practice.contains("read_library_file"))
        assertFalse(practice.contains("report_outcome"))
    }
}
