package com.kanhaji.vaani.ai

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.AudioResampler
import com.kanhaji.vaani.domain.BridgeMode
import com.kanhaji.vaani.model.AudioTestMode
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.testutil.FakeCallAudioBridge
import com.kanhaji.vaani.testutil.FakeLocalMonitor
import com.kanhaji.vaani.testutil.TestDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudioDiagnosticsControllerTest {

    private fun TestScope.createController(
        bridge: FakeCallAudioBridge = FakeCallAudioBridge(),
        monitor: FakeLocalMonitor = FakeLocalMonitor()
    ): Triple<AudioDiagnosticsController, FakeCallAudioBridge, FakeLocalMonitor> {
        val controller = AudioDiagnosticsController(
            audioBridge = bridge,
            localMonitor = monitor,
            dispatchers = TestDispatchers(UnconfinedTestDispatcher(testScheduler))
        )
        return Triple(controller, bridge, monitor)
    }

    @Test
    fun startTxToneTest_opensTxOnlyAndStreams880HzFrames() = runTest {
        val (controller, bridge, _) = createController()

        controller.startTxToneTest()
        runCurrent()

        assertThat(bridge.lastStartMode).isEqualTo(BridgeMode.TX_ONLY)
        assertThat(controller.state.value.activeTest).isEqualTo(AudioTestMode.TX_TONE)
        assertThat(bridge.txChunks48k).hasSize(1)

        advanceTimeBy(45L)
        runCurrent()

        assertThat(bridge.txChunks48k.size).isAtLeast(3)
        assertThat(controller.state.value.txChunks).isAtLeast(3L)

        controller.stop()
        runCurrent()
        assertThat(controller.state.value.activeTest).isEqualTo(AudioTestMode.NONE)
        assertThat(bridge.stopCount).isEqualTo(1)
    }

    @Test
    fun startRxCaptureTest_updatesRmsAndWritesLocalMonitorWhenEnabled() = runTest {
        val (controller, bridge, monitor) = createController()
        val rxFrame = pcm16Constant(160, 1200)

        controller.startRxCaptureTest()
        runCurrent()
        assertThat(bridge.lastStartMode).isEqualTo(BridgeMode.RX_ONLY)

        bridge.emitRx16k(rxFrame)
        assertThat(controller.state.value.rxChunks).isEqualTo(1L)
        assertThat(controller.state.value.rxRms).isEqualTo(1200)
        assertThat(monitor.writtenChunks16k).isEmpty()

        controller.toggleMonitorRxLocally()
        bridge.emitRx16k(rxFrame)
        assertThat(controller.state.value.monitorRxLocally).isTrue()
        assertThat(monitor.monitorEnabled).isTrue()
        assertThat(monitor.writtenChunks16k).hasSize(1)

        controller.stop()
        runCurrent()
        assertThat(monitor.stopCount).isEqualTo(1)
        assertThat(bridge.stopCount).isEqualTo(1)
    }

    @Test
    fun startEchoLoopTest_opensDuplexAndUpsamples16kTo48kOnTx() = runTest {
        val (controller, bridge, _) = createController()
        val rxFrame = pcm16Constant(160, 500)

        controller.startEchoLoopTest()
        runCurrent()
        assertThat(bridge.lastStartMode).isEqualTo(BridgeMode.DUPLEX)

        bridge.emitRx16k(rxFrame)

        assertThat(controller.state.value.rxChunks).isEqualTo(1L)
        assertThat(controller.state.value.txChunks).isEqualTo(1L)
        assertThat(bridge.txChunks48k).hasSize(1)
        assertThat(bridge.txChunks48k.single()).isEqualTo(AudioResampler.upsample16kTo48kMono(rxFrame))

        controller.stop()
        runCurrent()
    }

    @Test
    fun bridgeErrorOrFailure_transitionsToNoneAndSurfacesError() = runTest {
        val bridge = FakeCallAudioBridge()
        val (controller, _, _) = createController(bridge = bridge)

        controller.startRxCaptureTest()
        runCurrent()

        bridge.emitError("PAL stream 11 busy (rc=-22): disable BCR")
        runCurrent()

        assertThat(controller.state.value.activeTest).isEqualTo(AudioTestMode.NONE)
        assertThat(controller.state.value.errorMessage).contains("rc=-22")
        assertThat(bridge.stopCount).isEqualTo(1)

        controller.clearError()
        assertThat(controller.state.value.errorMessage).isNull()

        bridge.startResult = DialerResult.Failure(DialerError.PlatformFailure("root denied"))
        controller.startTxToneTest()
        runCurrent()
        assertThat(controller.state.value.activeTest).isEqualTo(AudioTestMode.NONE)
        assertThat(controller.state.value.errorMessage).isEqualTo("root denied")
    }

    @Test
    fun detachForHandoff_resetsStateWithoutStoppingBridge() = runTest {
        val (controller, bridge, monitor) = createController()

        controller.startRxCaptureTest()
        runCurrent()
        controller.detachForHandoff()
        runCurrent()

        assertThat(controller.state.value.activeTest).isEqualTo(AudioTestMode.NONE)
        assertThat(monitor.stopCount).isEqualTo(1)
        assertThat(bridge.stopCount).isEqualTo(0)
    }

    private fun pcm16Constant(sampleCount: Int, amplitude: Int): ByteArray {
        val out = ByteArray(sampleCount * 2)
        for (i in 0 until sampleCount) {
            out[i * 2] = (amplitude and 0xFF).toByte()
            out[i * 2 + 1] = ((amplitude ushr 8) and 0xFF).toByte()
        }
        return out
    }
}
