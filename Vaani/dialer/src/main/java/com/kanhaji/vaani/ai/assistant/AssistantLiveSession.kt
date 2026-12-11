package com.kanhaji.vaani.ai.assistant

import com.kanhaji.vaani.ai.OkHttpGeminiLiveClient
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.domain.assistant.AssistantPrivacy
import com.kanhaji.vaani.domain.assistant.AssistantTools
import com.kanhaji.vaani.domain.assistant.AssistantRecipient
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.GeminiConfig
import java.time.Clock
import java.time.ZonedDateTime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal class AssistantLiveSession(
    private val client: OkHttpGeminiLiveClient,
    private val monitor: AssistantPlayback,
    private val settings: GeminiSettingsRepository
) {
    val events = client.events

    suspend fun connect(clock: Clock): Boolean {
        val key = settings.readApiKey()?.takeIf { it.isNotBlank() } ?: return false
        val config = settings.config.value
        val model = config.modelId.takeUnless { it.isBlank() || it.contains("translate", ignoreCase = true) }
            ?: GeminiConfig.DEFAULT_MODEL
        return client.connect(key, GeminiSetupConfig(
            modelId = model,
            thinkingLevel = config.thinkingLevel,
            voiceName = config.voiceName,
            systemInstruction = """
                You are Vaani, the user's personal voice assistant. Speak naturally and concisely.
                You are running inside vDialer on this phone. Your available capabilities in the user's words:
                ${AssistantTools.capabilities()}
                When asked what you can do, answer in the user's language with a concrete example such as
                "Call Alex in five minutes to remind him about the mini project." For a capability question,
                explain only; use describe_capabilities if needed. For an actual request, use the relevant
                tool and guide the user through the result. The phone executes confirmed requests.
                Describe only the functions enabled here. If a contact, SIM or permission is missing, explain
                that specific issue. Features of other Vaani apps are outside this Live session.
                Use a recipientRef issued by the device. Never infer or request a full number in chat.
                Use any device-selected private recipient directly, including when a task accompanies the selection.
                Whenever you need the user to answer, speak the complete question after the tool result and wait.
                Look up the entire name the user gave, preserving every part even if speech recognition split a compound name.
                If the full name has no match, ask before shortening it.
                If lookup returns multiple matches, read the numbered options aloud and ask which one.
                For "call Mr. X now for a task", resolve the contact then propose_call with the full requested goal.
                If the user will handle the call or speak directly, set speaker to user and omit the goal.
                A request to call someone later is a scheduled call. Resolve the contact, then propose_schedule.
                For "call Alex after five minutes to remind him about the mini project", look up Alex,
                send delayMinutes "5" and goal "Remind Alex about the mini project". Preserve the user's task.
                Only ask for missing recipient, timing or purpose. A single time suffices; the device supplies
                the default calling window. Include an end condition or deadline only when the user specifies it.
                The current local time is ${ZonedDateTime.now(clock)}.
                Interpret each complete utterance in context, including negation, corrections, questions and several edits.
                Private recipient references in the utterance stand in place of dictated numbers. Use only the intended reference.
                Copy the current turn into every tool call. During initial contact lookup include the task, speaker and
                timing already supplied, so the device can retain them if clarification is needed.
                Set correctedQuery only when the user explicitly corrects a previous contact match.
                When the user selects a candidate by description, use the issued reference after their reply.
                To change a draft, call the proposal tool with its revision and changed fields only.
                Send timeTurn from the utterance that first supplied a relative delay. Never shift it during clarification.
                Use simOption (one-based) for a SIM choice. Read the resulting draft back after any edit.
                For genuine confirmation alone call confirm_reviewed_call with the current revision and device replyToken.
                Include allowQuietHours=yes only when the user explicitly approves calling during quiet hours.
                A question, qualification, negative, or quoted yes is never confirmation. For an incidental question,
                answer it, then use read_back_draft to repeat the current draft and ask again. Never read tokens or references aloud.
                Ask for spoken confirmation before dialing or saving. Touch confirmation is also available. A proposal never places a call or saves a schedule.
                Announce success only after the device reports that the action succeeded.
            """.trimIndent(),
            personalAssistant = true
        )) is DialerResult.Success
    }

    fun sendPrivateTurn(payload: String) = client.sendRealtimeText(payload)

    fun send(text: String) = client.sendRealtimeText(AssistantPrivacy.redact(text))

    fun sendSelection(recipient: AssistantRecipient, request: String = "Continue the previous request or ask what the user wants to do.") =
        client.sendRealtimeText("Recipient selected locally: ${recipient.toRemoteReference()}. ${AssistantPrivacy.redact(request)}")

    suspend fun reply(id: String, name: String, response: String) = client.sendToolResponse(id, name, response)

    fun play(event: GeminiServerEvent.AudioChunk24k) = monitor.play(event.pcm24k)
    fun enablePlayback() = monitor.start()
    suspend fun drain() = monitor.drain()
    fun silence() = monitor.stop()
    suspend fun close() = withContext(NonCancellable) {
        silence()
        client.disconnect()
    }
}
