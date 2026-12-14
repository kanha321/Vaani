package com.kanhaji.vaani.telecom.scheduling

import android.content.Context
import android.telecom.Call
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.kanhaji.vaani.domain.CellularParty
import java.util.Locale

internal class TelecomPartyResolver(context: Context) {
    private val telecom = context.getSystemService(TelecomManager::class.java)
    private val phone = context.getSystemService(TelephonyManager::class.java)

    fun resolve(call: Call): CellularParty? {
        val details = call.details
        if (call.parent != null || call.children.isNotEmpty() || details.hasProperty(Call.Details.PROPERTY_CONFERENCE)) return null
        if (details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED) return null
        val raw = details.handle?.takeIf { it.scheme == "tel" }?.schemeSpecificPart ?: return null
        val account = details.accountHandle ?: return null
        val region = runCatching {
            if (telecom?.getPhoneAccount(account)?.hasCapabilities(android.telecom.PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) != true) return null
            val subscription = phone?.getSubscriptionId(account)?.takeIf { it >= 0 } ?: return null
            phone.createForSubscriptionId(subscription).simCountryIso.orEmpty().uppercase(Locale.ROOT)
        }.getOrDefault("")
        val digits = PhoneNumberUtils.stripSeparators(raw)
        if (!raw.matches(Regex("""\+?[0-9][0-9 ().-]*"""))) return null
        val formatted = if (digits.startsWith("+")) digits else PhoneNumberUtils.formatNumberToE164(digits, region)
        val canonical = formatted?.takeIf { it.matches(Regex("""\+[1-9][0-9]{6,14}""")) } ?: return null
        return CellularParty(canonical, region, details.callDirection == Call.Details.DIRECTION_INCOMING)
    }
}
