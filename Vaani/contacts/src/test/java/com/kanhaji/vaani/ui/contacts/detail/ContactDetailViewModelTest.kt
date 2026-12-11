package com.kanhaji.vaani.ui.contacts.detail

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.data.ContactExtrasReader
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactExtraInfo
import com.kanhaji.vaani.model.ContactLabeledValue
import com.kanhaji.vaani.model.ContactPhone
import com.kanhaji.vaani.model.DialerResult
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
    fun selectContact_withStoredContact_loadsDetailsAndExtras() = runTest {
        val alice = Contact("c1", "Alice", listOf(ContactPhone("+91 9876543210", "Mobile")), isStarred = true)
        val contactsRepo = FakeContactsRepository(listOf(alice))
        val extras = object : ContactExtrasReader {
            override suspend fun load(contactId: String) = ContactExtraInfo(
                emails = listOf(ContactLabeledValue("alice@example.com", "Work")),
                organization = "Engineer · Vaani"
            )
        }
        val vm = ContactDetailViewModel(contactsRepo, extras, ContactWriteRepository.NoOp)

        vm.uiState.test {
            awaitItem()
            vm.selectContact("c1")
            runCurrent()
            val state = expectMostRecentItem()
            assertThat(state.contact?.displayName).isEqualTo("Alice")
            assertThat(state.extraInfo.organization).isEqualTo("Engineer · Vaani")
            assertThat(state.extraInfo.emails).hasSize(1)
            assertThat(state.isLoading).isFalse()
        }
    }

    @Test
    fun toggleStarred_alreadyStarredContact_clearsStar() = runTest {
        val contact = Contact("c1", "Alice", emptyList(), isStarred = true)
        val starredUpdates = mutableListOf<Pair<String, Boolean>>()
        val writer = object : ContactWriteRepository by ContactWriteRepository.NoOp {
            override suspend fun setStarred(contactId: String, starred: Boolean): DialerResult<Unit> {
                starredUpdates += contactId to starred
                return DialerResult.Success(Unit)
            }
        }
        val vm = ContactDetailViewModel(FakeContactsRepository(listOf(contact)), ContactExtrasReader.Empty, writer)

        vm.uiState.test {
            awaitItem()
            vm.selectContact(contact.id)
            runCurrent()
            expectMostRecentItem()

            vm.toggleStarred()
            runCurrent()

            assertThat(starredUpdates).containsExactly(contact.id to false)
        }
    }
}
