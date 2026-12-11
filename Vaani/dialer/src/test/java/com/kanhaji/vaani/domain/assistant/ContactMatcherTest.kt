package com.kanhaji.vaani.domain.assistant

import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import org.junit.Test

class ContactMatcherTest {
    private fun contact(name: String) = Contact(name, name, listOf(ContactPhone("9876543210")))

    @Test fun key_spellingVariants_agreeWithoutMergingDistinctPeople() {
        for ((a,b) in listOf("Pawan" to "Pavan","Sujeet" to "Sujith","Ajit" to "Ajith",
            "Preeti" to "Preethi","Siddharth" to "Sidharth","Shyam" to "Syam","Kumar" to "Kumaar")) {
            assertThat(NameNormalizer.key(a)).isEqualTo(NameNormalizer.key(b))
        }
        for ((a,b) in listOf("Ravi" to "Rovi","Amit" to "Amita","Raj" to "Ravi"))
            assertThat(NameNormalizer.key(a)).isNotEqualTo(NameNormalizer.key(b))
    }

    @Test fun rank_threePawansIncludingTransliteratedName_requestsAllThree() {
        val matcher = ContactMatcher { if (it == "पवन") "Pawan" else it }
        matcher.rebuild((listOf("पवन","Pawan Sharma","Pawan Office","Rahul","Rahil") +
            (1..45).map { "Test entry $it" }).map(::contact))
        assertThat(matcher.alternatives(matcher.rank("Pavan")).map { it.contact.displayName })
            .containsExactly("पवन","Pawan Sharma","Pawan Office")
    }

    @Test fun lookup_transposedFirstNameWithUnspokenSurname_offersCorrectPerson() {
        val directory = ContactCandidates()
        val result = directory.lookup("Pawna", listOf(contact("Pawan Kumar Sharma"), contact("Kiran Sharma")))
        assertThat(result).contains("Pawan Kumar Sharma")
        assertThat(result).doesNotContain("Kiran Sharma")
    }

    @Test fun lookup_sharedMisspelledFirstName_offersBothPeople() {
        val directory = ContactCandidates()
        directory.lookup("Pawna", listOf(contact("Pawan Kumar"), contact("Pawan Sharma")))
        assertThat(directory.choices.map { it.name }).containsExactly("Pawan Kumar", "Pawan Sharma")
    }

    @Test fun rank_reorderedMisspelledSurname_prefersMatchingFullName() {
        val matcher = ContactMatcher()
        matcher.rebuild(listOf("Pawan", "Pawan Kumar", "Pawan Sharma").map(::contact))
        val ranked = matcher.rank("Shamra Pawan")
        assertThat(ranked.first().contact.displayName).isEqualTo("Pawan Sharma")
        assertThat(matcher.clear(ranked)).isTrue()
    }

    @Test fun lookup_compoundNameSpacedDifferently_resolvesWholeNameInEitherDirection() {
        for ((query, saved) in listOf("Desh Deepak" to "DeshDeepak", "Deshdeepak" to "Desh Deepak")) {
            val directory = ContactCandidates()
            val reply = directory.lookup(query, listOf(contact("Deepak"), contact(saved)))
            assertThat(reply).contains(saved)
            assertThat(directory.choices).isEmpty()
        }
    }

    @Test fun lookup_spokenCompoundWithExtraSavedWords_resolvesFullContact() {
        for (saved in listOf("DeshDeepak Texas MNNIT", "Texas deshdeepak MNNIT", "Texas Desh Deepak MNNIT")) {
            for (query in listOf("Desh Deepak", "DeshDeepak")) {
                val directory = ContactCandidates()
                val result = directory.lookup(query, listOf("Deepak", "Deepak Sharma", saved).map(::contact))
                assertThat(result).contains(saved)
                assertThat(directory.choices).isEmpty()
            }
        }
    }

    @Test fun lookup_twoLabeledCompoundNames_asksWhichContact() {
        val directory = ContactCandidates()
        directory.lookup("Desh Deepak", listOf("DeshDeepak Texas", "DeshDeepak Office", "Deepak").map(::contact))
        assertThat(directory.choices.map { it.name }).containsExactly("DeshDeepak Texas", "DeshDeepak Office")
    }

    @Test fun lookup_distinctContactsDifferOnlyBySpacing_offersBoth() {
        val directory = ContactCandidates()
        directory.lookup("Desh Deepak", listOf("Deepak", "DeshDeepak", "Desh Deepak").map(::contact))
        assertThat(directory.choices.map { it.name }).containsExactly("DeshDeepak", "Desh Deepak")
    }

    @Test fun clear_scoreAndMarginBoundaries_requireBothThresholds() {
        val matcher = ContactMatcher()
        fun ranked(vararg scores: Int) = scores.map { ContactMatcher.Candidate(contact("Alex"), it) }
        assertThat(matcher.clear(ranked(90,80))).isTrue()
        assertThat(matcher.clear(ranked(90,81))).isFalse()
        assertThat(matcher.clear(ranked(89,65))).isFalse()
        assertThat(matcher.alternatives(ranked(91,83))).hasSize(1)
        assertThat(matcher.alternatives(ranked(69))).isEmpty()
    }

    @Test fun lookup_aliasAndPrimaryNumber_usesLocalIdentity() {
        val directory = ContactCandidates()
        val c = contact("Pawan").copy(lookupKey = "stable", phones = listOf(
            ContactPhone("1111111111"), ContactPhone("2222222222", isPrimary = true)))
        directory.aliasLookup = { mapOf(NameNormalizer.key("Papa") to "stable") }
        val reply = directory.lookup("Papa", listOf(c))
        assertThat(reply).contains("2222")
        assertThat(reply).doesNotContain("2222222222")
        assertThat(directory.choices).isEmpty()
    }
}
