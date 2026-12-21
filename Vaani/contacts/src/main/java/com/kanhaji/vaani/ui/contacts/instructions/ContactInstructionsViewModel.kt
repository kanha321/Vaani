package com.kanhaji.vaani.ui.contacts.instructions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.data.ContactInstructionDao
import com.kanhaji.vaani.data.ContactInstructionRow
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.model.DialerResult
import com.kanhaji.vaani.routes.ContactInstructionContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class ContactInstructionsViewModel(
    private val dao: ContactInstructionDao,
    private val contacts: ContactsRepository
) : ViewModel() {
    val feedback = MutableStateFlow<String?>(null)
    val rows = dao.observeAll().catch {
        feedback.value = "Could not load saved instructions."
        emit(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val available = contacts.contacts
    val directoryReady = MutableStateFlow<Boolean?>(null)
    val saving = MutableStateFlow(false)

    fun refresh() = viewModelScope.launch { directoryReady.value = contacts.refresh() is DialerResult.Success }

    fun save(key: String, text: String, done: () -> Unit) = edit(done) {
        val value = text.trim()
        if (value.isEmpty() || value.length > ContactInstructionContract.MAX_LENGTH ||
            contacts.refresh() !is DialerResult.Success || !hasContact(key))
            return@edit "Choose an available contact and enter an instruction."
        dao.save(ContactInstructionRow(key, value))
        null
    }

    fun remove(key: String, done: () -> Unit) = edit(done) { dao.remove(key); null }

    fun reassign(oldKey: String, newKey: String, done: () -> Unit) = edit(done) {
        if (contacts.refresh() !is DialerResult.Success || !hasContact(newKey) || dao.reassign(oldKey, newKey) != 1) {
            "Choose an available contact without saved instructions."
        } else null
    }

    private fun hasContact(key: String) = directoryReady.value == true &&
        ContactInstructionContract.isValidKey(key) && available.value.any { it.lookupKey == key && it.phones.isNotEmpty() }

    private fun edit(done: () -> Unit, operation: suspend () -> String?) {
        if (!saving.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                feedback.value = operation()
                if (feedback.value == null) done()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                feedback.value = "Could not save the change."
            } finally {
                saving.value = false
            }
        }
    }
}
