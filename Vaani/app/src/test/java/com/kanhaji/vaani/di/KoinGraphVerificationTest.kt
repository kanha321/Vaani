package com.kanhaji.vaani.di

import android.content.ContentResolver
import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.core.storage.provider.KSafeProvider
import com.kanhaji.vaani.ai.AiCallSessionOrchestrator
import com.kanhaji.vaani.ai.AudioDiagnosticsController
import com.kanhaji.vaani.ai.AutoAnswerCoordinator
import com.kanhaji.vaani.ai.CallRecorderCoordinator
import com.kanhaji.vaani.data.ContactExtrasReader
import com.kanhaji.vaani.domain.CallAudioBridge
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.domain.GeminiLiveClient
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.LocalMonitor
import com.kanhaji.vaani.domain.SmsRepository
import com.kanhaji.vaani.testutil.FakeCallAudioBridge
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeCallLogRepository
import com.kanhaji.vaani.testutil.FakeCallRecordingRepository
import com.kanhaji.vaani.testutil.FakeCallTranscriptRepository
import com.kanhaji.vaani.testutil.FakeContactsRepository
import com.kanhaji.vaani.testutil.FakeDialerRoleChecker
import com.kanhaji.vaani.testutil.FakeGeminiLiveClient
import com.kanhaji.vaani.testutil.FakeGeminiSettingsRepository
import com.kanhaji.vaani.testutil.FakeLocalMonitor
import com.kanhaji.vaani.testutil.MainDispatcherRule
import com.kanhaji.vaani.testutil.TestDispatchers
import com.kanhaji.vaani.ui.contacts.ContactsViewModel
import com.kanhaji.vaani.ui.contacts.detail.ContactDetailViewModel
import com.kanhaji.vaani.ui.contacts.edit.ContactEditViewModel
import com.kanhaji.vaani.ui.home.DialerHomeViewModel
import com.kanhaji.vaani.ui.incall.InCallViewModel
import com.kanhaji.vaani.ui.keypad.KeypadViewModel
import com.kanhaji.vaani.ui.messages.SmsThreadViewModel
import com.kanhaji.vaani.ui.recents.RecentsViewModel
import com.kanhaji.vaani.ui.recordings.RecordingsViewModel
import com.kanhaji.vaani.ui.settings.VaaniSettingsViewModel
import com.kanhaji.vaani.ui.transcripts.TranscriptHistoryViewModel
import org.junit.Rule
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.verify

class KoinGraphVerificationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun vaaniModules_verify_hasNoMissingDependencies() {
        val fullTestModule = module {
            includes(vaaniDataModule, vaaniAiModule, vaaniTelecomModule, vaaniViewModelModule)
        }

        fullTestModule.verify(
            extraTypes = listOf(
                Context::class,
                ContentResolver::class,
                AppDispatchers::class,
                KSafeProvider::class
            )
        )
    }

    @Test
    fun vaaniViewModelModule_withFakeDependencies_resolvesAllViewModels() {
        val dispatchers = TestDispatchers(mainDispatcherRule.testDispatcher)
        val fakeDepsModule = module {
            single<AppDispatchers> { dispatchers }
            single<ContactsRepository> { FakeContactsRepository() }
            single<CallLogRepository> { FakeCallLogRepository() }
            single<CallController> { FakeCallController() }
            single<DialerRoleChecker> { FakeDialerRoleChecker() }
            single<GeminiSettingsRepository> { FakeGeminiSettingsRepository() }
            single<CallAudioBridge> { FakeCallAudioBridge() }
            single<GeminiLiveClient> { FakeGeminiLiveClient() }
            single<LocalMonitor> { FakeLocalMonitor() }
            single<CallTranscriptRepository> { FakeCallTranscriptRepository() }
            single<CallRecordingRepository> { FakeCallRecordingRepository() }
            single<ContactExtrasReader> { ContactExtrasReader.Empty }
            single<ContactWriteRepository> { ContactWriteRepository.NoOp }
            single<SmsRepository> { SmsRepository.NoOp }
            single { CallRecorderCoordinator(get(), get(), get(), get()) }
            single { AiCallSessionOrchestrator(get(), get(), get(), get(), get(), get()) }
            single { AudioDiagnosticsController(get(), get(), get()) }
            single { AutoAnswerCoordinator(get(), get(), get(), get()) }
        }

        val koinApp = koinApplication {
            modules(fakeDepsModule, vaaniViewModelModule)
        }
        val koin = koinApp.koin

        assertThat(koin.get<DialerHomeViewModel>()).isNotNull()
        assertThat(koin.get<KeypadViewModel>()).isNotNull()
        assertThat(koin.get<RecentsViewModel>()).isNotNull()
        assertThat(koin.get<ContactsViewModel>()).isNotNull()
        assertThat(koin.get<ContactDetailViewModel>()).isNotNull()
        assertThat(koin.get<ContactEditViewModel>()).isNotNull()
        assertThat(koin.get<SmsThreadViewModel>()).isNotNull()
        assertThat(koin.get<InCallViewModel>()).isNotNull()
        assertThat(koin.get<VaaniSettingsViewModel>()).isNotNull()
        assertThat(koin.get<TranscriptHistoryViewModel>()).isNotNull()
        assertThat(koin.get<RecordingsViewModel>()).isNotNull()
        koinApp.close()
    }
}
