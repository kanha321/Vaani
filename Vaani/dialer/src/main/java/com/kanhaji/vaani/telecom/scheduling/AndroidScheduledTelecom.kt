package com.kanhaji.vaani.telecom.scheduling

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.domain.assistant.AssistantCallGateway
import com.kanhaji.vaani.domain.scheduling.ScheduledCallIdentity
import com.kanhaji.vaani.domain.scheduling.ScheduledCallOwnership
import com.kanhaji.vaani.domain.scheduling.ScheduledTelecom
import com.kanhaji.vaani.model.scheduling.ScheduledCall
import com.kanhaji.vaani.model.scheduling.ScheduledSim
import java.util.Locale
import java.util.UUID

internal class AndroidScheduledTelecom(
    private val context: Context,
    private val roleChecker: DialerRoleChecker,
    private val ownership: ScheduledCallOwnership
) : ScheduledTelecom, AssistantCallGateway {
    private val telecom = context.getSystemService(TelecomManager::class.java)
    private val telephony = context.getSystemService(TelephonyManager::class.java)

    override fun availableSims(): List<ScheduledSim> = accounts().map { (id, handle) ->
        val label = runCatching { telecom?.getPhoneAccount(handle)?.label?.toString() }.getOrNull()
        val slot = runCatching {
            context.getSystemService(SubscriptionManager::class.java)?.getActiveSubscriptionInfo(id)?.simSlotIndex
        }.getOrNull()
        val identifier = if (slot != null && slot >= 0) "SIM ${slot + 1}" else "SIM subscription $id"
        ScheduledSim(id, label?.takeIf(String::isNotBlank)?.let { "$identifier · $it" } ?: identifier)
    }

    override fun normalizeNumber(number: String, subscriptionId: Int): String? {
        val input = number.trim()
        if (!input.matches(Regex("""\+?[0-9][0-9 ().-]*"""))) return null
        return runCatching {
            val manager = telephony?.createForSubscriptionId(subscriptionId) ?: return null
            val stripped = PhoneNumberUtils.stripSeparators(input)
            if (manager.isEmergencyNumber(stripped)) return null
            val normalized = if (stripped.startsWith("+")) stripped else {
                val country = manager.simCountryIso.orEmpty().uppercase(Locale.ROOT)
                PhoneNumberUtils.formatNumberToE164(stripped, country)
                    ?: stripped.takeIf { it.matches(Regex("[0-9]{7,15}")) }
            }
            normalized?.takeUnless { manager.isEmergencyNumber(it) }
        }.getOrNull()
    }

    override fun checkReady(call: ScheduledCall) = checkReady(call.draft.subscriptionId)

    private fun checkReady(subscriptionId: Int): String? {
        if (!roleChecker.isDefaultDialer() || !granted(Manifest.permission.CALL_PHONE)) {
            return "Set vDialer as the default phone app and allow phone access."
        }
        if (ownership.awaitingTelecom()) return "A scheduled call is connecting."
        val manager = telecom ?: return "Calling is unavailable."
        if (accounts().none { it.first == subscriptionId }) return "The selected SIM is unavailable."
        return runCatching {
            if (manager.isInCall) "The phone is already on a call." else null
        }.getOrElse { "The current call state could not be checked." }
    }

    override fun placeImmediate(number: String, subscriptionId: Int, goal: String): String? {
        if (goal.isNotBlank()) {
            val draft = com.kanhaji.vaani.model.scheduling.ScheduleDraft(number, subscriptionId, 0, 0,
                "UTC", goal, "", "Finish when the requested task is complete.", "", 1, true)
            return placeOwned(draft, null)
        }
        checkReady(subscriptionId)?.let { return it }
        val manager = telecom ?: return "Calling is unavailable."
        val account = accounts().singleOrNull { it.first == subscriptionId }?.second
            ?: return "The selected SIM is unavailable."
        val normalized = normalizeNumber(number, subscriptionId)
            ?: return "Use the keypad for this number."
        return runCatching {
            if (manager.isInCall) return "The phone is already on a call."
            manager.placeCall(Uri.fromParts("tel", normalized, null), Bundle().apply {
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
            })
            null
        }.getOrElse { "Telecom could not confirm the call request. Check Recents before trying again." }
    }

    override fun place(call: ScheduledCall): String? = placeOwned(call.draft, call)

    private fun placeOwned(draft: com.kanhaji.vaani.model.scheduling.ScheduleDraft, call: ScheduledCall?): String? {
        checkReady(draft.subscriptionId)?.let { return it }
        val manager = telecom ?: return "Calling is unavailable."
        val account = accounts().singleOrNull { it.first == draft.subscriptionId }?.second
            ?: return "The selected SIM is unavailable."
        val number = normalizeNumber(draft.number, draft.subscriptionId)
            ?: return "This number cannot be used for a scheduled call."
        val token = UUID.randomUUID().toString()
        return runCatching {
            if (manager.isInCall) return "The phone is already on a call."
            ownership.register(call?.id ?: 0, call?.revision ?: 0, ScheduledCallIdentity(token, number, draft.subscriptionId),
                immediateDraft = draft.takeIf { call == null })
            manager.placeCall(Uri.fromParts("tel", number, null), Bundle().apply {
                putBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS, Bundle().apply {
                    putString(ScheduledCallObserver.EXTRA_TOKEN, token)
                })
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
            })
            null
        }.getOrElse {
            ownership.clear(token)
            "Telecom could not confirm the call request. Check Recents before trying again."
        }
    }

    private fun accounts(): List<Pair<Int, PhoneAccountHandle>> {
        if (!granted(Manifest.permission.READ_PHONE_STATE)) return emptyList()
        val manager = telecom ?: return emptyList()
        val phone = telephony ?: return emptyList()
        return runCatching {
            manager.callCapablePhoneAccounts.mapNotNull { handle ->
                val account = manager.getPhoneAccount(handle) ?: return@mapNotNull null
                if (!account.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)) return@mapNotNull null
                val id = phone.getSubscriptionId(handle)
                if (id == SubscriptionManager.INVALID_SUBSCRIPTION_ID) null else id to handle
            }.groupBy { it.first }.values.mapNotNull { it.singleOrNull() }
        }.getOrDefault(emptyList())
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
