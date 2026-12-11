package com.kanhaji.vaani.ui.contacts.detail

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.data.ContactExtrasReader
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.model.CallDirection
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactDraft
import com.kanhaji.vaani.model.ContactExtraInfo
import com.kanhaji.vaani.model.ContactLabeledValue
import com.kanhaji.vaani.model.ContactPhone
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeCallLogRepository
import com.kanhaji.vaani.testutil.FakeContactsRepository
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun selectContact_loadsDetailsExtrasAndMatchingCallLogs() = runTest {
        val alice = Contact("c1", "Alice", listOf(ContactPhone("+91 9876543210", "Mobile")), isStarred = true)
        val bob = Contact("c2", "Bob", listOf(ContactPhone("111", "Mobile"), ContactPhone("222", "Work")))
        val contactsRepo = FakeContactsRepository(listOf(alice, bob))
        val callLogRepo = FakeCallLogRepository(
            listOf(
                CallLogEntry(1L, number = "9876543210", direction = CallDirection.INCOMING, timestampMs = 5_000L, durationSeconds = 40L),
                CallLogEntry(2L, number = "5550000000", direction = CallDirection.OUTGOING, timestampMs = 4_000L, durationSeconds = 10L)
            )
        )
        val extras = object : ContactExtrasReader {
            override suspend fun load(contactId: String) = ContactExtraInfo(
                emails = listOf(ContactLabeledValue("alice@example.com", "Work")),
                organization = "Engineer · Vaani"
            )
        }
        val controller = FakeCallController()
        val starredUpdates = mutableListOf<Pair<String, Boolean>>()
        val writeRepo = object : ContactWriteRepository {
            override suspend fun loadDraft(contactId: String) = DialerResult.Failure(DialerError.PlatformFailure("Unused"))
            override suspend fun saveDraft(draft: ContactDraft) = DialerResult.Success("")
            override suspend fun setStarred(contactId: String, starred: Boolean): DialerResult<Unit> {
                starredUpdates += contactId to starred
                return DialerResult.Success(Unit)
            }
            override suspend fun deleteContact(contactId: String) = DialerResult.Success(Unit)
        }
        val vm = ContactDetailViewModel(contactsRepo, callLogRepo, controller, extrasReader = extras, contactWriteRepository = writeRepo)

        vm.uiState.test {
            awaitItem()
            vm.selectContact("c1")
            runCurrent()
            val state = expectMostRecentItem()
            assertThat(state.contact?.displayName).isEqualTo("Alice")
            assertThat(state.extraInfo.organization).isEqualTo("Engineer · Vaani")
            assertThat(state.extraInfo.emails).hasSize(1)
            assertThat(state.recentCalls.map { it.id }).containsExactly(1L)

            vm.toggleStarred()
            runCurrent()
            assertThat(starredUpdates).containsExactly("c1" to false)

            vm.requestPrimaryCall()
            assertThat(controller.placedCalls).containsExactly("+91 9876543210" to null)

            vm.selectContact("c2")
            runCurrent()
            expectMostRecentItem()
            vm.requestPrimaryCall()
            runCurrent()
            val callPicker = expectMostRecentItem()
            assertThat(callPicker.showNumberPicker).isTrue()
            assertThat(callPicker.numberPickerPurpose).isEqualTo(NumberPickerPurpose.CALL)
            vm.dialNumber("222")
            runCurrent()
            assertThat(expectMostRecentItem().showNumberPicker).isFalse()

            vm.requestMessageNumberPicker()
            runCurrent()
            assertThat(expectMostRecentItem().numberPickerPurpose).isEqualTo(NumberPickerPurpose.MESSAGE)
            assertThat(controller.placedCalls).containsExactly("+91 9876543210" to null, "222" to null).inOrder()
        }
    }
}
