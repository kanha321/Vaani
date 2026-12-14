package com.kanhaji.vaani.telecom

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.kanhaji.vaani.data.AndroidSimProvider
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.ActiveCallState
import com.kanhaji.vaani.model.AudioRoute
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SimAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AndroidCallController(
    private val context: Context,
    private val simProvider: AndroidSimProvider
) : CallController {

    private val _callState = MutableStateFlow<ActiveCallState?>(null)
    override val callState: StateFlow<ActiveCallState?> = _callState.asStateFlow()

    private val _availableSims = MutableStateFlow<List<SimAccount>>(emptyList())
    override val availableSims: StateFlow<List<SimAccount>> = _availableSims.asStateFlow()

    override fun refreshSims() {
        _availableSims.value = simProvider.getSimAccounts()
    }

    fun updateActiveCall(state: ActiveCallState?) {
        _callState.value = state
    }

    override fun placeCall(number: String, simId: String?): DialerResult<Unit> {
        val cleaned = PhoneNumberUtils.normalizeDialInput(number)
        if (cleaned.isBlank()) return DialerResult.Failure(DialerError.EmptyNumber)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return DialerResult.Failure(DialerError.MissingPermission)
        }
        val telecomManager = context.getSystemService(TelecomManager::class.java)
            ?: return DialerResult.Failure(DialerError.PlatformFailure("TelecomManager unavailable"))

        return runCatching {
            val uri = Uri.fromParts("tel", cleaned, null)
            val extras = Bundle().apply {
                simProvider.findPhoneAccountHandle(simId)?.let { handle ->
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
            }
            telecomManager.placeCall(uri, extras)
        }.fold(
            onSuccess = { DialerResult.Success(Unit) },
            onFailure = { error ->
                Log.w(VaaniConstants.TAG_TELECOM, "placeCall failed", error)
                DialerResult.Failure(DialerError.PlatformFailure(error.message ?: "Unable to place call"))
            }
        )
    }

    override suspend fun answerForVaani(callId: String): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
        InCallBridgeRegistry.activeBridge?.answerForVaani(callId) ?: false
    }

    override fun answer() {
        InCallBridgeRegistry.activeBridge?.answer()
    }

    override fun rejectOrDisconnect() {
        InCallBridgeRegistry.activeBridge?.rejectOrDisconnect()
    }

    override fun toggleMute() {
        val currentMuted = _callState.value?.isMuted ?: false
        setMuted(!currentMuted)
    }

    override fun setMuted(muted: Boolean) {
        InCallBridgeRegistry.activeBridge?.applyMuted(muted)
    }

    override fun toggleHold() {
        InCallBridgeRegistry.activeBridge?.toggleHold()
    }

    override fun setAudioRoute(route: AudioRoute) {
        InCallBridgeRegistry.activeBridge?.applyRoute(route)
    }

    override fun playDtmf(digit: Char) {
        InCallBridgeRegistry.activeBridge?.playDtmf(digit)
    }

    override fun stopDtmf() {
        InCallBridgeRegistry.activeBridge?.stopDtmf()
    }

    override fun selectSimAccount(simId: String) {
        InCallBridgeRegistry.activeBridge?.selectSimAccount(simId)
    }
}
