package com.kanhaji.vaani.routes

import android.app.Activity
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import android.window.SplashScreen

object SuiteIntents {
    private const val ACTION = "com.kanhaji.vaani.action.OPEN_SCREEN_V1"
    private const val SCREEN = "screen"
    private const val VALUE = "value"
    private const val NUMBERS = "numbers"
    private const val DRAFT = "draft"

    fun decode(intent: Intent, owner: SuiteApp): SuiteRoute? = runCatching {
        if (intent.action != ACTION) return null
        val screen = SuiteScreen.valueOf(intent.getStringExtra(SCREEN) ?: return null)
        SuiteRoute(screen, intent.getStringExtra(VALUE), intent.getStringArrayListExtra(NUMBERS).orEmpty(),
            intent.getStringExtra(DRAFT)).takeIf { screen.owner == owner && it.isValid() }
    }.getOrNull()

    fun intent(route: SuiteRoute): Intent = Intent(ACTION).apply {
        val owner = route.screen.owner
        component = ComponentName(owner.packageName, "${owner.packageName}.SuiteEntryV1Activity")
        putExtra(SCREEN, route.screen.name)
        putExtra(VALUE, route.value)
        putStringArrayListExtra(NUMBERS, ArrayList(route.numbers))
        putExtra(DRAFT, route.draft)
    }

    fun openPreferred(context: Context, route: SuiteRoute): Boolean =
        route.isValid() && start(context, intent(route))

    fun open(context: Context, route: SuiteRoute): Boolean =
        openPreferred(context, route) || (route.isValid() && openSystem(context, route))

    fun openSystem(context: Context, route: SuiteRoute): Boolean {
        val fallback = systemIntent(route) ?: return false
        if (route.screen in setOf(SuiteScreen.THREAD, SuiteScreen.COMPOSE, SuiteScreen.INBOX)) {
            val sms = Telephony.Sms.getDefaultSmsPackage(context)
            if (sms != null && sms != SuiteApp.MESSAGES.packageName) {
                val targeted = if (route.screen == SuiteScreen.INBOX) {
                    context.packageManager.getLaunchIntentForPackage(sms)
                } else Intent(fallback).setPackage(sms)
                if (targeted != null && start(context, targeted)) return true
            }
        }

        val query = fallback.selector ?: fallback
        val candidates = context.packageManager.queryIntentActivities(query, 0)
            .filter { it.activityInfo.packageName != route.screen.owner.packageName }
        val resolved = context.packageManager.resolveActivity(query, 0)?.activityInfo
        val preferred = candidates.firstOrNull {
            it.activityInfo.packageName == resolved?.packageName && it.activityInfo.name == resolved.name
        }
        if (preferred != null || candidates.size == 1) {
            return start(context, scoped(query, (preferred ?: candidates.single()).activityInfo))
        }
        val options = candidates.map { scoped(query, it.activityInfo) }.distinctBy { it.`package` }
        if (options.isEmpty()) return false
        return start(context, Intent.createChooser(options.first(), null).apply {
            putExtra(Intent.EXTRA_INITIAL_INTENTS, options.drop(1).toTypedArray())
        })
    }

    private fun scoped(intent: Intent, info: android.content.pm.ActivityInfo) =
        Intent(intent).setComponent(ComponentName(info.packageName, info.name))

    private fun start(context: Context, intent: Intent): Boolean = try {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.action == ACTION && Build.VERSION.SDK_INT >= 33) {
            val options = ActivityOptions.makeBasic().setSplashScreenStyle(SplashScreen.SPLASH_SCREEN_STYLE_ICON)
            context.startActivity(intent, options.toBundle())
        } else context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun systemIntent(route: SuiteRoute): Intent? = when (route.screen) {
        SuiteScreen.KEYPAD -> Intent(Intent.ACTION_DIAL, route.value?.let { Uri.fromParts("tel", it, null) })
        SuiteScreen.RECENTS -> Intent(Intent.ACTION_DIAL)
        SuiteScreen.CONTACTS -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS)
        SuiteScreen.CONTACT_VIEW, SuiteScreen.CONTACT_EDIT -> contactUri(route.value)?.let {
            Intent(if (route.screen == SuiteScreen.CONTACT_EDIT) Intent.ACTION_EDIT else Intent.ACTION_VIEW, it)
        }
        SuiteScreen.CONTACT_NEW -> Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).apply {
            putExtra(ContactsContract.Intents.Insert.PHONE, route.value)
        }
        SuiteScreen.INBOX -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
        SuiteScreen.COMPOSE, SuiteScreen.THREAD -> Intent(
            Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(route.value.orEmpty()))
        ).apply { route.draft?.let { putExtra("sms_body", it) } }
        else -> null
    }

    fun contactUri(value: String?): Uri? = value?.let(Uri::parse)?.takeIf {
        it.scheme == "content" && it.authority == ContactsContract.AUTHORITY &&
            it.pathSegments.firstOrNull() == "contacts" && it.pathSegments.size >= 2
    }
}
