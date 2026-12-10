package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AutoAnswerScope
import com.kanhaji.vaani.model.GeminiConfig

object AutoAnswerPolicy {

    fun shouldAutoAnswer(
        call: ActiveCallState?,
        config: GeminiConfig,
        hasOtherActiveCall: Boolean,
        isDismissed: Boolean
    ): Boolean {
        if (call == null || call.phase != ActiveCallPhase.RINGING) return false
        if (!config.autoAnswerEnabled || !config.hasApiKey) return false
        if (hasOtherActiveCall || isDismissed) return false
        return matchesScope(config.autoAnswerScope, call)
    }

    fun matchesScope(scope: AutoAnswerScope, call: ActiveCallState): Boolean = when (scope) {
        AutoAnswerScope.ALL -> true
        AutoAnswerScope.CONTACTS_ONLY -> !call.contactName.isNullOrBlank()
        AutoAnswerScope.UNKNOWN_ONLY -> call.contactName.isNullOrBlank()
    }
}
