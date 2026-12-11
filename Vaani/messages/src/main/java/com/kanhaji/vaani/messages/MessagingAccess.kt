package com.kanhaji.vaani.messages

import android.content.Context
import android.telephony.SubscriptionManager
import com.kanhaji.vaani.model.SimAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface MessagingEnvironment {
    val availableSims: StateFlow<List<SimAccount>>
    fun canRead(): Boolean
    fun refreshSims()
}

class MessagingAccess(private val context: Context) : MessagingEnvironment {
    private val sims = MutableStateFlow<List<SimAccount>>(emptyList())
    override val availableSims = sims.asStateFlow()
    override fun canRead() = MessagingRole.canRead(context)

    override fun refreshSims() {
        val manager = context.getSystemService(SubscriptionManager::class.java)
        sims.value = runCatching { manager?.activeSubscriptionInfoList }.getOrNull().orEmpty()
            .map { SimAccount(it.subscriptionId.toString(), it.displayName.toString(), it.simSlotIndex, it.subscriptionId) }
    }
}
