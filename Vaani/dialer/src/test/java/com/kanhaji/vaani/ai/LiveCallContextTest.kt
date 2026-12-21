package com.kanhaji.vaani.ai

import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.domain.CallContextTools
import com.kanhaji.vaani.domain.ContactCallInstruction
import com.kanhaji.vaani.domain.GeminiFunctionCall
import com.kanhaji.vaani.domain.library.SessionReferences
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class LiveCallContextTest {
    private val cfg = GeminiConfig(usePreviousCallTranscripts = true)
    private val call = ActiveCallState("call_1", "+919876543210", "Caller name", ActiveCallPhase.ACTIVE)

    @Test fun setup_contactHasInstruction_appliesPrivatePreferenceWithNumberRedacted() {
        val instruction = ContactCallInstruction("local-lookup-key", "Speak Hindi, and the number is +919999999999.")
        val context = LiveCallContext(call, CallActivation.Handoff, cfg, true, contactInstruction = instruction)

        val prompt = context.setup(SessionReferences(emptyList())).systemInstruction

        assertTrue(prompt.contains("Speak Hindi"))
        assertTrue(prompt.contains("ahead of general conversation preferences"))
        assertTrue(prompt.contains("explicit task"))
        assertFalse(prompt.contains("919999999999"))
        assertFalse(prompt.contains("local-lookup-key"))
    }

    @Test fun setup_unmatchedCall_doesNotIncludePrivateContactPreferences() {
        val context = LiveCallContext(call, CallActivation.Handoff, cfg, true)

        assertFalse(context.setup(SessionReferences(emptyList())).systemInstruction.contains("Private owner preferences"))
    }

    @Test fun matches_contactKeyOrInstructionChanges_rejectsPreparedSession() {
        fun setup(key: String, text: String): CellularSetup {
            val instruction = ContactCallInstruction(key, text)
            val context = LiveCallContext(call, CallActivation.Handoff, cfg, true, contactInstruction = instruction)
            return CellularSetup("key", context.setup(SessionReferences(emptyList())), call.number, emptyList(), key)
        }

        val warm = setup("contact-a", "Speak Hindi")

        assertTrue(warm.matches(setup("contact-a", "Speak Hindi")))
        assertFalse(warm.matches(setup("contact-b", "Speak Hindi")))
        assertFalse(warm.matches(setup("contact-a", "Speak English")))
    }

    @Test fun setup_withHistoryOptIn_omitsCallerIdentityAndEnablesLookup() {
        val context = LiveCallContext(call, CallActivation.Handoff, cfg, true)

        val setup = context.setup(SessionReferences(emptyList()))

        assertTrue(setup.callHistoryTool)
        assertFalse(setup.systemInstruction.contains("43210"))
        assertFalse(setup.systemInstruction.contains("3210"))
        assertFalse(setup.systemInstruction.contains("Caller name"))
    }

    @Test fun handle_whenModelSuppliesAnAlternateNumber_neverReadsHistory() = runTest {
        var lookups = 0
        val context = LiveCallContext(call, CallActivation.Handoff, cfg, true, readHistory = {
            lookups++
            "history"
        })

        val response = context.handle(GeminiFunctionCall("history", CallContextTools.HISTORY,
            arguments = buildJsonObject { put("number", "+919999999999") }))

        assertTrue(response.orEmpty().contains("unavailable"))
        assertEquals(0, lookups)
    }

    @Test fun handle_afterTelecomOwnershipChanges_discardsLookupResult() = runTest {
        var active = true
        val context = LiveCallContext(call, CallActivation.Handoff, cfg, true, valid = { active }, readHistory = {
            active = false
            "private history"
        })

        val response = context.handle(GeminiFunctionCall("history", CallContextTools.HISTORY))

        assertTrue(response.orEmpty().contains("unavailable"))
        assertFalse(response.orEmpty().contains("private history"))
    }

    @Test fun handle_withSeveralPendingTasks_waitsForOneDistinctiveTopic() = runTest {
        val draft = ScheduleDraft(call.number, 1, 0, 1000, "UTC", "Ask about payroll", "", "Get a date", "", 1, false)
        val payroll = ScheduledCall(1, 1, draft, ScheduleStatus.CALLBACK_IN_PROGRESS)
        val parcel = payroll.copy(id = 2, draft = draft.copy(goal = "Ask about the parcel"))
        val context = LiveCallContext(call, CallActivation.Callback(listOf(payroll, parcel)), cfg, true)

        val ambiguous = context.handle(GeminiFunctionCall("one", CallContextTools.CALLBACK))
        val clear = context.handle(GeminiFunctionCall("two", CallContextTools.CALLBACK,
            arguments = buildJsonObject { put("topic", "returning the call about payroll") }))

        assertTrue(ambiguous.orEmpty().contains("no_clear_match"))
        assertFalse(ambiguous.orEmpty().contains("payroll"))
        assertTrue(clear.orEmpty().contains("payroll"))
        assertFalse(clear.orEmpty().contains("parcel"))
    }
}
