package com.kanhaji.vaani.domain.assistant

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PrivatePhoneSpansTest {
    @Test fun replace_dateAndPrivateDestination_retainsDateWithoutSharingNumber() {
        val numbers = mutableListOf<String>()
        val result = PrivatePhoneSpans.replace("Call 9876/1234 on 2027-01-04") {
            numbers.add(it)
            "[recipient]"
        }
        assertThat(numbers).containsExactly("98761234")
        assertThat(result).isEqualTo("Call [recipient] on JANUARY 4 of 2027")
    }

    @Test fun replace_twoNumbersWithNegationAndSuffix_keepsMeaningAndDistinctReferences() {
        val numbers = mutableListOf<String>()
        val result = PrivatePhoneSpans.replace("Don't use 98743987, use +91 98765 43210 in 5 minutes, or mobile ending in 4821") {
            numbers.add(it); "[ref${numbers.size}]"
        }
        assertThat(numbers).containsExactly("98743987", "+919876543210").inOrder()
        assertThat(result).isEqualTo("Don't use [ref1], use [ref2] in 5 minutes, or mobile ending in 4821")
    }

    @Test fun replace_spokenHindiEnglishAndRepetitions_staysLocal() {
        val numbers = mutableListOf<String>()
        val result = PrivatePhoneSpans.replace("Actually it's double nine आठ seven triple चार, please ask tomorrow") {
            numbers.add(it); "[recipient]"
        }
        assertThat(numbers).containsExactly("9987444")
        assertThat(result).contains("Actually it's [recipient], please ask tomorrow")
    }
}
