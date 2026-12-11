package com.kanhaji.vaani.di

import com.kanhaji.vaani.ai.assistant.AssistantPlayback
import com.kanhaji.vaani.ai.OkHttpGeminiLiveClient
import com.kanhaji.vaani.ai.assistant.AssistantLiveSession
import com.kanhaji.vaani.ai.assistant.AssistantSpeech
import com.kanhaji.vaani.ui.assistant.AssistantViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val assistantModule = module {
    single { get<com.kanhaji.vaani.data.scheduling.ScheduleDatabase>().resolution() }
    single(createdAtStart = true) { com.kanhaji.vaani.data.assistant.AssistantContactDirectory(get(), get(), get()) }
    viewModel { com.kanhaji.vaani.ui.settings.AliasViewModel(get(), get()) }
    single { AssistantSpeech(androidContext()) }
    factory { OkHttpGeminiLiveClient(get(), get()) }
    factory { AssistantPlayback() }
    factory { AssistantLiveSession(get(), get(), get()) }
    viewModel { AssistantViewModel(get(), get(), get(), get(), get(), get(), get(), { get() }) }
}
