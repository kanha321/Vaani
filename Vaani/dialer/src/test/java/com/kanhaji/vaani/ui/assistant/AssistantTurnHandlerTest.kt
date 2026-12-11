package com.kanhaji.vaani.ui.assistant

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.GeminiFunctionCall
import com.kanhaji.vaani.domain.assistant.*
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import java.time.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.*
import org.junit.Test

class AssistantTurnHandlerTest {
    private val clock = object : Clock() {
        var time = Instant.parse("2027-01-04T09:00:00Z")
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(time, zone)
        override fun instant() = time
    }
    private val proposals = AssistantProposals(clock)
    private val state = MutableStateFlow(AssistantState(sims = listOf(ScheduledSim(7, "SIM 1"))))
    private val commits = mutableListOf<AssistantProposal>()
    private val handler = AssistantTurnHandler(proposals, state) { proposal, _ ->
        proposals.take(proposal.id)?.let(commits::add)
        "accepted"
    }
    private val contacts = listOf("Pawan Sharma", "Pawan Office").mapIndexed { i, name ->
        Contact(i.toString(), name, listOf(ContactPhone("987654321$i")))
    }
    private var n = 0
    private fun input(text: String) = Json.parseToJsonElement(handler.input(text)).jsonObject
    private fun tool(name: String, vararg args: Pair<String, String>): String = handler.handle(
        GeminiFunctionCall("tool-${++n}", name, arguments = buildJsonObject {
            put("turn", proposals.turn)
            args.forEach { (k, v) -> put(k, v) }
        }), contacts, true)
    private fun ref(input: JsonObject): String {
        val utterance = input.getValue("utterance").jsonPrimitive.content
        return Regex("r_[a-f0-9-]+").find(utterance)!!.value
    }
    private fun schedule(): AssistantProposal.Schedule {
        input("Call Pavan in five minutes and ask whether the mini project is ready")
        tool(AssistantTools.LOOKUP, "name" to "Pavan", "goal" to "Ask whether the mini project is ready", "delayMinutes" to "5")
        assertThat(proposals.choices).hasSize(2)
        clock.time = clock.time.plusSeconds(70)
        val correction = input("Actually use his other number. It's 98743987, and give him ten minutes from now.")
        assertThat(correction.toString()).doesNotContain("98743987")
        tool(AssistantTools.SCHEDULE, "recipientRef" to ref(correction), "delayMinutes" to "10")
        val draft = proposals.pending as AssistantProposal.Schedule
        assertThat(draft.draft.goal).isEqualTo("Ask whether the mini project is ready")
        assertThat(draft.draft.number).isEqualTo("98743987")
        assertThat(draft.draft.startsAt).isEqualTo(clock.millis() + 600_000)
        return draft
    }

    @Test fun delivered_naturalConfirmationAfterNumberAndTimeCorrection_savesOnce() {
        val draft = schedule()
        handler.delivered(true)
        val token = input("Yeah that works for me").getValue("replyToken").jsonPrimitive.content
        tool(AssistantTools.CONFIRM, "revision" to draft.id, "replyToken" to token)
        assertThat(commits).isEmpty()
        handler.delivered(true)
        handler.delivered(true)
        assertThat(commits).containsExactly(draft)
    }

    @Test fun input_yesAfterReadback_suppliesRevisionAndSingleUseTokenTogether() {
        val draft = schedule()
        handler.delivered(true)
        val reply = input("yes")
        val revision = reply.getValue("revision").jsonPrimitive.content
        assertThat(revision).isEqualTo(draft.id)
        tool(AssistantTools.CONFIRM, "revision" to revision, "replyToken" to reply.getValue("replyToken").jsonPrimitive.content)
        handler.delivered(false)
        assertThat(commits).containsExactly(draft)
    }

    @Test fun handle_confirmationThenEditInSameReply_invalidatesEarlierAuthorization() {
        val draft = schedule()
        handler.delivered(true)
        val token = input("Yes, but make it six").getValue("replyToken").jsonPrimitive.content
        tool(AssistantTools.CONFIRM, "revision" to draft.id, "replyToken" to token)
        tool(AssistantTools.SCHEDULE, "revision" to draft.id, "startLocal" to "2027-01-04T18:00")
        handler.delivered(true)
        assertThat(commits).isEmpty()
        assertThat((proposals.pending as AssistantProposal.Schedule).draft.startsAt)
            .isEqualTo(Instant.parse("2027-01-04T18:00:00Z").toEpochMilli())
    }

    @Test fun input_interruptedReadback_requiresAnotherReadback() {
        val draft = schedule()
        handler.interrupted()
        handler.delivered(false)
        assertThat(input("okay").keys).doesNotContain("replyToken")
        tool(AssistantTools.CONFIRM, "revision" to draft.id, "replyToken" to "fabricated")
        handler.delivered(true)
        assertThat(commits).isEmpty()
    }

    @Test fun lookup_timeSpentOnClarification_preservesFirstAnchor() {
        val original = clock.millis()
        input("Call Pavan after five minutes about the meeting")
        tool(AssistantTools.LOOKUP, "name" to "Pavan", "goal" to "Ask about the meeting", "delayMinutes" to "5")
        val selected = proposals.choices.last().ref
        clock.time = clock.time.plusSeconds(45)
        input("The office one please")
        tool(AssistantTools.SCHEDULE, "recipientRef" to selected)
        assertThat((proposals.pending as AssistantProposal.Schedule).draft.startsAt).isEqualTo(original + 300_000)
    }
}
