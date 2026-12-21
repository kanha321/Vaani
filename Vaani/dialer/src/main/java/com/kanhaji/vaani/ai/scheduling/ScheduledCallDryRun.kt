package com.kanhaji.vaani.ai.scheduling

import com.kanhaji.vaani.ai.LiveCallContext
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.kanhaji.vaani.ai.assistant.AssistantPlayback
import com.kanhaji.vaani.ai.OkHttpGeminiLiveClient
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.CallActivation
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex

internal class ScheduledCallDryRun(
    private val settings: GeminiSettingsRepository,
    context: Context,
    private val microphone: DryRunMicrophone,
    private val transcripts: com.kanhaji.vaani.domain.CallTranscriptRepository,
    private val library: com.kanhaji.vaani.data.library.ReferenceLibraryStore,
    private val instructions: com.kanhaji.vaani.domain.ContactCallInstructions,
    private val clientFactory: () -> OkHttpGeminiLiveClient
) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val telephony = context.getSystemService(TelephonyManager::class.java)
    private val rehearsalLock = Mutex()

    suspend fun run(activation: CallActivation, contactKey: String? = null, onListening: () -> Unit): String {
        if (!rehearsalLock.tryLock()) return "A practice call is already running."
        try {
            return rehearse(activation, contactKey, onListening)
        } catch (failure: com.kanhaji.vaani.domain.library.ReferenceAccessException) {
            return failure.message.orEmpty()
        } finally {
            rehearsalLock.unlock()
        }
    }

    private suspend fun rehearse(activation: CallActivation, contactKey: String?, onListening: () -> Unit): String {
        val key = settings.readApiKey() ?: return "Add a Gemini API key in Settings."
        val config = settings.config.value
        val references = library.forCalls(config)
        val context = LiveCallContext(
            null, activation, config, historyAvailable = activation is CallActivation.Callback,
            readHistory = { """{"conversations":[{"turns":[{"speaker":"caller","text":"Please ask about the project when we next speak."}]}]}""" },
            recordOutcome = { _, _, _ -> true },
            contactInstruction = if (contactKey != null) instructions.forContact(contactKey)
                else practiceParty(activation)?.let { instructions.forParty(it) }
        )
        val client = clientFactory()
        val speaker = audioManager.availableCommunicationDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        }
        var changedMode = false
        val playback = AssistantPlayback(AudioAttributes.USAGE_VOICE_COMMUNICATION, speaker, startBufferMs = 120)
        var usingSpeaker = false
        var endedByVaani = false
        val transcript = PracticeTranscript()
        try {
            val configured = context.setup(references)
            val connection = withTimeoutOrNull(10_000) { client.connect(key, configured) }
            if (connection !is DialerResult.Success) return "Could not connect to Vaani Live."
            if (speaker == null) return "The phone loudspeaker is unavailable."
            if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                changedMode = true
            }
            usingSpeaker = audioManager.setCommunicationDevice(speaker)
            if (!usingSpeaker) return "Could not select the phone loudspeaker."
            playback.start()
            Log.d("VaaniReference", "practice started referencesEnabled=${configured.referenceLibrary}")
            onListening()
            return runPracticeCallRelay(client, activation, microphone, playback, transcript, references, context) {
                endedByVaani = true
            }
        } finally {
            withContext(NonCancellable) {
                try {
                    playback.stopAndWait()
                    client.disconnect()
                } finally {
                    try { transcript.save(transcripts, endedByVaani) } finally {
                    if (usingSpeaker) audioManager.clearCommunicationDevice()
                    if (changedMode) {
                        audioManager.mode = AudioManager.MODE_NORMAL
                    }
                    }
                }
            }
        }
    }

    private fun practiceParty(activation: CallActivation): com.kanhaji.vaani.domain.CellularParty? {
        val draft = (activation as? CallActivation.Outbound)?.task ?: return null
        if (draft.subscriptionId < 0 || draft.number.isBlank()) return null
        val region = runCatching { telephony?.createForSubscriptionId(draft.subscriptionId)?.simCountryIso }
            .getOrNull().orEmpty().uppercase(java.util.Locale.ROOT)
        val number = PhoneNumberUtils.formatNumberToE164(draft.number, region) ?: return null
        return com.kanhaji.vaani.domain.CellularParty(number, region, incoming = false)
    }
}
