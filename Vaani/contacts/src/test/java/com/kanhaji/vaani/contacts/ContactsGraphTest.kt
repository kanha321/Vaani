package com.kanhaji.vaani.contacts

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.data.ContactExtrasReader
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.testutil.FakeContactsRepository
import com.kanhaji.vaani.testutil.MainDispatcherRule
import com.kanhaji.vaani.ui.contacts.ContactsViewModel
import com.kanhaji.vaani.ui.contacts.detail.ContactDetailViewModel
import com.kanhaji.vaani.ui.contacts.edit.ContactEditViewModel
import org.junit.Rule
import org.junit.Test
import org.koin.dsl.koinApplication
import org.koin.dsl.module

class ContactsGraphTest {
    @get:Rule
    val dispatcher = MainDispatcherRule()

    @Test
    fun contactsModule_withContactDependencies_resolvesViewModels() {
        val providers = module {
            single<ContactsRepository> { FakeContactsRepository() }
            single<ContactWriteRepository> { ContactWriteRepository.NoOp }
            single<ContactExtrasReader> { ContactExtrasReader.Empty }
        }

        val application = koinApplication { modules(contactsModule, providers) }
        try {
            assertThat(application.koin.get<ContactsViewModel>()).isNotNull()
            assertThat(application.koin.get<ContactDetailViewModel>()).isNotNull()
            val editor = application.koin.get<ContactEditViewModel>()
            editor.initialize(null, null)
            assertThat(editor.uiState.value.hasWritePermission).isFalse()
        } finally {
            application.close()
        }
    }
}
