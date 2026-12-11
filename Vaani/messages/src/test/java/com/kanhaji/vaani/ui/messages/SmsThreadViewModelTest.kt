package com.kanhaji.vaani.ui.messages

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.SmsRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.messages.MessagingEnvironment
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.ContactPhone
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.SimAccount
import com.kanhaji.vaani.model.SmsDeliveryStatus
import com.kanhaji.vaani.model.SmsMessageItem
import com.kanhaji.vaani.model.SmsMessageType
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SmsThreadViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun sendMessage_withSecondSimSelected_usesSelectedSubscription() = runTest {
        val threadFlow = MutableStateFlow(
            listOf(SmsMessageItem("1", "9876543210", "Hey!", 1_000L, SmsMessageType.INCOMING))
        )
        val sentGate = CompletableDeferred<Unit>()
        val sentPayloads = mutableListOf<Triple<String, String, Int?>>()
        var nextSendResult: DialerResult<Unit> = DialerResult.Success(Unit)
        val smsRepo = object : SmsRepository {
            override fun observeThread(address: String): Flow<List<SmsMessageItem>> = threadFlow
            override suspend fun refreshThread(address: String) = DialerResult.Success(Unit)
            override suspend fun sendSms(address: String, body: String, subscriptionId: Int?): DialerResult<Unit> {
                sentGate.await()
                sentPayloads += Triple(address, body, subscriptionId)
                if (nextSendResult is DialerResult.Success) {
                    threadFlow.value = threadFlow.value + SmsMessageItem("2", address, body, 2_000L, SmsMessageType.OUTGOING, SmsDeliveryStatus.SENT, subscriptionId)
                }
                return nextSendResult
            }
            override suspend fun retryFailedSms(messageId: String) = DialerResult.Success(Unit)
            override suspend fun deleteFailedSms(messageId: String) = Unit
        }
        val contactsRepo = object : ContactsRepository {
            private val alice = Contact("c1", "Alice", listOf(ContactPhone("9876543210")))
            override val contacts = MutableStateFlow(listOf(alice))
            override suspend fun refresh() = DialerResult.Success(Unit)
            override fun lookupByNumber(number: String) = alice.takeIf { number == "9876543210" }
        }
        val access = object : MessagingEnvironment {
            override val availableSims = MutableStateFlow(listOf(
                SimAccount("s1", "SIM 1", 0, subscriptionId = 11),
                SimAccount("s2", "SIM 2", 1, subscriptionId = 22)
            ))
            override fun canRead() = true
            override fun refreshSims() = Unit
        }
        val vm = SmsThreadViewModel(smsRepo, contactsRepo, access)

        vm.uiState.test {
            assertThat(awaitItem().isLoading).isTrue()
            vm.openThread("9876543210", null, null)
            runCurrent()
            val initial = expectMostRecentItem()
            assertThat(initial.displayName).isEqualTo("Alice")
            assertThat(initial.messages).hasSize(1)
            assertThat(initial.isLoading).isFalse()

            vm.cycleSim()
            vm.updateDraft("Hello Alice")
            runCurrent()
            vm.sendMessage()
            runCurrent()
            assertThat(expectMostRecentItem().isSending).isTrue()
            sentGate.complete(Unit)
            runCurrent()

            val afterSend = expectMostRecentItem()
            assertThat(sentPayloads).containsExactly(Triple("9876543210", "Hello Alice", 22))
            assertThat(afterSend.messages).hasSize(2)
            assertThat(afterSend.isSending).isFalse()
            assertThat(afterSend.draftText).isEmpty()

            nextSendResult = DialerResult.Failure(DialerError.MissingPermission)
            vm.updateDraft("Retry draft")
            runCurrent()
            vm.sendMessage()
            runCurrent()
            val afterDenied = expectMostRecentItem()
            assertThat(afterDenied.draftText).isEqualTo("Retry draft")
            assertThat(afterDenied.errorMessage).isEqualTo("SMS permission required")
        }
    }
}
