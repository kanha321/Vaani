package com.kanhaji.vaani.dialer

import android.content.Intent
import android.util.Log
import androidx.lifecycle.lifecycleScope
import java.util.UUID
import com.kanhaji.vaani.design.SuiteActivity
import com.kanhaji.vaani.navigation.DialerHomeNavScreen
import com.kanhaji.vaani.navigation.RecordingsHistoryNavScreen
import com.kanhaji.vaani.navigation.SettingsNavScreen
import com.kanhaji.vaani.ui.scheduling.ScheduledCallsNavScreen
import com.kanhaji.vaani.telecom.scheduling.ScheduleReminder
import com.kanhaji.vaani.domain.scheduling.CallScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import com.kanhaji.vaani.navigation.TranscriptHistoryNavScreen
import com.kanhaji.vaani.routes.SuiteApp
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen

class MainActivity : DialerActivity(false)
class SuiteEntryV1Activity : DialerActivity(true)

abstract class DialerActivity(entry: Boolean) : SuiteActivity(SuiteApp.DIALER, entry) {
    override val home = DialerHomeNavScreen()
    private val scheduler: CallScheduler by inject()

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                scheduler.reconcile()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Log.w("ScheduledCall", "Could not refresh alarms on resume")
            }
        }
    }

    override fun platformRoute(intent: Intent): SuiteRoute? = when (intent.action) {
        Intent.ACTION_DIAL, Intent.ACTION_VIEW -> SuiteRoute(
            SuiteScreen.KEYPAD, intent.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.takeIf(String::isNotBlank)
        )
        ScheduleReminder.ACTION_OPEN -> SuiteRoute(SuiteScreen.SCHEDULED_CALLS, intent.data?.lastPathSegment)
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
        SuiteScreen.SCHEDULED_CALLS -> ScheduledCallsNavScreen(route.value?.toLongOrNull())
        else -> null
    }
}
