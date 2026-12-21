package com.kanhaji.vaani.contacts

import android.content.Intent
import android.provider.ContactsContract
import com.kanhaji.vaani.data.AndroidContactExtrasReader
import com.kanhaji.vaani.data.AndroidContactWriteRepository
import com.kanhaji.vaani.data.AndroidContactsRepository
import com.kanhaji.vaani.data.ContactExtrasReader
import com.kanhaji.vaani.design.SuiteActivity
import com.kanhaji.vaani.design.SuiteApplication
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.navigation.ContactEditNavScreen
import com.kanhaji.vaani.navigation.ContactLookupScreen
import com.kanhaji.vaani.navigation.ContactsHomeScreen
import com.kanhaji.vaani.navigation.ContactsSettingsScreen
import com.kanhaji.vaani.routes.SuiteApp
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import com.kanhaji.vaani.ui.contacts.ContactsViewModel
import com.kanhaji.vaani.ui.contacts.detail.ContactDetailViewModel
import com.kanhaji.vaani.ui.contacts.edit.ContactEditViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal val contactsModule = module {
    single { com.kanhaji.vaani.data.ContactInstructionDatabase.get(androidContext()).instructions() }
    viewModel { com.kanhaji.vaani.ui.contacts.instructions.ContactInstructionsViewModel(get(), get()) }
    single<ContactsRepository> { AndroidContactsRepository(androidContext(), androidContext().contentResolver, get()) }
    single<ContactExtrasReader> { AndroidContactExtrasReader(androidContext(), androidContext().contentResolver, get()) }
    single<ContactWriteRepository> { AndroidContactWriteRepository(androidContext(), androidContext().contentResolver, get(), get()) }
    viewModel { ContactsViewModel(get()) }
    viewModel { ContactEditViewModel(get()) }
    viewModel { ContactDetailViewModel(get(), get(), get()) }
}

class ContactsApplication : SuiteApplication() {
    override val appModules = listOf(contactsModule)
}

class MainActivity : ContactsActivity(false)
class SuiteEntryV1Activity : ContactsActivity(true)

abstract class ContactsActivity(entry: Boolean) : SuiteActivity(SuiteApp.CONTACTS, entry) {
    override val home = ContactsHomeScreen

    override fun platformRoute(intent: Intent): SuiteRoute? = when (intent.action) {
        Intent.ACTION_VIEW -> SuiteRoute(SuiteScreen.CONTACT_VIEW, intent.dataString)
        Intent.ACTION_EDIT -> SuiteRoute(SuiteScreen.CONTACT_EDIT, intent.dataString)
        Intent.ACTION_INSERT -> SuiteRoute(SuiteScreen.CONTACT_NEW, intent.getStringExtra(ContactsContract.Intents.Insert.PHONE))
        else -> null
    }

    override fun destination(route: SuiteRoute) = when (route.screen) {
        SuiteScreen.CONTACTS -> home
        SuiteScreen.CONTACT_VIEW, SuiteScreen.CONTACT_EDIT ->
            ContactLookupScreen(route.value.orEmpty(), route.screen == SuiteScreen.CONTACT_EDIT)
        SuiteScreen.CONTACT_NEW -> ContactEditNavScreen(initialPhone = route.value)
        SuiteScreen.CONTACTS_SETTINGS -> ContactsSettingsScreen
        else -> null
    }
}
