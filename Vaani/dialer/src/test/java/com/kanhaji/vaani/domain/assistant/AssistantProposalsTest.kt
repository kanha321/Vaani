package com.kanhaji.vaani.domain.assistant

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.GeminiFunctionCall
import com.kanhaji.vaani.domain.GeminiProtocol
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test

class AssistantProposalsTest {
    private val number = "+919876543210"
    private val sameName = Contact("1", "Maya", listOf(ContactPhone(number, "Mobile")))
    private val clock = Clock.fixed(Instant.parse("2026-12-11T09:00:00Z"), ZoneId.of("Asia/Kolkata"))
    private val proposals = AssistantProposals(clock)

    @Test
    fun handle_unrecognizedReferenceOrUnauthorizedTool_createsNoProposal() {
        proposals.handle(tool("1", AssistantTools.CALL, AssistantTools.RECIPIENT to number), emptyList())
        proposals.handle(tool("2", "end_call"), emptyList())
        assertThat(proposals.pending).isNull()
    }

    @Test
    fun handle_multipleMatches_requiresLocalNumberSelection() {
        val second = Contact("2", "Maya", listOf(ContactPhone("+918080808080", "Work")))
        val response = proposals.handle(tool("1", AssistantTools.LOOKUP, "name" to "Maya"), listOf(sameName, second))

        assertThat(response).doesNotContain(AssistantTools.RECIPIENT)
        assertThat(proposals.choices).hasSize(2)
        val selection = proposals.select(proposals.choices.first())!!
        val remote = selection.toRemoteReference()
        assertThat(remote).contains("3210")
        assertThat(remote).doesNotContain(number)
        proposals.handle(tool("2", AssistantTools.CALL, AssistantTools.RECIPIENT to selection.ref), emptyList())
        assertThat(proposals.pending?.recipient?.number).isEqualTo(number)
    }

    @Test
    fun take_cancelledReplacedOrRepeatedProposal_acceptsOnlyCurrentProposalOnce() {
        val ref = proposals.localNumber(number)!!.ref
        val first = tool("1", AssistantTools.CALL, AssistantTools.RECIPIENT to ref)
        proposals.handle(first, emptyList())
        proposals.handle(tool("unused", AssistantTools.CALL, AssistantTools.RECIPIENT to ref), emptyList())
        assertThat(proposals.pending?.id).isEqualTo("1")
        proposals.cancel(listOf("1"))
        proposals.handle(first, emptyList())
        assertThat(proposals.pending).isNull()
        proposals.handle(tool("2", AssistantTools.CALL, AssistantTools.RECIPIENT to ref), emptyList())
        assertThat(proposals.take("1")).isNull()
        assertThat(proposals.take("2")).isInstanceOf(AssistantProposal.Call::class.java)
        assertThat(proposals.take("2")).isNull()
    }

    @Test
    fun handle_scheduleWithFutureWindow_createsEditableLocalDraft() {
        val ref = proposals.localNumber(number)!!.ref
        val result = proposals.handle(tool(
            "1", AssistantTools.SCHEDULE, AssistantTools.RECIPIENT to ref,
            AssistantTools.START to "2026-12-12T10:00", AssistantTools.END to "2026-12-12T12:00",
            AssistantTools.GOAL to "Ask about delivery", AssistantTools.FINISH to "When the delivery date is confirmed"
        ), emptyList())

        assertThat(result).doesNotContain(number)
        val draft = (proposals.pending as AssistantProposal.Schedule).draft
        assertThat(draft.number).isEqualTo(number)
        assertThat(draft.startsAt).isEqualTo(Instant.parse("2026-12-12T04:30:00Z").toEpochMilli())
        assertThat(draft.subscriptionId).isEqualTo(-1)
    }

    @Test
    fun buildSetupJson_forPersonalAssistant_registersOnlyProposalTools() {
        val setup = GeminiProtocol.buildSetupJson(GeminiSetupConfig("model", "", "", "", personalAssistant = true))
        val root = Json.parseToJsonElement(setup).jsonObject.getValue("setup").jsonObject

        assertThat(root.getValue("tools").toString()).contains(AssistantTools.SCHEDULE)
        assertThat(root.getValue("tools").toString()).doesNotContain("end_call")
        assertThat(root.keys).doesNotContain("inputAudioTranscription")
        assertThat(root.keys).doesNotContain("sessionResumption")
    }

    @Test
    fun buildRealtimeTextJson_forPrivateInput_usesRealtimeTextOnly() {
        val redacted = AssistantPrivacy.redact("Please call $number")
        val root = Json.parseToJsonElement(GeminiProtocol.buildRealtimeTextJson(redacted)).jsonObject

        assertThat(root.keys).containsExactly("realtimeInput")
        val realtime = root.getValue("realtimeInput").jsonObject
        assertThat(realtime.keys).containsExactly("text")
        assertThat(realtime.getValue("text").jsonPrimitive.content).doesNotContain(number)
    }

    @Test
    fun handle_fiveMinuteReminderForAlex_setsTimeAndKeepsPurpose() {
        val alex = sameName.copy(displayName = "Alex")
        proposals.beginUserTurn()
        val lookup = proposals.handle(tool("1", AssistantTools.LOOKUP, "name" to "Alex"), listOf(alex))
        val ref = Json.parseToJsonElement(lookup).jsonObject.getValue(AssistantTools.RECIPIENT).jsonPrimitive.content
        proposals.handle(tool("2", AssistantTools.SCHEDULE, AssistantTools.RECIPIENT to ref,
            AssistantTools.DELAY to "5", AssistantTools.GOAL to "Remind Alex about the mini project"), listOf(alex))
        val draft = (proposals.pending as AssistantProposal.Schedule).draft
        assertThat(draft.number).isEqualTo(number)
        assertThat(draft.goal).isEqualTo("Remind Alex about the mini project")
        assertThat(draft.startsAt).isEqualTo(clock.millis() + 300_000)
        assertThat(draft.endsAt).isEqualTo(draft.startsAt + 300_000)
        assertThat(draft.endCondition).isNotEmpty()
    }

    @Test
    fun handle_immediateTaskForTitledContact_keepsTaskForCallHandoff() {
        val lookup = proposals.handle(tool("resolve", AssistantTools.LOOKUP, "name" to "Mr. X"),
            listOf(sameName.copy(displayName = "X")))
        val ref = Json.parseToJsonElement(lookup).jsonObject.getValue(AssistantTools.RECIPIENT).jsonPrimitive.content
        proposals.handle(tool("call", AssistantTools.CALL, AssistantTools.RECIPIENT to ref,
            AssistantTools.GOAL to "Ask about the project"), emptyList())
        val action = proposals.take("call") as AssistantProposal.Call
        assertThat(action.goal).isEqualTo("Ask about the project")
        assertThat(action.recipient.number).isEqualTo(number)
        assertThat(proposals.take("call")).isNull()
    }

    @Test
    fun handle_personalCallWithModelGoal_keepsPrivateRecipientAndOmitsAiHandoff() {
        proposals.beginUserTurn("Call 98743987 and ask where he is going. I am going to take over this call.")
        val recipient = proposals.useDirectNumber("98743987")!!
        assertThat(recipient.toRemoteReference()).doesNotContain(recipient.number)
        proposals.handle(tool("1", AssistantTools.CALL, AssistantTools.RECIPIENT to recipient.ref,
            AssistantTools.GOAL to "Ask where he is going tomorrow"), emptyList())
        val action = proposals.take("1") as AssistantProposal.Call
        assertThat(action.goal).isEmpty()
        assertThat(action.recipient.number).isEqualTo("98743987")
    }

    @Test
    fun handle_immediateTaskWithConfirmedTime_keepsItsAbsoluteDateAndOriginalWording() {
        proposals.beginUserTurn("Call now to ask if tomorrow at four works.")
        val recipient = proposals.useDirectNumber(number)!!

        proposals.handle(tool("1", AssistantTools.CALL, AssistantTools.RECIPIENT to recipient.ref,
            AssistantTools.GOAL to "Ask if tomorrow at four works", "taskTimeText" to "tomorrow at four",
            "taskStartLocal" to "2026-12-12T16:00"), emptyList())

        val call = proposals.take("1") as AssistantProposal.Call
        assertThat(call.timing?.wording).isEqualTo("tomorrow at four")
        assertThat(call.timing?.startAt).isEqualTo(Instant.parse("2026-12-12T10:30:00Z").toEpochMilli())
        assertThat(call.zoneId).isEqualTo("Asia/Kolkata")
    }

    @Test
    fun takeOverPending_afterTaskReview_switchesToPersonalDial() {
        val recipient = proposals.useDirectNumber("98743987")!!
        proposals.handle(tool("1", AssistantTools.CALL, AssistantTools.RECIPIENT to recipient.ref,
            AssistantTools.GOAL to "Ask where he is going tomorrow"), emptyList())
        proposals.takeOverPending()
        assertThat((proposals.take("1") as AssistantProposal.Call).goal).isEmpty()
    }

    @Test
    fun handle_capabilityQuestionDuringReview_explainsAvailableActionsAndPreservesProposal() {
        val ref = proposals.localNumber(number)!!.ref
        proposals.handle(tool("call", AssistantTools.CALL, AssistantTools.RECIPIENT to ref), emptyList())
        val original = proposals.pending
        val help = proposals.handle(tool("help", AssistantTools.HELP), emptyList())
        assertThat(help).contains("number you dictate")
        assertThat(help).contains("speak yourself")
        assertThat(help).contains("schedule a call")
        assertThat(help).contains("SIM")
        assertThat(proposals.pending).isSameInstanceAs(original)
        assertThat(AssistantTools.declarations().toString()).contains(AssistantTools.HELP)
    }

    private fun tool(id: String, name: String, vararg entries: Pair<String, String>) =
        GeminiFunctionCall(id, name, arguments = buildJsonObject { entries.forEach { (key, value) -> put(key, value) } })
}
