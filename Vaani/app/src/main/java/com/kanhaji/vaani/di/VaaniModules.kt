package com.kanhaji.vaani.di

import com.kanhaji.vaani.data.AndroidCallLogRepository
import com.kanhaji.vaani.data.AndroidContactsRepository
import com.kanhaji.vaani.data.AndroidSimProvider
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.telecom.AndroidCallController
import com.kanhaji.vaani.telecom.AndroidDialerRoleChecker
import com.kanhaji.vaani.ui.contacts.ContactsViewModel
import com.kanhaji.vaani.ui.home.DialerHomeViewModel
import com.kanhaji.vaani.ui.incall.InCallViewModel
import com.kanhaji.vaani.ui.keypad.KeypadViewModel
import com.kanhaji.vaani.ui.recents.RecentsViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val vaaniDataModule = module {
    single { AndroidSimProvider(androidContext()) }
    single<ContactsRepository> {
        AndroidContactsRepository(androidContext(), androidContext().contentResolver, get())
    }
    single<CallLogRepository> {
        AndroidCallLogRepository(androidContext(), androidContext().contentResolver, get(), get(), get())
    }
}

val vaaniTelecomModule = module {
    single<DialerRoleChecker> { AndroidDialerRoleChecker(androidContext()) }
    single { AndroidCallController(androidContext(), get()) }
    single<CallController> { get<AndroidCallController>() }
}

val vaaniViewModelModule = module {
    viewModel { DialerHomeViewModel(get(), get(), get(), get()) }
    viewModel { KeypadViewModel(get(), get()) }
    viewModel { RecentsViewModel(get(), get()) }
    viewModel { ContactsViewModel(get(), get()) }
    viewModel { InCallViewModel(get()) }
}

val vaaniModules = listOf(
    vaaniDataModule,
    vaaniTelecomModule,
    vaaniViewModelModule
)
