package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.AudioRoute
import org.junit.Test

class InCallReducerTest {

    @Test
    fun elapsedSeconds_withValidConnectTime_returnsNonNegativeSeconds() {
        // Arrange & Act
        val elapsed = InCallReducer.elapsedSeconds(connectTimeMs = 1_000L, nowMs = 66_500L)

        // Assert
        assertThat(elapsed).isEqualTo(65L)
    }

    @Test
    fun nextSpeakerToggleRoute_whenSpeakerAndBluetoothAvailable_returnsBluetooth() {
        // Arrange
        val available = setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER, AudioRoute.BLUETOOTH)

        // Act
        val next = InCallReducer.nextSpeakerToggleRoute(AudioRoute.SPEAKER, available)

        // Assert
        assertThat(next).isEqualTo(AudioRoute.BLUETOOTH)
    }

    @Test
    fun nextSpeakerToggleRoute_whenEarpieceActive_returnsSpeaker() {
        // Arrange
        val available = setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER)

        // Act
        val next = InCallReducer.nextSpeakerToggleRoute(AudioRoute.EARPIECE, available)

        // Assert
        assertThat(next).isEqualTo(AudioRoute.SPEAKER)
    }
}
