package com.kanhaji.vaani.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Tracks temporarily hidden items while an Undo snackbar is visible before committing deletion. */
class PendingDeleteStore<K, T>(
    private val scope: CoroutineScope,
    private val keyOf: (T) -> K,
    private val onCommit: suspend (T) -> Unit
) {
    private val fallbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _staged = MutableStateFlow<Map<K, T>>(emptyMap())
    val staged: StateFlow<Map<K, T>> = _staged.asStateFlow()

    fun stage(item: T) {
        _staged.update { it + (keyOf(item) to item) }
    }

    fun restore(item: T) {
        _staged.update { it - keyOf(item) }
    }

    fun commit(item: T) {
        val key = keyOf(item)
        var removed: T? = null
        _staged.update { current ->
            removed = current[key]
            if (removed == null) current else current - key
        }
        val toCommit = removed ?: return
        val target = if (scope.isActive) scope else fallbackScope
        target.launch { onCommit(toCommit) }
    }

    fun clearAllStaged() {
        _staged.value = emptyMap()
    }

    fun commitAllPending() {
        val all = _staged.value.values.toList()
        if (all.isEmpty()) return
        _staged.value = emptyMap()
        val target = if (scope.isActive) scope else fallbackScope
        target.launch { all.forEach { onCommit(it) } }
    }
}
