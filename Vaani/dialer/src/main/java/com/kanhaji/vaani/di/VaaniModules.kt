package com.kanhaji.vaani.di

import com.kanhaji.vaani.ai.AiCallSessionOrchestrator
import com.kanhaji.vaani.ai.AudioDiagnosticsController
import com.kanhaji.vaani.ai.AutoAnswerCoordinator
import com.kanhaji.vaani.ai.CallRecorderCoordinator
import com.kanhaji.vaani.ai.AndroidGeminiLogger
import com.kanhaji.vaani.ai.LocalAudioMonitor
import com.kanhaji.vaani.ai.OkHttpGeminiLiveClient
import com.kanhaji.vaani.data.AndroidCallLogRepository
import com.kanhaji.vaani.data.AndroidContactsRepository
import com.kanhaji.vaani.data.AndroidSimProvider
import com.kanhaji.vaani.data.FileCallTranscriptRepository
import com.kanhaji.vaani.data.KSafeGeminiSettingsRepository
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CellularBridgeInstaller
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiLogger
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.LocalMonitor
import com.kanhaji.vaani.telecom.AndroidCallController
import com.kanhaji.vaani.telecom.AndroidDialerRoleChecker
import com.kanhaji.vaani.telecom.RootCallAudioBridge
import com.kanhaji.vaani.telecom.RootCellularBridgeInstaller
import com.kanhaji.vaani.ui.home.DialerHomeViewModel
import com.kanhaji.vaani.ui.incall.InCallViewModel
import com.kanhaji.vaani.ui.keypad.KeypadViewModel
import com.kanhaji.vaani.ui.recents.RecentsViewModel
import com.kanhaji.vaani.ui.recordings.CallAudioPlayer
import com.kanhaji.vaani.ui.recordings.RecordingsViewModel
import com.kanhaji.vaani.ui.settings.VaaniSettingsViewModel
import com.kanhaji.vaani.ui.settings.BridgeSetupViewModel
import com.kanhaji.vaani.ui.transcripts.TranscriptHistoryViewModel
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val vaaniDataModule = module {
    single { AndroidSimProvider(androidContext()) }
    single<ContactsRepository> {
        AndroidContactsRepository(androidContext(), androidContext().contentResolver, get())
    }
    single<CallLogRepository> {
        AndroidCallLogRepository(androidContext(), androidContext().contentResolver, get(), get(), get(), get(), get())
    }
    single<GeminiSettingsRepository> { KSafeGeminiSettingsRepository(get()) }
    single<CallTranscriptRepository> {
        FileCallTranscriptRepository(File(androidContext().filesDir, "vaani_call_transcripts.json"), get())
    }
    single<CallRecordingRepository> {
        com.kanhaji.vaani.data.RoomRecordingRepository(androidContext(), get(), get(), get())
    }
}

val vaaniAiModule = module {
    single {
        OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }
    single<GeminiLogger> { AndroidGeminiLogger() }
    factory<GeminiLiveClient> { OkHttpGeminiLiveClient(get(), get(), logger = get()) }
    single<LocalMonitor> { LocalAudioMonitor() }
    single { CallRecorderCoordinator(get(), get(), get(), get(), logger = get()) }
    single {
        val library = get<com.kanhaji.vaani.data.library.ReferenceLibraryStore>()
        val koin = getKoin()
        AiCallSessionOrchestrator(get(), get(), get(), { koin.get<GeminiLiveClient>() }, get(), get(), logger = get(),
            transcriptRepository = get(), recorderCoordinator = get(), callReferences = library::forCalls, contextFactory = get())
    }
    single { AudioDiagnosticsController(get(), get(), get(), logger = get()) }
    single { AutoAnswerCoordinator(get(), get(), get(), get(), logger = get()) }
}

val vaaniTelecomModule = module {
    single<DialerRoleChecker> { AndroidDialerRoleChecker(androidContext()) }
    single { AndroidCallController(androidContext(), get()) }
    single<CallController> { get<AndroidCallController>() }
    single<CallAudioBridge> { RootCallAudioBridge(get()) }
    single<CellularBridgeInstaller> { RootCellularBridgeInstaller(androidContext(), get(), get()) }
}

val vaaniViewModelModule = module {
    viewModel { DialerHomeViewModel(get(), get(), get(), get(), get()) }
    viewModel { KeypadViewModel(get(), get()) }
    viewModel { RecentsViewModel(get(), get(), get(), get()) { CallAudioPlayer(it, getOrNull()) } }
    viewModel { InCallViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { VaaniSettingsViewModel(get()) }
    viewModel { BridgeSetupViewModel(get()) }
    viewModel { TranscriptHistoryViewModel(get()) }
    viewModel { RecordingsViewModel(get()) { CallAudioPlayer(it, getOrNull()) } }
}

val vaaniModules = listOf(
    vaaniDataModule,
    vaaniAiModule,
    vaaniTelecomModule,
    vaaniViewModelModule,
    schedulingModule,
    assistantModule
)
