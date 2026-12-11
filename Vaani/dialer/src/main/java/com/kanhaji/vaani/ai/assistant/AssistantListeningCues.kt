package com.kanhaji.vaani.ai.assistant

internal class AssistantListeningCues(private val play: (opening: Boolean) -> Unit) {
    private var opened = false
    private var finished = false

    fun ready() {
        if (opened || finished) return
        opened = true
        play(true)
    }

    fun ended() {
        if (finished) return
        finished = true
        if (opened) play(false)
    }
}
