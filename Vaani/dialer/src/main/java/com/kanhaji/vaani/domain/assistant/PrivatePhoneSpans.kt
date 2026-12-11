package com.kanhaji.vaani.domain.assistant

import java.text.Normalizer
import java.util.Locale

/** Local extraction is independent of the sentence's intent; only Gemini interprets the surrounding words. */
internal object PrivatePhoneSpans {
    private val digits = listOf(
        "zero oh shunya शून्य जीरो ज़ीरो", "one ek एक", "two do दो", "three teen तीन",
        "four char chaar चार", "five panch paanch पांच पाँच", "six che chhe chhah छह छः",
        "seven saat सात", "eight aath आठ", "nine nau नौ"
    ).flatMapIndexed { digit, words -> words.split(' ').map { it to digit.toString() } }.toMap()
    private val token = "(?:\\p{Nd}+|" + digits.keys.sortedByDescending { it.length }.joinToString("|") + ")"
    private val atom = "(?:(?:double|triple|डबल|ट्रिपल)\\s+)?$token"
    private val span = Regex("(?<![\\p{L}\\p{M}\\p{N}])(?:plus\\s+|\\+)?\\(?$atom(?:[\\s().,/\\p{Cf}\\p{Pd}]+$atom)*(?![\\p{L}\\p{M}\\p{N}])", RegexOption.IGNORE_CASE)
    private val units = Regex("\\p{Nd}+|[\\p{L}\\p{M}]+|\\+")

    private val scheduledDate = Regex("""(?i)\b(on|until|before|after|date)\s+(\d{4}-\d{2}-\d{2})\b""")

    fun replace(text: String, register: (String) -> String): String {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val datedText = scheduledDate.replace(normalized) { match ->
            val date = runCatching { java.time.LocalDate.parse(match.groupValues[2]) }.getOrNull()
            if (date == null) match.value else "${match.groupValues[1]} ${date.month} ${date.dayOfMonth} of ${date.year}"
        }
        return span.replace(datedText) { match ->
            var repeats = 1
            val number = buildString {
                for (unit in units.findAll(match.value.lowercase(Locale.ROOT))) {
                    when (val value = unit.value) {
                        "plus", "+" -> append('+')
                        "double", "डबल" -> repeats = 2
                        "triple", "ट्रिपल" -> repeats = 3
                        else -> {
                            val digit = digits[value] ?: value.map { it.digitToInt() }.joinToString("")
                            append(digit.repeat(repeats))
                            repeats = 1
                        }
                    }
                }
            }
            when (number.count(Char::isDigit)) {
                in 7..15 -> register(number)
                in 0..4 -> match.value
                else -> "[private digits]"
            }
        }
    }
}
