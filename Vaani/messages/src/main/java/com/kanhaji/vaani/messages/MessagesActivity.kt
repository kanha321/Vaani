package com.kanhaji.vaani.messages

import android.content.Intent
import com.kanhaji.vaani.data.AndroidContactsRepository
import com.kanhaji.vaani.data.AndroidSmsRepository
import com.kanhaji.vaani.design.SuiteActivity
import com.kanhaji.vaani.design.SuiteApplication
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.SmsRepository
import com.kanhaji.vaani.routes.SuiteApp
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import com.kanhaji.vaani.ui.messages.MessageComposeScreen
import com.kanhaji.vaani.ui.messages.MessageInboxScreen
import com.kanhaji.vaani.ui.messages.MessageSettingsScreen
import com.kanhaji.vaani.ui.messages.MessageThreadScreen
import com.kanhaji.vaani.ui.messages.SmsThreadViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

class MessagesApplication : SuiteApplication() {
    override val appModules = listOf(module {
        single<ContactsRepository> { AndroidContactsRepository(androidContext(), androidContext().contentResolver, get()) }
        single { AndroidSmsRepository(androidContext(), androidContext().contentResolver, get()) }
        single<SmsRepository> { get<AndroidSmsRepository>() }
        single<MessagingEnvironment> { MessagingAccess(androidContext()) }
        viewModel { SmsThreadViewModel(get(), get(), get()) }
    })
}

class MainActivity : MessagesActivity(false)
class SuiteEntryV1Activity : MessagesActivity(true)

abstract class MessagesActivity(entry: Boolean) : SuiteActivity(SuiteApp.MESSAGES, entry) {
    override val home = MessageInboxScreen

    override fun platformRoute(intent: Intent): SuiteRoute? {
        if (intent.action != Intent.ACTION_SENDTO) return null
        val uri = intent.data ?: return null
        if (uri.scheme !in setOf("sms", "smsto", "mms", "mmsto")) return null
        val address = uri.schemeSpecificPart.substringBefore('?').takeIf { it.isNotBlank() }
        val draft = intent.getCharSequenceExtra("sms_body")?.toString()
        return SuiteRoute(if (address == null) SuiteScreen.COMPOSE else SuiteScreen.THREAD, address, draft = draft)
    }

    override fun destination(route: SuiteRoute) = when (route.screen) {
        SuiteScreen.INBOX -> home
        SuiteScreen.THREAD -> MessageThreadScreen(route.value.orEmpty(), route.draft)
        SuiteScreen.COMPOSE -> if (route.value != null) MessageThreadScreen(route.value.orEmpty(), route.draft)
            else MessageComposeScreen(route.draft)
        SuiteScreen.MESSAGES_SETTINGS -> MessageSettingsScreen
        else -> null
    }
}
