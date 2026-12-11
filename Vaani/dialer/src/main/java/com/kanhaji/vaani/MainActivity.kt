package com.kanhaji.vaani.dialer

import android.content.Intent
import java.util.UUID
import com.kanhaji.vaani.design.SuiteActivity
import com.kanhaji.vaani.navigation.DialerHomeNavScreen
import com.kanhaji.vaani.navigation.RecordingsHistoryNavScreen
import com.kanhaji.vaani.navigation.SettingsNavScreen
import com.kanhaji.vaani.navigation.TranscriptHistoryNavScreen
import com.kanhaji.vaani.routes.SuiteApp
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen

class MainActivity : DialerActivity(false)
class SuiteEntryV1Activity : DialerActivity(true)

abstract class DialerActivity(entry: Boolean) : SuiteActivity(SuiteApp.DIALER, entry) {
    override val home = DialerHomeNavScreen()

    override fun platformRoute(intent: Intent): SuiteRoute? = when (intent.action) {
        Intent.ACTION_DIAL, Intent.ACTION_VIEW -> SuiteRoute(
            SuiteScreen.KEYPAD, intent.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.takeIf(String::isNotBlank)
        )
        else -> null
    }

    override fun destination(route: SuiteRoute) = when (route.screen) {
        SuiteScreen.KEYPAD -> DialerHomeNavScreen(
            number = route.value,
            keypadRequestId = UUID.randomUUID().toString()
        )
        SuiteScreen.RECENTS -> DialerHomeNavScreen(recents = true, numbers = route.numbers)
        SuiteScreen.RECORDINGS -> RecordingsHistoryNavScreen(route.value)
        SuiteScreen.TRANSCRIPTS -> TranscriptHistoryNavScreen(route.value)
        SuiteScreen.DIALER_SETTINGS -> SettingsNavScreen
        else -> null
    }
}
