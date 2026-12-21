package com.kanhaji.vaani.di

import android.os.SystemClock
import androidx.room.Room
import com.kanhaji.vaani.ai.OkHttpGeminiLiveClient
import com.kanhaji.vaani.ai.scheduling.DryRunMicrophone
import com.kanhaji.vaani.ai.scheduling.ScheduledCallDryRun
import com.kanhaji.vaani.data.scheduling.RoomScheduledCallStore
import com.kanhaji.vaani.data.scheduling.ScheduleDatabase
import com.kanhaji.vaani.domain.assistant.AssistantCallGateway
import com.kanhaji.vaani.domain.scheduling.CallScheduler
import com.kanhaji.vaani.domain.scheduling.ScheduleAlarms
import com.kanhaji.vaani.domain.scheduling.ScheduleAlerts
import com.kanhaji.vaani.domain.scheduling.ScheduledCallStore
import com.kanhaji.vaani.domain.scheduling.ScheduledCallOwnership
import com.kanhaji.vaani.domain.scheduling.ScheduledTelecom
import com.kanhaji.vaani.telecom.scheduling.AndroidScheduleAlarms
import com.kanhaji.vaani.telecom.scheduling.AndroidScheduledTelecom
import com.kanhaji.vaani.telecom.scheduling.ScheduleReminder
import com.kanhaji.vaani.telecom.scheduling.ScheduledCallObserver
import com.kanhaji.vaani.ui.scheduling.ScheduledCallsViewModel
import com.kanhaji.vaani.ui.scheduling.ScheduleRecipientSearchViewModel
import com.kanhaji.core.common.coroutines.AppDispatchers
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val schedulingModule = module {
    single { Room.databaseBuilder(androidContext(), ScheduleDatabase::class.java, ScheduleDatabase.NAME).build() }
    single { com.kanhaji.vaani.telecom.CallOutcomeObserver(get(), get()) }
    single<ScheduledCallStore> { RoomScheduledCallStore(get()) }
    single<ScheduleAlarms> { AndroidScheduleAlarms(androidContext()) }
    single<ScheduleAlerts> { ScheduleReminder(androidContext()) }
    single { ScheduledCallOwnership(SystemClock::elapsedRealtime) }
    single { AndroidScheduledTelecom(androidContext(), get(), get()) }
    single<ScheduledTelecom> { get<AndroidScheduledTelecom>() }
    single<AssistantCallGateway> { com.kanhaji.vaani.telecom.scheduling.AndroidAssistantCallGateway(get(), get()) }
    single { com.kanhaji.vaani.domain.CellularPartyDirectory() }
    single { com.kanhaji.vaani.telecom.scheduling.CallbackCoordinator(get(), get()) }
    single<com.kanhaji.vaani.domain.ContactCallInstructions> {
        com.kanhaji.vaani.data.AndroidContactCallInstructions(androidContext(), get())
    }
    single { com.kanhaji.vaani.ai.LiveCallContextFactory(get(), get(), get(), get(), get(), get()) }
    single { ScheduledCallObserver(androidContext(), get(), get(), get(), get(), get(), get(), get()) }
    single { CallScheduler(get(), get(), get(), get(), System::currentTimeMillis) { get<com.kanhaji.vaani.domain.GeminiSettingsRepository>().config.value.hasApiKey } }
    single { get<ScheduleDatabase>().references() }
    single { com.kanhaji.vaani.data.library.ReferenceLibraryStore(get(), androidContext().contentResolver) }
    viewModel { com.kanhaji.vaani.ui.library.ReferenceLibraryViewModel(get(), get()) }
    single { DryRunMicrophone(androidContext()) }
    single {
        val http = get<OkHttpClient>()
        val dispatchers = get<AppDispatchers>()
        val logger = get<com.kanhaji.vaani.domain.GeminiLogger>()
        ScheduledCallDryRun(get(), androidContext(), get(), get(), get(), get()) { OkHttpGeminiLiveClient(http, dispatchers, logger = logger) }
    }
    viewModel { com.kanhaji.vaani.ui.recents.CallHistoryViewModel(get(), get(), get(), get(), androidContext()) }
    viewModel { ScheduledCallsViewModel(get(), get(), get()) }
    viewModel { ScheduleRecipientSearchViewModel(get()) }
}
