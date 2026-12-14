package com.kanhaji.vaani.domain

import com.kanhaji.vaani.domain.scheduling.OutboundPrompt
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.GeminiConfig
import com.kanhaji.vaani.model.scheduling.ScheduleDraft

internal sealed class CallActivation(val reason: String) {
    data object Unanswered : CallActivation("The incoming call rang unanswered and you automatically picked up. Offer help or take a message.")
    data object Delegated : CallActivation("The user chose you to answer this incoming call. Greet the caller and offer help.")
    data object Handoff : CallActivation("The user handed you an ongoing conversation. Listen first. You only know what you heard after joining. Ask for context if needed.")
    sealed class Outbound(reason: String, val task: ScheduleDraft) : CallActivation(reason)
    class Immediate(task: ScheduleDraft, val taskId: Long? = null, val revision: Long = 0) : Outbound("The user just asked you to call now about this task.", task)
    class Scheduled(task: ScheduleDraft, val scheduleId: Long? = null, val revision: Long = 0) : Outbound("The user previously arranged this call for this time.", task)

    class Callback(val tasks: List<com.kanhaji.vaani.model.scheduling.ScheduledCall>) : CallActivation(
        "An earlier scheduled call did not complete a task. The caller may be returning that call. Ask whether they are returning it. " +
            "If there are several tasks, ask what the call was about without listing topics. " +
            "Use resolve_callback_task only after the caller confirms, and provide their stated topic when available. " +
            "Discuss only the task the device returns. If there is no clear match, offer to take a message."
    )

    fun setup(config: GeminiConfig, call: ActiveCallState? = null): GeminiSetupConfig {
        val base = if (this is Outbound || this is Callback) GeminiSetupConfig(config.modelId, config.thinkingLevel, config.voiceName, if (this is Callback) ConversationPersona.cellular(config.systemPrompt) else "")
        else TranscriptReducer.buildSetupConfig(config, call ?: ActiveCallState("", "", phase = com.kanhaji.vaani.model.ActiveCallPhase.ACTIVE))
        return compose(config, base)
    }

    fun compose(config: GeminiConfig, base: GeminiSetupConfig): GeminiSetupConfig {
        val instruction = if (this is Outbound) OutboundPrompt.build(task, config.systemPrompt) else base.systemInstruction
        return base.copy(
            turnTaking = TurnTakingConfig(),
            modelId = if (this is Outbound && base.modelId.contains("translate")) GeminiConfig.DEFAULT_MODEL else base.modelId,
            systemInstruction = """$instruction
                |Why you joined: $reason
                |Use this context throughout the call. Answer what was said, in the speaker's language.
                |Never invent why the user did not answer. Use the recipient's name only when the device or caller supplied it. If a name is wrong, acknowledge the correction and return to the current question.
                |Do not volunteer an AI introduction or repeat an opening after the conversation has started. An app cue is a private instruction, never something the caller said.
                |If asked, identify yourself truthfully as Vaani, the user's AI assistant. Never impersonate the user.
            """.trimMargin()
        )
    }

    fun opening(): String = when (this) {
        Unanswered, Delegated -> "The line is connected. Respond to the caller if they spoke, otherwise greet them naturally using your call context."
        is Callback -> "Ask briefly whether they are returning the earlier call, then listen."
        Handoff -> "Respond to what you heard, or briefly offer help if the line is silent."
        is Outbound -> "Private call cue: the line is quiet. Briefly greet the recipient once, then listen."
    }
}
