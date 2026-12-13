package com.kanhaji.vaani.domain

object PhoneNumberUtils {

    fun extractDigits(input: String): String =
        input.filter { it.isDigit() }

    fun maskPhoneNumber(number: String): String {
        var digitsToMask = (extractDigits(number).length - 4).coerceAtLeast(0)
        if (digitsToMask == 0) return number
        return buildString(number.length) {
            number.forEach { character ->
                if (character.isDigit() && digitsToMask > 0) {
                    append('.')
                    digitsToMask--
                } else {
                    append(character)
                }
            }
        }
    }

    fun normalizeDialInput(input: String): String =
        input.filter { it.isDigit() || it == '+' || it == '*' || it == '#' || it == ',' || it == ';' }

    fun numbersLikelyMatch(a: String, b: String): Boolean {
        val da = extractDigits(a)
        val db = extractDigits(b)
        if (da.isEmpty() || db.isEmpty()) {
            val ta = a.trim()
            val tb = b.trim()
            return ta.isNotEmpty() && ta.equals(tb, ignoreCase = true)
        }
        if (da == db) return true
        val minLen = minOf(da.length, db.length)
        if (minLen >= 10 && da.takeLast(10) == db.takeLast(10)) return true
        if (minLen in 7..9 && (da.endsWith(db) || db.endsWith(da))) return true
        return false
    }

    fun formatCallDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val hrs = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return if (hrs > 0L) {
            "%d:%02d:%02d".format(hrs, mins, secs)
        } else {
            "%d:%02d".format(mins, secs)
        }
    }

    fun isUssdCode(number: String): Boolean {
        val trimmed = number.trim()
        return trimmed.length >= 3 &&
            (trimmed.startsWith("*") || trimmed.startsWith("#")) &&
            trimmed.endsWith("#")
    }

    fun formatFileSize(bytes: Long): String =
        if (bytes >= 1_048_576L) "%.1f MB".format(bytes / 1_048_576.0)
        else "${maxOf(1L, bytes / 1_024L)} KB"
}
