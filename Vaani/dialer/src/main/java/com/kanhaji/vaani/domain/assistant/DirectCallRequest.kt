package com.kanhaji.vaani.domain.assistant

internal data class DirectCallRequest(val number: String, val redactedRequest: String) {
    companion object {
        private const val DIGIT = """(?:[0-9]|zero|oh|one|two|three|four|five|six|seven|eight|nine)"""
        private val dial = Regex(
            """\b(?:call|dial|ring)\s+(?:(?:the\s+)?(?:phone\s+)?number\s+)?((?:plus\s+|\+)?[ (]*$DIGIT(?:[ ().-]*$DIGIT)*)(?![\p{L}\d*#])""",
            RegexOption.IGNORE_CASE
        )

        fun parse(text: String): DirectCallRequest? {
            val group = dial.find(text)?.groups?.get(1) ?: return null
            val number = SpokenReview.dictatedNumber(group.value) ?: return null
            return DirectCallRequest(number, text.replaceRange(group.range, "the selected recipient"))
        }

        private val personal = Regex(
            """\b(?:i(?: am| m)? (?:going to |will |ll |want to )?(?:take over|(?:handle|make|take) (?:this |the )?call myself|(?:speak|talk) (?:myself|directly|to (?:him|her|them) myself))|i ll (?:take over|handle (?:it|this call)|speak|talk)|(?:let me|i will) (?:speak|talk|take over)|(?:do not|don t|never) (?:take over|speak for me)|(?:turn off|disable) (?:vaani|gemini))\b"""
        )

        fun userWillSpeak(text: String) = personal.containsMatchIn(
            text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        )
    }
}
