package com.kanhaji.vaani.ui.keypad

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SimAccount
import com.kanhaji.vaani.testutil.FakeCallController
import com.kanhaji.vaani.testutil.FakeContactsRepository
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KeypadViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun openRequest_sameRequestReapplied_preservesEdits() = runTest {
        val vm = KeypadViewModel(FakeContactsRepository(), FakeCallController())

        vm.uiState.test {
            awaitItem()
            vm.openRequest("first", "555-0100")
            assertThat(expectMostRecentItem().input).isEqualTo("5550100")

            vm.appendDigit("2")
            vm.openRequest("first", "555-0100")

            assertThat(expectMostRecentItem().input).isEqualTo("55501002")
        }
    }

    @Test
    fun openRequest_newRequestWithoutNumber_clearsPreviousInput() = runTest {
        val vm = KeypadViewModel(FakeContactsRepository(), FakeCallController())

        vm.uiState.test {
            awaitItem()
            vm.openRequest("first", "5550100")
            assertThat(expectMostRecentItem().input).isEqualTo("5550100")

            vm.openRequest("second", null)

            assertThat(expectMostRecentItem().input).isEmpty()
        }
    }

    @Test
    fun appendDigit_withT9Digits_updatesInputAndSuggestions() = runTest {
        // Arrange
        val contacts = FakeContactsRepository(
            listOf(Contact("1", "Alice", listOf(ContactPhone("9876543210"))))
        )
        val controller = FakeCallController()
        val vm = KeypadViewModel(contacts, controller)

        // Act & Assert
        vm.uiState.test {
            assertThat(awaitItem().input).isEmpty()
            vm.appendDigit("2")
            vm.appendDigit("5")
            vm.appendDigit("4")
            val latest = expectMostRecentItem()
            assertThat(latest.input).isEqualTo("254")
            assertThat(latest.suggestions.map { it.displayName }).containsExactly("Alice")
        }
    }

    @Test
    fun placeCall_withDualSimSelected_passesSelectedSimId() = runTest {
        // Arrange
        val contacts = FakeContactsRepository()
        val controller = FakeCallController().apply {
            setSims(
                listOf(
                    SimAccount("sim1", "SIM 1", 0),
                    SimAccount("sim2", "SIM 2", 1)
                )
            )
        }
        val vm = KeypadViewModel(contacts, controller)

        vm.uiState.test {
            awaitItem()
            vm.setNumber("+919876543210")
            vm.cycleSim()
            val latest = expectMostRecentItem()
            assertThat(latest.selectedSimId).isEqualTo("sim2")

            // Act
            vm.placeCall()

            // Assert
            assertThat(controller.placedCalls).containsExactly("+919876543210" to "sim2")
        }
    }

    @Test
    fun placeCall_whenPermissionMissing_setsErrorMessage() = runTest {
        // Arrange
        val contacts = FakeContactsRepository()
        val controller = FakeCallController().apply {
            placeCallResult = DialerResult.Failure(DialerError.MissingPermission)
        }
        val vm = KeypadViewModel(contacts, controller)

        vm.uiState.test {
            awaitItem()
            vm.setNumber("12345")

            // Act
            vm.placeCall()
            val latest = expectMostRecentItem()

            // Assert
            assertThat(latest.errorMessage).contains("permission")
        }
    }
}
