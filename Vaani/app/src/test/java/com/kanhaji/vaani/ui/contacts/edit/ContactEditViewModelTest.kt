package com.kanhaji.vaani.ui.contacts.edit

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kanhaji.vaani.domain.ContactWriteRepository
import com.kanhaji.vaani.model.ContactDraft
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.model.EditablePhoneField
import com.kanhaji.vaani.model.PhoneTypeOption
import com.kanhaji.vaani.testutil.FakeDialerRoleChecker
import com.kanhaji.vaani.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactEditViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun initializeAndSave_editContact_loadsUpdatesSavesAndDeletes() = runTest {
        val savedDrafts = mutableListOf<ContactDraft>()
        val deletedIds = mutableListOf<String>()
        val repo = object : ContactWriteRepository {
            override suspend fun loadDraft(contactId: String) = DialerResult.Success(
                ContactDraft(contactId = contactId, writableRawContactId = 7L, givenName = "Alice", phones = listOf(EditablePhoneField("p0", "111")))
            )
            override suspend fun saveDraft(draft: ContactDraft): DialerResult<String> {
                savedDrafts += draft
                return DialerResult.Success(draft.contactId ?: "new_1")
            }
            override suspend fun setStarred(contactId: String, starred: Boolean) = DialerResult.Success(Unit)
            override suspend fun deleteContact(contactId: String): DialerResult<Unit> {
                deletedIds += contactId
                return DialerResult.Success(Unit)
            }
        }
        val vm = ContactEditViewModel(repo, FakeDialerRoleChecker())

        vm.uiState.test {
            awaitItem()
            vm.initialize("c1", null)
            runCurrent()
            val loaded = expectMostRecentItem()
            assertThat(loaded.isEditMode).isTrue()
            assertThat(loaded.draft.givenName).isEqualTo("Alice")

            vm.cyclePhoneType("p0")
            vm.updateDraft { it.copy(company = "Vaani", isStarred = true) }
            vm.save()
            runCurrent()
            val afterSave = expectMostRecentItem()
            assertThat(afterSave.savedContactId).isEqualTo("c1")
            assertThat(savedDrafts.single().phones.single().type).isEqualTo(PhoneTypeOption.HOME)
            assertThat(savedDrafts.single().isStarred).isTrue()

            vm.confirmDelete()
            runCurrent()
            assertThat(expectMostRecentItem().deleted).isTrue()
            assertThat(deletedIds).containsExactly("c1")
        }
    }
}
