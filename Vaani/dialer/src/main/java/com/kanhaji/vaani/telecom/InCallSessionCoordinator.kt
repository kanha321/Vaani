package com.kanhaji.vaani.telecom

import android.content.Intent
import android.content.pm.ServiceInfo
import android.telecom.Call
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.kanhaji.vaani.ai.AiCallSessionOrchestrator
import com.kanhaji.vaani.ai.AudioDiagnosticsController
import com.kanhaji.vaani.ai.AutoAnswerCoordinator
import com.kanhaji.vaani.ai.CallRecorderCoordinator
import com.kanhaji.vaani.data.AndroidSimProvider
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.InCallReducer
import com.kanhaji.vaani.model.ActiveCallPhase

class InCallSessionCoordinator(
    private val service: InCallService,
    private val actionToken: ByteArray,
    private val audioMapper: InCallAudioMapper,
    private val callController: AndroidCallController,
    private val contactsRepository: ContactsRepository,
    private val simProvider: AndroidSimProvider,
    private val notificationHelper: CallNotificationHelper,
    private val aiOrchestrator: AiCallSessionOrchestrator,
    private val audioDiagnostics: AudioDiagnosticsController,
    private val autoAnswerCoordinator: AutoAnswerCoordinator,
    private val recorderCoordinator: CallRecorderCoordinator
) {
    private val connectTimes = HashMap<Call, Long>()
    private var launchedForCall: Call? = null

    fun launchUiIfNeeded(call: Call, activityClass: Class<*>) {
        if (launchedForCall !== call) {
            launchedForCall = call
            service.startActivity(
                Intent(service, activityClass).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                }
            )
        }
    }

    fun recordConnectTimeIfActive(call: Call) {
        if (InCallStateMapper.callStateOf(call) == Call.STATE_ACTIVE) {
            connectTimes.putIfAbsent(call, System.currentTimeMillis())
        }
    }

    fun clearCall(call: Call) {
        connectTimes.remove(call)
        if (launchedForCall === call) launchedForCall = null
    }

    fun primaryCall(): Call? {
        val calls = service.calls
        return calls.firstOrNull { InCallStateMapper.callStateOf(it) == Call.STATE_RINGING }
            ?: calls.firstOrNull { InCallStateMapper.callStateOf(it) != Call.STATE_DISCONNECTED }
            ?: calls.firstOrNull()
    }

    fun handleActionIntent(intent: Intent?, bridge: InCallServiceBridge) {
        val provided = intent?.getByteArrayExtra(CallNotificationHelper.EXTRA_TOKEN) ?: return
        if (!provided.contentEquals(actionToken)) return
        when (intent.action) {
            CallNotificationHelper.ACTION_ANSWER -> bridge.answer()
            CallNotificationHelper.ACTION_DECLINE -> bridge.rejectOrDisconnect()
            CallNotificationHelper.ACTION_TOGGLE_MUTE -> bridge.applyMuted(!audioMapper.isMuted)
            CallNotificationHelper.ACTION_TOGGLE_SPEAKER -> {
                val next = InCallReducer.nextSpeakerToggleRoute(
                    audioMapper.resolveActiveRoute(service),
                    audioMapper.resolveAvailableRoutes(service)
                )
                bridge.applyRoute(next)
            }
        }
    }

    fun answerCall() {
        service.calls.firstOrNull { InCallStateMapper.callStateOf(it) == Call.STATE_RINGING }
            ?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun rejectOrDisconnect() {
        val ringing = service.calls.firstOrNull { InCallStateMapper.callStateOf(it) == Call.STATE_RINGING }
        if (ringing != null) {
            ringing.reject(Call.REJECT_REASON_DECLINED)
            return
        }
        primaryCall()?.disconnect()
    }

    fun toggleHold() {
        val call = primaryCall() ?: return
        when (InCallStateMapper.callStateOf(call)) {
            Call.STATE_ACTIVE -> call.hold()
            Call.STATE_HOLDING -> call.unhold()
        }
    }

    fun selectSimAccount(simId: String) {
        val call = service.calls.firstOrNull {
            InCallStateMapper.callStateOf(it) == Call.STATE_SELECT_PHONE_ACCOUNT
        } ?: return
        val handle = simProvider.findPhoneAccountHandle(simId) ?: return
        call.phoneAccountSelected(handle, false)
    }

    fun syncStateAndForeground() {
        val call = primaryCall()
        if (call == null) {
            autoAnswerCoordinator.onNoCalls(); aiOrchestrator.stopSession()
            audioDiagnostics.stop(); recorderCoordinator.onCallStateChanged(null)
            callController.updateActiveCall(null)
            service.stopForeground(InCallService.STOP_FOREGROUND_REMOVE)
            return
        }
        val state = InCallStateMapper.toActiveCallState(
            call = call,
            connectTimeMs = connectTimes[call],
            contactsRepository = contactsRepository,
            simProvider = simProvider,
            isMuted = audioMapper.isMuted,
            activeRoute = audioMapper.resolveActiveRoute(service),
            availableRoutes = audioMapper.resolveAvailableRoutes(service)
        )
        callController.updateActiveCall(state)
        val hasOtherCall = service.calls.any {
            it !== call && InCallStateMapper.callStateOf(it) != Call.STATE_DISCONNECTED
        }
        autoAnswerCoordinator.onCallStateUpdated(state, hasOtherCall)
        recorderCoordinator.onCallStateChanged(state)
        if (state.phase != ActiveCallPhase.DISCONNECTED) {
            service.startForeground(
                VaaniConstants.CALL_NOTIFICATION_ID,
                notificationHelper.buildNotification(state),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            )
        } else {
            aiOrchestrator.stopSession()
            audioDiagnostics.stop()
            service.stopForeground(InCallService.STOP_FOREGROUND_REMOVE)
        }
    }
}
