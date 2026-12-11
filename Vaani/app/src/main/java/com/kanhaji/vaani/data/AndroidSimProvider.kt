package com.kanhaji.vaani.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.kanhaji.vaani.model.SimAccount

class AndroidSimProvider(private val context: Context) {

    fun getSimAccounts(): List<SimAccount> {
        if (!hasPhonePermission()) return emptyList()
        val telecomManager = context.getSystemService(TelecomManager::class.java) ?: return emptyList()
        val accounts = runCatching { telecomManager.callCapablePhoneAccounts }.getOrDefault(emptyList())
        if (accounts.isEmpty()) return emptyList()

        val subManager = context.getSystemService(SubscriptionManager::class.java)
        val subs = runCatching { subManager?.activeSubscriptionInfoList }.getOrNull().orEmpty()

        return accounts.mapIndexed { index, handle ->
            val matchedSub = subs.firstOrNull { sub ->
                handle.id.contains(sub.subscriptionId.toString()) ||
                    (sub.iccId != null && handle.id.contains(sub.iccId, ignoreCase = true))
            }
            val slot = matchedSub?.simSlotIndex ?: index
            val subId = matchedSub?.subscriptionId
            val carrier = matchedSub?.displayName?.toString()?.takeIf { it.isNotBlank() }
                ?: runCatching { telecomManager.getPhoneAccount(handle)?.label?.toString() }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                ?: "SIM ${slot + 1}"
            SimAccount(
                id = handle.id,
                label = "SIM ${slot + 1} · $carrier",
                slotIndex = slot,
                subscriptionId = subId
            )
        }
    }

    fun findPhoneAccountHandle(simId: String?): PhoneAccountHandle? {
        if (simId.isNullOrBlank() || !hasPhonePermission()) return null
        val telecomManager = context.getSystemService(TelecomManager::class.java) ?: return null
        return runCatching {
            telecomManager.callCapablePhoneAccounts.firstOrNull { it.id == simId }
        }.getOrNull()
    }

    fun resolveSimSlot(accountId: String?): Int {
        if (accountId.isNullOrBlank()) return -1
        return getSimAccounts().firstOrNull { it.id == accountId }?.slotIndex ?: -1
    }

    private fun hasPhonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
}
