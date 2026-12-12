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
    class Immediate(task: ScheduleDraft) : Outbound("The user just asked you to call now about this task.", task)
    class Scheduled(task: ScheduleDraft) : Outbound("The user previously arranged this call for this time.", task)

    fun setup(config: GeminiConfig, call: ActiveCallState): GeminiSetupConfig {
        val base = TranscriptReducer.buildSetupConfig(config, call)
        val instruction = if (this is Outbound) OutboundPrompt.build(task) else base.systemInstruction
        return base.copy(
            modelId = if (this is Outbound && base.modelId.contains("translate")) GeminiConfig.DEFAULT_MODEL else base.modelId,
            systemInstruction = """$instruction
                |Why you joined: $reason
                |Use this context throughout the call. Answer what was said, in the speaker's language.
                |Never invent why the user did not answer. Do not volunteer an AI introduction.
                |If asked, identify yourself truthfully as Vaani, the user's AI assistant. Never impersonate the user.
            """.trimMargin()
        )
    }

    fun opening(): String = when (this) {
        Unanswered, Delegated -> "The line is connected. Respond to the caller if they spoke, otherwise greet them naturally using your call context."
        Handoff -> "Respond to what you heard, or briefly offer help if the line is silent."
        is Outbound -> "Respond naturally and begin with the saved task."
    }
}
