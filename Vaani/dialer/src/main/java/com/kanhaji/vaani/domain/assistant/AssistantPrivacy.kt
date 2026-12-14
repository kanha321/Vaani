package com.kanhaji.vaani.domain.assistant

import com.kanhaji.vaani.domain.PhoneNumberUtils
import java.text.Normalizer

internal object AssistantPrivacy {
    private val numbers = Regex("""\+?\p{Nd}(?:[\s./,()\p{Pd}\p{Cf}]*\p{Nd})*""")
    private val spokenDigit = """
        zero|oh|one|two|three|four|five|six|seven|eight|nine|
        शून्य|ज़ीरो|जीरो|एक|दो|तीन|चार|पाँच|पांच|छह|छः|सात|आठ|नौ|
        ek|do|teen|char|chaar|paanch|panch|che|chhe|chhah|saat|aath|nau|shunya
    """.trimIndent().replace("\n", "")
    private val digitWord = "(?<![\\p{L}\\p{M}])(?:$spokenDigit)(?![\\p{L}\\p{M}])"
    private val numericGroup = "\\p{Nd}+"
    private val repetition = "(?:double|triple|डबल|ट्रिपल)\\s+"
    private val token = "(?:(?:$repetition)?$digitWord|$numericGroup)"
    private val separator = "[\\s.,/()\\p{Pd}\\p{Cf}]+"
    private val digitSequence = Regex("$token(?:$separator$token)+", RegexOption.IGNORE_CASE)
    private val words = Regex(digitWord, RegexOption.IGNORE_CASE)

    fun redact(text: String): String {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val spokenMasked = digitSequence.replace(normalized) { match ->
            val value = match.value
            val spokenCount = words.findAll(value).count()
            val numericCount = value.count(Char::isDigit)
            if (spokenCount > 0 && spokenCount + numericCount >= 3) "[spoken number removed]" else value
        }
        return numbers.replace(spokenMasked) { match ->
            val digits = match.value.filter(Char::isDigit)
            if (digits.length > 4) " [digits ending in ${digits.takeLast(4)}] " else match.value
        }
    }

    fun redactForHistory(text: String): String {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val spokenMasked = digitSequence.replace(normalized) {
            if (words.findAll(it.value).count() >= 2) "[number removed]" else it.value
        }
        return numbers.replace(Regex("""(?i)\[digits ending in \p{Nd}{1,4}\]""").replace(spokenMasked, "[number removed]")) {
            if (it.value.count(Char::isDigit) >= 5 || it.value.startsWith("+")) "[number removed]" else it.value
        }
    }

    fun maskPhoneNumbersForDisplay(text: String): String =
        numbers.replace(text) { match -> PhoneNumberUtils.maskPhoneNumber(match.value) }

    fun contactLabel(name: String): String = name
        .takeIf { candidate -> candidate.none(Char::isDigit) && redact(candidate) == candidate }
        ?.take(120) ?: "Contact"

    fun suffix(number: String): String? = number.filter(Char::isDigit).takeIf { it.length > 4 }?.takeLast(4)
}
