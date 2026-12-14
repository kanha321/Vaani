package com.kanhaji.vaani.domain

import com.kanhaji.vaani.model.SavedCallTranscript
import com.kanhaji.vaani.model.SavedTranscriptLine
import com.kanhaji.vaani.model.SavedTranscriptSpeaker
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class PreviousCallHistoryTest {
    private val number = "+919876543210"

    @Test fun response_withSeveralCalls_returnsOnlyTwoCompletedCallsForExactNumber() {
        val history = listOf(
            call("call_9", 9, "+910001112233", "Other caller"),
            call("call_8", 8, number, "Current caller"),
            call("practice_7", 7, number, "Practice"),
            call("call_6", 6, number, "Latest prior turn"),
            call("call_5", 5, number, "Second prior turn"),
            call("call_4", 4, number, "Old prior turn")
        )

        val result = PreviousCallHistory.response(history, number, setOf("call_8"), 10, "")

        assertEquals(2, Json.parseToJsonElement(result).jsonObject.getValue("conversations").jsonArray.size)
        assertTrue(result.contains("Latest prior turn"))
        assertTrue(result.contains("Second prior turn"))
        assertFalse(result.contains("Other caller"))
        assertFalse(result.contains("Current caller"))
        assertFalse(result.contains("Practice"))
        assertFalse(result.contains("Old prior turn"))
    }

    @Test fun response_withIdentifyingText_redactsNumbersNamesAndEmails() {
        val history = listOf(call("call_1", 1, number, "Contact Alex at +91 98765-43210 or alex@example.com"))

        val result = PreviousCallHistory.response(history, number, emptySet(), 5, "")

        assertFalse(result.contains("98765"))
        assertFalse(result.contains("43210"))
        assertFalse(result.contains("Alex"))
        assertFalse(result.contains("example.com"))
        assertTrue(result.contains("[number removed]"))
    }

    @Test fun response_whenTextExceedsBudget_returnsBoundedJsonWithTruncationFlag() {
        val history = listOf(call("call_1", 1, number, "म".repeat(2_000)))

        val result = PreviousCallHistory.response(history, number, emptySet(), 5, "")

        assertTrue(result.encodeToByteArray().size <= 4096)
        assertTrue(Json.parseToJsonElement(result).jsonObject.getValue("truncated").jsonPrimitive.boolean)
    }

    @Test fun response_whenLegacyNumberHasNoCountry_skipsItUnlessTelecomVerifiedTheNumber() {
        val unverified = call("call_1", 1, "9876543210", "No country recorded")
        val verified = call("call_2", 2, "9876543210", "Verified country").copy(verifiedPartyNumber = number)

        val result = PreviousCallHistory.response(listOf(unverified, verified), number, emptySet(), 5, "")

        assertFalse(result.contains("No country recorded"))
        assertTrue(result.contains("Verified country"))
    }

    private fun call(id: String, end: Long, nr: String, text: String) = SavedCallTranscript(
        id, id, nr, "Alex", end - 1, end, lines = listOf(SavedTranscriptLine(1, SavedTranscriptSpeaker.CALLER, text, end))
    )
}
