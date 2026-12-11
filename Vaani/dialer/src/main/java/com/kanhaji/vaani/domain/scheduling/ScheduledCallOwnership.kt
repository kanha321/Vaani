package com.kanhaji.vaani.domain.scheduling

internal data class ScheduledCallIdentity(
    val token: String,
    val number: String,
    val subscriptionId: Int
)

internal data class PendingScheduledDial(
    val id: Long,
    val revision: Long,
    val identity: ScheduledCallIdentity,
    val expiresAt: Long,
    val immediateDraft: com.kanhaji.vaani.model.scheduling.ScheduleDraft? = null
)

internal class ScheduledCallOwnership(private val elapsedTime: () -> Long) {
    private var pending: PendingScheduledDial? = null

    @Synchronized
    fun awaitingTelecom(): Boolean = pending?.let { elapsedTime() < it.expiresAt } == true

    @Synchronized
    fun register(id: Long, revision: Long, identity: ScheduledCallIdentity, immediateDraft: com.kanhaji.vaani.model.scheduling.ScheduleDraft? = null) {
        pending = PendingScheduledDial(id, revision, identity, elapsedTime() + 15_000, immediateDraft)
    }

    @Synchronized
    fun clear(token: String) {
        if (pending?.identity?.token == token) pending = null
    }

    @Synchronized
    fun match(identity: ScheduledCallIdentity): PendingScheduledDial? {
        val attempt = pending ?: return null
        if (elapsedTime() >= attempt.expiresAt) {
            pending = null
            return null
        }
        if (attempt.identity != identity) return null
        pending = null
        return attempt
    }
}
