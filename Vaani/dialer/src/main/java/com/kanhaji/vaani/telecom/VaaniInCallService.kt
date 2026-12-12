package com.kanhaji.vaani.telecom

import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import com.kanhaji.vaani.ai.AiCallSessionOrchestrator
import com.kanhaji.vaani.ai.AudioDiagnosticsController
import com.kanhaji.vaani.ai.AutoAnswerCoordinator
import com.kanhaji.vaani.ai.CallRecorderCoordinator
import com.kanhaji.vaani.data.AndroidSimProvider
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.AudioRoute
import com.kanhaji.vaani.telecom.scheduling.ScheduledCallObserver
import com.kanhaji.vaani.ui.incall.InCallActivity
import kotlin.random.Random
import org.koin.android.ext.android.inject

class VaaniInCallService : InCallService(), InCallServiceBridge {
    private val callController: AndroidCallController by inject()
    private val contactsRepository: ContactsRepository by inject()
    private val simProvider: AndroidSimProvider by inject()
    private val aiOrchestrator: AiCallSessionOrchestrator by inject()
    private val audioDiagnostics: AudioDiagnosticsController by inject()
    private val autoAnswerCoordinator: AutoAnswerCoordinator by inject()
    private val recorderCoordinator: CallRecorderCoordinator by inject()
    private val scheduledCalls: ScheduledCallObserver by inject()
    private val outcomes: CallOutcomeObserver by inject()
    private val audioMapper = InCallAudioMapper()
    private lateinit var coordinator: InCallSessionCoordinator
    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            outcomes.update(call)
            coordinator.recordConnectTimeIfActive(call)
            coordinator.syncStateAndForeground()
        }
        override fun onDetailsChanged(call: Call, details: Call.Details) {
            coordinator.syncStateAndForeground()
            scheduledCalls.onDetails(details)
        }
        override fun onCallDestroyed(call: Call) {
            coordinator.clearCall(call)
            coordinator.syncStateAndForeground()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val token = Random.nextBytes(32)
        coordinator = InCallSessionCoordinator(
            service = this,
            actionToken = token,
            audioMapper = audioMapper,
            callController = callController,
            contactsRepository = contactsRepository,
            simProvider = simProvider,
            notificationHelper = CallNotificationHelper(this, token),
            aiOrchestrator = aiOrchestrator,
            audioDiagnostics = audioDiagnostics,
            autoAnswerCoordinator = autoAnswerCoordinator,
            recorderCoordinator = recorderCoordinator
        )
        InCallBridgeRegistry.activeBridge = this
    }

    override fun onDestroy() {
        if (InCallBridgeRegistry.activeBridge === this) InCallBridgeRegistry.activeBridge = null
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        coordinator.handleActionIntent(intent, this)
        return START_NOT_STICKY
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        if (InCallStateMapper.callStateOf(call) != Call.STATE_RINGING && PhoneNumberUtils.isUssdCode(number)) {
            return
        }
        call.registerCallback(callCallback)
        outcomes.update(call)
        coordinator.recordConnectTimeIfActive(call)
        coordinator.syncStateAndForeground()
        scheduledCalls.onDetails(call.details)
        coordinator.launchUiIfNeeded(call, InCallActivity::class.java)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        outcomes.removed(call)
        call.unregisterCallback(callCallback)
        coordinator.clearCall(call)
        coordinator.syncStateAndForeground()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        if (audioState != null) {
            audioMapper.onLegacyAudioState(audioState)
            coordinator.syncStateAndForeground()
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        audioMapper.onEndpointChanged(callEndpoint)
        coordinator.syncStateAndForeground()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        audioMapper.onEndpointsChanged(availableEndpoints)
        coordinator.syncStateAndForeground()
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        audioMapper.onMuteChanged(isMuted)
        coordinator.syncStateAndForeground()
    }

    override fun answer() = coordinator.answerCall()
    override fun rejectOrDisconnect() = coordinator.rejectOrDisconnect()

    override fun applyMuted(muted: Boolean) {
        super.setMuted(muted)
        audioMapper.onMuteChanged(muted)
        coordinator.syncStateAndForeground()
    }

    override fun applyRoute(route: AudioRoute) = audioMapper.applyAudioRoute(this, route)

    override fun toggleHold() = coordinator.toggleHold()

    override fun playDtmf(digit: Char) {
        coordinator.primaryCall()?.playDtmfTone(digit)
    }

    override fun stopDtmf() {
        coordinator.primaryCall()?.stopDtmfTone()
    }

    override fun selectSimAccount(simId: String) = coordinator.selectSimAccount(simId)
}
