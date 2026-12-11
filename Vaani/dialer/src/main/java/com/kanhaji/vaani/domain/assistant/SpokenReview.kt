package com.kanhaji.vaani.domain.assistant

import com.kanhaji.vaani.model.scheduling.ScheduledSim
import java.util.Locale

internal object SpokenReview {
    private val cardinals = "one two three four five six seven eight nine ten eleven twelve".split(" ")
    private val ordinals = "first second third fourth fifth sixth seventh eighth ninth tenth eleventh twelfth".split(" ")
    private fun words(text: String) = text.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    fun choice(text: String, choices: List<AssistantRecipient>): AssistantRecipient? {
        val answer = words(text)
        val tokens = answer.split(" ")
        val numbered = choices.filterIndexed { index, _ ->
            tokens.any { it == ordinals.getOrNull(index) } ||
                answer in listOf("${index + 1}", cardinals.getOrNull(index), "number ${index + 1}", "number ${cardinals.getOrNull(index)}")
        }
        if (numbered.isNotEmpty()) return numbered.singleOrNull()
        val ranked = choices.groupBy { option ->
            listOf(option.name, option.label, AssistantPrivacy.suffix(option.number).orEmpty()).count {
                val term = words(it)
                term.isNotEmpty() && " $answer ".contains(" $term ")
            }
        }
        val score = ranked.keys.maxOrNull() ?: return null
        return ranked[score]?.singleOrNull()?.takeIf { score > 0 }

    }

    fun dictatedNumber(text: String): String? {
        val digits = listOf("zero") + cardinals.take(9)
        val normalized = text.trim().removeSuffix(".").replace(Regex("[()\\s.-]+"), " ").trim()
        val number = buildString {
            normalized.split(" ").forEachIndexed { index, token ->
                val word = token.lowercase(Locale.ROOT)
                when {
                    index == 0 && word == "plus" -> append('+')
                    word in digits -> append(digits.indexOf(word))
                    word == "oh" -> append('0')
                    else -> append(word)
                }
            }
        }
        return number.takeIf { it.matches(Regex("""\+?[0-9]{7,15}""")) }
    }

    fun asksForHelp(text: String) = words(text) in setOf(
        "help", "what can you do", "what else can you do", "what are your capabilities", "how can you help"
    )

    fun cancelled(text: String) = words(text) in setOf("cancel", "no", "never mind", "stop", "cancel it")

    fun confirmedSim(text: String, sims: List<ScheduledSim>): ScheduledSim? {
        val answer = words(text)
        if (answer in setOf("yes", "yes please", "confirm", "go ahead", "call now", "save", "schedule it", "do it")) {
            return sims.singleOrNull()
        }
        return sims.filterIndexed { index, sim ->
            val number = index + 1
            val word = cardinals.getOrNull(index)
            val slot = Regex("""^SIM (\d+)\b""").find(sim.label)?.groupValues?.get(1)?.toIntOrNull()
            val names = listOf("option $number", "option $word") + if (slot == null) emptyList()
                else listOf("sim $slot", "sim ${cardinals.getOrNull(slot - 1)}")
            names.any {
                answer in setOf(it, "use $it", "yes $it", "confirm $it", "yes use $it")
            }
        }.singleOrNull()
    }
}
