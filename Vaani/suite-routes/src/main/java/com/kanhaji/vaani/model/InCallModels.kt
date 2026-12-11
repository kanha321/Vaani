package com.kanhaji.vaani.model

data class SimAccount(
    val id: String,
    val label: String,
    val slotIndex: Int,
    val subscriptionId: Int? = null
)

enum class AudioRoute {
    EARPIECE,
    SPEAKER,
    BLUETOOTH,
    WIRED_HEADSET
}

enum class ActiveCallPhase {
    SELECT_SIM,
    DIALING,
    RINGING,
    ACTIVE,
    HOLDING,
    DISCONNECTING,
    DISCONNECTED
}

data class ActiveCallState(
    val callId: String,
    val number: String,
    val contactName: String? = null,
    val phase: ActiveCallPhase,
    val connectTimeMs: Long? = null,
    val isMuted: Boolean = false,
    val activeRoute: AudioRoute = AudioRoute.EARPIECE,
    val availableRoutes: Set<AudioRoute> = setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER),
    val simLabel: String? = null,
    val availableSims: List<SimAccount> = emptyList()
)
