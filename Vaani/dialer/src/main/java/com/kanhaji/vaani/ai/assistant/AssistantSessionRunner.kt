package com.kanhaji.vaani.ai.assistant

import com.kanhaji.vaani.domain.GeminiServerEvent
import java.time.Clock
import kotlinx.coroutines.*

internal suspend fun AssistantLiveSession.runSession(
    clock: Clock,
    references: com.kanhaji.vaani.domain.library.SessionReferences,
    refresh: suspend () -> Unit,
    ready: () -> Unit,
    disconnected: () -> Unit,
    handle: suspend (GeminiServerEvent, CoroutineScope) -> Unit
) = coroutineScope {
    try {
        launch(start = CoroutineStart.UNDISPATCHED) { events.collect { handle(it, this) } }
        launch { refresh() }
        if (connect(clock, references)) {
            enablePlayback()
            ready()
            awaitCancellation()
        } else {
            disconnected()
            coroutineContext.cancelChildren()
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        disconnected()
    } finally {
        close()
    }
}
