package com.kanhaji.vaani.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanhaji.vaani.data.library.ReferenceLibraryStore
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import com.kanhaji.vaani.domain.library.ReferenceAccessException
import com.kanhaji.vaani.domain.library.ReferenceBookSelection
import com.kanhaji.vaani.domain.library.ReferenceDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class ReferenceLibraryViewModel(
    private val store: ReferenceLibraryStore,
    private val settings: GeminiSettingsRepository
) : ViewModel() {
    val documents = store.documents
    val config = settings.config
    private val _draft = MutableStateFlow<ReferenceDocument?>(null)
    val draft = _draft.asStateFlow()
    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _chapters = MutableStateFlow<List<Uri>>(emptyList())
    val chapters = _chapters.asStateFlow()

    fun saveCallReferences(ids: Set<String>) = work {
        store.snapshot(ids)
        settings.updateCallReferences(ids)
    }

    suspend fun snapshot(ids: Set<String>) = store.snapshot(ids)

    fun chooseChapterFiles(files: List<Uri>) {
        if (files.isEmpty() || _busy.value) return
        _status.value = null
        _chapters.value = files.distinct()
    }

    fun chooseChapterFolder(folder: Uri) = work {
        _chapters.value = store.listChapters(folder)
    }

    fun importBook(name: String, selection: ReferenceBookSelection<Uri>, replacing: String?, onDone: () -> Unit) = work {
        store.importBook(name, selection, replacing)
        onDone()
    }

    fun edit(id: String) = work {
        _draft.value = store.get(id) ?: throw ReferenceAccessException("This reference is no longer in the library.")
    }

    fun save(title: String, summary: String, book: String, bookIndex: Boolean, onDone: () -> Unit) = work {
        val doc = _draft.value ?: return@work
        if (title.isBlank()) throw ReferenceAccessException("Enter a title.")
        val bookName = book.trim().ifEmpty { null }
        store.save(doc.copy(title = title, summary = summary, book = bookName, bookIndex = bookIndex))
        onDone()
    }

    fun remove(id: String, onDone: () -> Unit) = work {
        store.remove(id)
        onDone()
    }

    fun removeBook(book: String, onDone: () -> Unit) = work {
        store.removeBook(book)
        onDone()
    }

    private fun work(action: suspend () -> Unit) {
        if (!_busy.compareAndSet(false, true)) return
        viewModelScope.launch {
            _status.value = null
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (expected: ReferenceAccessException) {
                _status.value = expected.message
            } catch (_: Exception) {
                _status.value = "Could not complete the reference library operation."
            } finally {
                _busy.value = false
            }
        }
    }
}
