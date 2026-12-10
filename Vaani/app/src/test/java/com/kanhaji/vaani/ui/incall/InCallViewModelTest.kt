package com.kanhaji.vaani.ui.incall

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AudioRoute
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InCallViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun onAudioButtonClicked_twoRoutes_togglesBetweenEarpieceAndSpeaker() = runTest {
        // Arrange
        val controller = FakeCallController().apply {
            setActiveCall(
                ActiveCallState(
                    callId = "c1",
                    number = "9876543210",
                    phase = ActiveCallPhase.ACTIVE,
                    activeRoute = AudioRoute.EARPIECE,
                    availableRoutes = setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER)
                )
            )
        }
        val vm = InCallViewModel(controller) { 10_000L }

        // Act
        vm.onAudioButtonClicked()

        // Assert
        assertThat(controller.selectedRoute).isEqualTo(AudioRoute.SPEAKER)
    }

    @Test
    fun onAudioButtonClicked_threeRoutes_opensRouteSelectionDialog() = runTest {
        // Arrange
        val controller = FakeCallController().apply {
            setActiveCall(
                ActiveCallState(
                    callId = "c1",
                    number = "9876543210",
                    phase = ActiveCallPhase.ACTIVE,
                    activeRoute = AudioRoute.EARPIECE,
                    availableRoutes = setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER, AudioRoute.BLUETOOTH)
                )
            )
        }
        val vm = InCallViewModel(controller) { 10_000L }

        // Act & Assert
        vm.uiState.test {
            awaitItem()
            vm.onAudioButtonClicked()
            val state = expectMostRecentItem()
            assertThat(state.showAudioRouteDialog).isTrue()
        }
    }

    @Test
    fun pressDtmf_validDigit_appendsDigitAndForwardsToController() = runTest {
        // Arrange
        val controller = FakeCallController()
        val vm = InCallViewModel(controller) { 10_000L }

        // Act & Assert
        vm.uiState.test {
            awaitItem()
            vm.pressDtmf('5')
            val state = expectMostRecentItem()
            assertThat(state.dtmfDigits).isEqualTo("5")
            assertThat(controller.dtmfPlayed).containsExactly('5')
        }
    }
}
