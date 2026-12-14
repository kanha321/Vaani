package com.kanhaji.vaani.domain.scheduling

import java.time.Instant
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.ZoneId

internal object TaskTime {
    private val relativeDate = Regex("""(?i)\b(?:tomorrow|yesterday|today|next week|in \d+ (?:minutes?|hours?|days?))\b""")

    fun needsConfirmation(goal: String): Boolean = relativeDate.containsMatchIn(goal)

    fun resolve(local: String, zone: ZoneId): Long? = runCatching {
        val time = LocalDateTime.parse(local)
        time.toInstant(zone.rules.getValidOffsets(time).single()).toEpochMilli()
    }.getOrNull()
    fun resolveAnchored(local: String, zone: ZoneId, wording: String, anchorMillis: Long): Long? {
        val proposed = resolve(local, zone) ?: return null
        val anchor = Instant.ofEpochMilli(anchorMillis).atZone(zone)
        val days = when {
            Regex("(?i)\\bday after tomorrow\\b").containsMatchIn(wording) -> 2L
            Regex("(?i)\\btomorrow\\b").containsMatchIn(wording) -> 1L
            Regex("(?i)\\btoday\\b").containsMatchIn(wording) -> 0L
            Regex("(?i)\\byesterday\\b").containsMatchIn(wording) -> -1L
            else -> null
        }
        val localProposed = Instant.ofEpochMilli(proposed).atZone(zone)
        if (days != null && localProposed.toLocalDate() != anchor.toLocalDate().plusDays(days)) return null
        val delay = Regex("(?i)^in (\\d{1,3}) (minutes?|hours?)$").matchEntire(wording.trim())
        if (delay != null) {
            val unit = if (delay.groupValues[2].startsWith("hour", true)) ChronoUnit.HOURS else ChronoUnit.MINUTES
            val expected = anchor.toInstant().plus(delay.groupValues[1].toLong(), unit).truncatedTo(ChronoUnit.MINUTES)
            if (localProposed.toInstant().truncatedTo(ChronoUnit.MINUTES) != expected) return null
        }
        return proposed
    }

}
