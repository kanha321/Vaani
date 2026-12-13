package com.kanhaji.vaani.ai

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.GeminiServerEvent
import com.kanhaji.vaani.domain.GeminiSetupConfig
import com.kanhaji.vaani.model.DialerResult
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString.Companion.encodeUtf8
import org.junit.After
import org.junit.Before
import org.junit.Test

class OkHttpGeminiLiveClientTest {

    private lateinit var server: MockWebServer
    private val realDispatchers = object : AppDispatchers {
        override val io = Dispatchers.IO
        override val default = Dispatchers.Default
        override val main = Dispatchers.Default
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    @Test
    fun connectAndStream_sendsSetupAndParsesBinaryAudioAndInterruptEvents() = runBlocking {
        val setupFuture = CompletableFuture<String>()
        val audioPayload = Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3, 4))
        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    setupFuture.complete(text)
                    webSocket.send("""{"setupComplete":{}}""")
                    webSocket.send(
                        """{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"$audioPayload"}}]}}}"""
                            .encodeUtf8()
                    )
                    webSocket.send(
                        """{"serverContent":{"interrupted":true,"turnComplete":true}}"""
                            .encodeUtf8()
                    )
                }
            })
        )

        val wsUrl = server.url("/ws").toString()
        val client = OkHttpGeminiLiveClient(OkHttpClient(), realDispatchers, wsUrl)

        client.events.test {
            val result = client.connect(
                apiKey = "secret-key",
                setup = GeminiSetupConfig("gemini-4-live", "MINIMAL", "Puck", "Be polite")
            )
            assertThat(result).isEqualTo(DialerResult.Success(Unit))
            assertThat(setupFuture.get(2, TimeUnit.SECONDS)).contains("models/gemini-4-live")

            assertThat(awaitItem()).isEqualTo(GeminiServerEvent.SetupComplete)
            val audio = awaitItem() as GeminiServerEvent.AudioChunk24k
            assertThat(audio.pcm24k).isEqualTo(byteArrayOf(1, 2, 3, 4))
            assertThat(awaitItem()).isEqualTo(GeminiServerEvent.Interrupted)
            assertThat(awaitItem()).isEqualTo(GeminiServerEvent.TurnComplete)

            client.disconnect()
            cancelAndIgnoreRemainingEvents()
        }
    }
    @Test
    fun goAway_withoutResumptionHandle_doesNotStartFreshCall() = runBlocking {
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                webSocket.send("""{"setupComplete":{}}""")
                webSocket.send("""{"goAway":{"timeLeft":"30s"}}""")
            }
        }))
        val client = OkHttpGeminiLiveClient(OkHttpClient(), realDispatchers, server.url("/ws").toString())
        client.events.test {
            val setup = GeminiSetupConfig("gemini-4-live", "MINIMAL", "Puck", "Be polite")
            assertThat(client.connect("test-key", setup)).isEqualTo(DialerResult.Success(Unit))
            assertThat(awaitItem()).isEqualTo(GeminiServerEvent.SetupComplete)
            assertThat(awaitItem()).isEqualTo(GeminiServerEvent.GoAway("30s"))

            assertThat(server.takeRequest(1, TimeUnit.SECONDS)).isNotNull()
            assertThat(server.takeRequest(250, TimeUnit.MILLISECONDS)).isNull()
            client.disconnect()
            cancelAndIgnoreRemainingEvents()
        }
    }

}
