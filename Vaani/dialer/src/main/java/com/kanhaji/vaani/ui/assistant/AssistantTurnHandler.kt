package com.kanhaji.vaani.ui.assistant

import com.kanhaji.vaani.domain.GeminiFunctionCall
import com.kanhaji.vaani.domain.assistant.*
import com.kanhaji.vaani.domain.scheduling.SchedulePolicy
import com.kanhaji.vaani.model.Contact
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.*

internal class AssistantTurnHandler(
    private val proposals: AssistantProposals,
    private val state: MutableStateFlow<AssistantState>,
    private val confirm: (AssistantProposal, Int) -> String
) {
    private val gate = ReviewTurn()
    private var resolvingRecipient = false
    private var readback = false
    private var authorized: Pair<AssistantProposal, Int>? = null
    val hasAuthorization get() = authorized != null
    private var choicesFrom: String? = null
    private var simIndex: Int? = null

    fun input(text: String): String {
        val numbers = mutableListOf<String>()
        val safeText = PrivatePhoneSpans.replace(text) { number ->
            val recipient = proposals.localNumber(number)!!
            numbers.add(number)
            recipient.toRemoteReference()
        }
        if (numbers.isNotEmpty()) state.update { it.copy(dialedNumber = numbers.singleOrNull()) }
        authorized = null
        proposals.beginUserTurn(text)
        val ticket = gate.begin(proposals.pending?.id)
        return buildJsonObject {
            put("utterance", safeText)
            put("turn", proposals.turn)
            put("localTime", proposals.localTime())
            put("draft", description())
            putJsonArray("choices") { proposals.choices.forEach { add(JsonPrimitive(it.toRemoteReference())) } }
            ticket?.let { put("replyToken", it); put("revision", proposals.pending?.id) }
        }.toString()
    }

    fun interrupted() { authorized = null; readback = false; gate.invalidate() }
    fun delivered(hasSpeech: Boolean): String? {
        val action = authorized
        authorized = null
        if (action != null && action.first == proposals.pending) return confirm(action.first, action.second)
        gate.delivered(proposals.pending?.id.takeIf { hasSpeech && readback })
        readback = false
        return null
    }

    fun handle(call: GeminiFunctionCall, contacts: List<Contact>, onlyTool: Boolean): String {
        fun arg(key: String) = (call.arguments?.get(key) as? JsonPrimitive)?.contentOrNull
        val current = proposals.pending
        authorized = null
        if (call.name != AssistantTools.HELP && (proposals.turn.isEmpty() || arg("turn") != proposals.turn)) return "Stale user turn."
        if (call.name == AssistantTools.PERSON) {
            if (choicesFrom == proposals.turn) return "Wait for the user's choice."
            choicesFrom = proposals.turn
            interrupted()
            return proposals.directory.choosePerson(arg("personRef").orEmpty()).also { sync() }
        }
        if (call.name == AssistantTools.READBACK) return if (current != null && !resolvingRecipient) review() else "There is no complete draft yet."
        if (call.name == AssistantTools.CONFIRM) {
            if (resolvingRecipient) return "Finish choosing the new recipient first."
            if (!onlyTool || current == null || current.id != arg("revision") ||
                !gate.consume(current.id, arg("replyToken"))) return "Read back the current draft again. ${review()}"
            val sim = state.value.sims.getOrNull((simIndex ?: 1) - 1)
            if (sim == null || (simIndex == null && state.value.sims.size != 1)) {
                return "Ask which SIM to use, then update the proposal with simOption and read it back."
            }
            if (state.value.quietReview && arg("allowQuietHours") != "yes") return review()
            authorized = current to sim.subscriptionId
            return "Authorization received. Finish this turn now. The device will report the outcome."
        }
        if (call.name == AssistantTools.CANCEL) {
            if (arg("turn") != proposals.turn) return "Stale cancellation."
            resolvingRecipient = false
            proposals.resetReview()
            simIndex = null
            state.update { it.copy(dialedNumber = null) }
            interrupted()
            sync()
            return "Cancelled."
        }
        if (call.name == AssistantTools.HELP) return AssistantTools.capabilities() + if (current != null && !resolvingRecipient) review() else ""
        val selected = arg("simOption")
        if (selected != null && selected.toIntOrNull() !in 1..state.value.sims.size) return "Ask which available SIM to use."
        if (choicesFrom == proposals.turn && proposals.choices.any { it.ref == arg(AssistantTools.RECIPIENT) }) {
            return "Ask which contact or number the user meant and wait for their next reply."
        }
        val result = proposals.handle(call, contacts)
        if (proposals.pending?.id != current?.id) {
            resolvingRecipient = false
            gate.invalidate()
            if (current == null) simIndex = null
            if (selected != null) simIndex = selected.toInt()
            sync()
            return review()
        }
        if (call.name == AssistantTools.LOOKUP) {
            resolvingRecipient = current != null
            choicesFrom = proposals.turn
            interrupted()
        }
        sync()
        return result
    }

    private fun sync() = state.update {
        it.copy(proposal = proposals.pending.takeUnless { resolvingRecipient }, choices = proposals.choices,
            quietReview = (proposals.pending as? AssistantProposal.Schedule)?.draft?.let { d ->
                !SchedulePolicy.isCallingTime(d, d.startsAt)
            } == true)
    }

    private fun review(): String {
        readback = true
        return "Read this draft back naturally. Ask for confirmation. " + description()
    }

    private fun description(): String {
        val p = proposals.pending ?: return "No complete proposal."
        val details = when (p) {
            is AssistantProposal.Call -> if (p.goal.isBlank()) "User will speak personally" else
                "Task: ${p.goal}. Facts: ${p.allowedInfo}. Finish: ${p.endCondition}." + p.timing?.describe(p.zoneId).orEmpty()
            is AssistantProposal.Schedule -> with(p.draft) {
                "Task: $goal. Window to place the phone call: ${Instant.ofEpochMilli(startsAt).atZone(ZoneId.of(zoneId))} " +
                    "until ${Instant.ofEpochMilli(endsAt).atZone(ZoneId.of(zoneId))}; facts: $allowedInfo; finish: $endCondition" +
                    taskStartAt?.let { parsed ->
                        val zone = ZoneId.of(zoneId)
                        val end = taskEndAt?.let { " to ${Instant.ofEpochMilli(it).atZone(zone)}" }.orEmpty()
                        " Time to discuss: ${Instant.ofEpochMilli(parsed).atZone(zone)}$end."
                    }.orEmpty()
            }
        }
        val sims = state.value.sims.mapIndexed { i, sim ->
            "option ${i + 1}: " + (Regex("""^SIM \d+\b""").find(sim.label)?.value ?: "calling account")
        }
        return "revision=${p.id}; recipient=${p.recipient.toRemoteReference()}; $details; SIMs=$sims; " +
            "chosen option=${simIndex ?: if (sims.size == 1) 1 else "ask"}; " +
            if (state.value.quietReview) "explicitly ask permission for quiet hours." else ""
    }
}
