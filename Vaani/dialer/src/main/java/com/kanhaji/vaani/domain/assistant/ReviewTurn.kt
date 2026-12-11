package com.kanhaji.vaani.domain.assistant

import java.util.UUID

/** The model only gets a reply token on a real user turn following completed playback. */
internal class ReviewTurn {
    private var spoken: String? = null
    private var eligible: Pair<String, String>? = null
    fun delivered(id: String?) { spoken = id }
    fun invalidate() { spoken = null; eligible = null }
    fun begin(id: String?): String? {
        val token = if (id != null && spoken == id) UUID.randomUUID().toString() else null
        eligible = if (id != null && token != null) id to token else null
        spoken = null
        return token
    }
    fun consume(id: String?, token: String?): Boolean {
        if (id == null || token == null || eligible != (id to token)) return false
        invalidate()
        return true
    }
}
