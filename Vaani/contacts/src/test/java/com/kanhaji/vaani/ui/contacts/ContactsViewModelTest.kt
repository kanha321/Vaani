package com.kanhaji.vaani.ui.contacts

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.model.Contact
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactsViewModelTest {
    @get:Rule
    val dispatcher = MainDispatcherRule()

    @Test
    fun refresh_emptyProviderResponse_finishesLoadingWithAnEmptyList() = runTest {
        val finishRefresh = CompletableDeferred<DialerResult<Unit>>()
        val repository = object : ContactsRepository {
            override val contacts = MutableStateFlow<List<Contact>>(emptyList())
            override suspend fun refresh() = finishRefresh.await()
            override fun lookupByNumber(number: String): Contact? = null
        }
        val viewModel = ContactsViewModel(repository)

        viewModel.uiState.test {
            viewModel.refresh()
            assertThat(awaitItem().isLoading).isTrue()

            finishRefresh.complete(DialerResult.Success(Unit))

            val state = awaitItem()
            assertThat(state.isLoading).isFalse()
            assertThat(state.contacts).isEmpty()
        }
    }
}
