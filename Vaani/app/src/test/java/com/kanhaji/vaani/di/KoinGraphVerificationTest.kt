package com.kanhaji.vaani.di

import android.content.ContentResolver
import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.CallController
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeCallLogRepository
import com.kanhaji.vaani.testutil.FakeContactsRepository
import com.kanhaji.vaani.testutil.FakeDialerRoleChecker
import com.kanhaji.vaani.testutil.MainDispatcherRule
import com.kanhaji.vaani.ui.contacts.ContactsViewModel
import com.kanhaji.vaani.ui.home.DialerHomeViewModel
import com.kanhaji.vaani.ui.incall.InCallViewModel
import com.kanhaji.vaani.ui.keypad.KeypadViewModel
import com.kanhaji.vaani.ui.recents.RecentsViewModel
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
            includes(vaaniDataModule, vaaniTelecomModule, vaaniViewModelModule)
        }

        fullTestModule.verify(
            extraTypes = listOf(
                Context::class,
                ContentResolver::class,
                AppDispatchers::class
            )
        )
    }

    @Test
    fun vaaniViewModelModule_withFakeDependencies_resolvesAllViewModels() {
        val fakeDepsModule = module {
            single<ContactsRepository> { FakeContactsRepository() }
            single<CallLogRepository> { FakeCallLogRepository() }
            single<CallController> { FakeCallController() }
            single<DialerRoleChecker> { FakeDialerRoleChecker() }
        }

        val koinApp = koinApplication {
            modules(fakeDepsModule, vaaniViewModelModule)
        }
        val koin = koinApp.koin

        assertThat(koin.get<DialerHomeViewModel>()).isNotNull()
        assertThat(koin.get<KeypadViewModel>()).isNotNull()
        assertThat(koin.get<RecentsViewModel>()).isNotNull()
        assertThat(koin.get<ContactsViewModel>()).isNotNull()
        assertThat(koin.get<InCallViewModel>()).isNotNull()
        koinApp.close()
    }
}
