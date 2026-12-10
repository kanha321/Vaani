package com.kanhaji.vaani.ui.contacts

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeContactsRepository
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun onContactClicked_singlePhone_dialsImmediately() = runTest {
        // Arrange
        val single = Contact("1", "Alice", listOf(ContactPhone("9876543210")))
        val repo = FakeContactsRepository(listOf(single))
        val controller = FakeCallController()
        val vm = ContactsViewModel(repo, controller)

        // Act
        vm.onContactClicked(single)

        // Assert
        assertThat(controller.placedCalls).containsExactly("9876543210" to null)
    }

    @Test
    fun onContactClicked_multiplePhones_opensNumberPickerDialog() = runTest {
        // Arrange
        val multi = Contact(
            "2",
            "Bob",
            listOf(ContactPhone("111", "Mobile"), ContactPhone("222", "Work"))
        )
        val repo = FakeContactsRepository(listOf(multi))
        val controller = FakeCallController()
        val vm = ContactsViewModel(repo, controller)

        // Act & Assert
        vm.uiState.test {
            awaitItem()
            vm.onContactClicked(multi)
            val state = expectMostRecentItem()
            assertThat(state.pendingNumberPickerContact).isEqualTo(multi)
            assertThat(controller.placedCalls).isEmpty()
        }
    }
}
