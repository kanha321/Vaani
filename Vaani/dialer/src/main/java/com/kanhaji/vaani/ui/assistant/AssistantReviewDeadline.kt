package com.kanhaji.vaani.ui.assistant

import kotlinx.coroutines.*

internal class AssistantReviewDeadline {
    private var timer: Job? = null
    private var revision: String? = null
    private var rearm: (() -> Job)? = null
    private var ready = false

    fun cancel() {
        timer?.cancel()
        revision = null
        rearm = null
        ready = false
    }

    fun microphoneReady(id: String?) {
        if (id == null || id != revision || ready) return
        ready = true
        timer?.cancel()
        timer = rearm?.invoke()
    }

    fun speechStarted(id: String?) {
        if (id != null && id == revision) {
            timer?.cancel()
            ready = false
        }
    }

    fun start(scope: CoroutineScope, revision: String?, expire: (String) -> Unit) {
        cancel()
        if (revision == null) return
        this.revision = revision
        rearm = {
            scope.launch {
                delay(8000)
                cancelDeadlineAndExpire(revision, expire)
            }
        }
        timer = rearm?.invoke()
    }

    private fun cancelDeadlineAndExpire(id: String, expire: (String) -> Unit) {
        if (id != revision) return
        cancel()
        expire(id)
    }
}
