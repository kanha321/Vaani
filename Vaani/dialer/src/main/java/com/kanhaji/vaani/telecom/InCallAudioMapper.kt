package com.kanhaji.vaani.telecom

import android.os.Build
import android.os.OutcomeReceiver
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import android.util.Log
import com.kanhaji.vaani.data.VaaniConstants
import com.kanhaji.vaani.model.AudioRoute

class InCallAudioMapper {

    private var currentEndpoint: Any? = null
    private val availableEndpoints = mutableListOf<Any>()
    var isMuted: Boolean = false
        private set

    fun onEndpointsChanged(endpoints: List<CallEndpoint>) {
        synchronized(availableEndpoints) {
            availableEndpoints.clear()
            availableEndpoints.addAll(endpoints)
        }
    }

    fun onEndpointChanged(endpoint: CallEndpoint) {
        currentEndpoint = endpoint
    }

    fun onMuteChanged(muted: Boolean) {
        isMuted = muted
    }

    fun onLegacyAudioState(state: CallAudioState) {
        isMuted = state.isMuted
    }

    @Suppress("DEPRECATION")
    fun resolveActiveRoute(service: InCallService): AudioRoute {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val ep = currentEndpoint as? CallEndpoint
            if (ep != null) return mapEndpointType(ep.endpointType)
        }
        return when (service.callAudioState?.route) {
            CallAudioState.ROUTE_SPEAKER -> AudioRoute.SPEAKER
            CallAudioState.ROUTE_BLUETOOTH -> AudioRoute.BLUETOOTH
            CallAudioState.ROUTE_WIRED_HEADSET -> AudioRoute.WIRED_HEADSET
            else -> AudioRoute.EARPIECE
        }
    }

    @Suppress("DEPRECATION")
    fun resolveAvailableRoutes(service: InCallService): Set<AudioRoute> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val mapped = synchronized(availableEndpoints) {
                availableEndpoints.filterIsInstance<CallEndpoint>().map { mapEndpointType(it.endpointType) }.toSet()
            }
            if (mapped.isNotEmpty()) return mapped
        }
        val mask = service.callAudioState?.supportedRouteMask ?: return setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER)
        return buildSet {
            if ((mask and CallAudioState.ROUTE_EARPIECE) != 0) add(AudioRoute.EARPIECE)
            if ((mask and CallAudioState.ROUTE_SPEAKER) != 0) add(AudioRoute.SPEAKER)
            if ((mask and CallAudioState.ROUTE_BLUETOOTH) != 0) add(AudioRoute.BLUETOOTH)
            if ((mask and CallAudioState.ROUTE_WIRED_HEADSET) != 0) add(AudioRoute.WIRED_HEADSET)
            if (isEmpty()) add(AudioRoute.EARPIECE)
        }
    }

    @Suppress("DEPRECATION")
    fun applyAudioRoute(service: InCallService, route: AudioRoute) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val targetType = when (route) {
                AudioRoute.EARPIECE -> CallEndpoint.TYPE_EARPIECE
                AudioRoute.SPEAKER -> CallEndpoint.TYPE_SPEAKER
                AudioRoute.BLUETOOTH -> CallEndpoint.TYPE_BLUETOOTH
                AudioRoute.WIRED_HEADSET -> CallEndpoint.TYPE_WIRED_HEADSET
            }
            val endpoint = synchronized(availableEndpoints) {
                availableEndpoints.filterIsInstance<CallEndpoint>().firstOrNull { it.endpointType == targetType }
            }
            if (endpoint != null) {
                service.requestCallEndpointChange(
                    endpoint,
                    service.mainExecutor,
                    object : OutcomeReceiver<Void, CallEndpointException> {
                        override fun onResult(result: Void?) = Unit
                        override fun onError(error: CallEndpointException) {
                            Log.w(VaaniConstants.TAG_TELECOM, "Endpoint switch failed: ${error.message}")
                        }
                    }
                )
                return
            }
        }
        val legacyRoute = when (route) {
            AudioRoute.EARPIECE -> CallAudioState.ROUTE_EARPIECE
            AudioRoute.SPEAKER -> CallAudioState.ROUTE_SPEAKER
            AudioRoute.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
            AudioRoute.WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
        }
        service.setAudioRoute(legacyRoute)
    }

    private fun mapEndpointType(type: Int): AudioRoute = when (type) {
        CallEndpoint.TYPE_SPEAKER -> AudioRoute.SPEAKER
        CallEndpoint.TYPE_BLUETOOTH -> AudioRoute.BLUETOOTH
        CallEndpoint.TYPE_WIRED_HEADSET -> AudioRoute.WIRED_HEADSET
        else -> AudioRoute.EARPIECE
    }
}
