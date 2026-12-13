package com.kanhaji.vaani.ai

import androidx.test.platform.app.InstrumentationRegistry
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.*
import com.kanhaji.vaani.model.*
import com.kanhaji.vaani.model.scheduling.ScheduleDraft
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.koin.core.context.GlobalContext
import okhttp3.OkHttpClient
import java.io.File

/** Opt-in integration check uses the Android Keystore credential and never calls Telecom. */
class OutboundLiveProbeTest {
    @Test fun greeting_liveSession_capturesOpeningForReview() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveProbe") == "true")
        val koin = GlobalContext.get()
        val settings = koin.get<GeminiSettingsRepository>()
        val config = settings.config.value
        val key = checkNotNull(settings.readApiKey()) { "Configure a Gemini key first" }
        val draft = ScheduleDraft("", -1, 0, 0, "Asia/Kolkata",
            "Arrange a group project meeting this Saturday between 4 PM and 6 PM.", "", "", "", 1, false)
        val setup = CallActivation.Scheduled(draft).compose(config,
            GeminiSetupConfig(config.modelId, config.thinkingLevel, config.voiceName, "", outbound = true)).withCallTiming()
        val client = OkHttpGeminiLiveClient(OkHttpClient(), koin.get<AppDispatchers>())
        val events = Channel<GeminiServerEvent>(Channel.UNLIMITED)
        val listener = launch(start = CoroutineStart.UNDISPATCHED) { client.events.collect { events.send(it) } }
        val report = StringBuilder("model=${config.modelId}; voice=${config.voiceName}\n")
        report.append("preferences=").append(config.systemPrompt).append("\n")
        try {
            check(client.connect(key, setup) is DialerResult.Success) { "Live connection failed" }
            client.sendClientGreeting("Hello.")
            withTimeout(45_000) {
                while (true) {
                    when (val event = events.receive()) {
                        is GeminiServerEvent.ModelTranscript -> report.append(event.text)
                        is GeminiServerEvent.ServerError -> error("Live server rejected request")
                        is GeminiServerEvent.Disconnected -> error("Live disconnected")
                        GeminiServerEvent.TurnComplete -> break
                        else -> Unit
                    }
                }
            }
        } finally {
            withContext(NonCancellable) { client.disconnect() }
            listener.cancelAndJoin()
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            File(context.cacheDir, "outbound_live_probe.txt").writeText(report.toString())
        }
    }
}
