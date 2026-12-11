package com.kanhaji.vaani.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object MmsDownloads {
    private val active = MutableStateFlow<Set<String>>(emptySet())
    val activeIds = active.asStateFlow()

    @Synchronized
    fun start(id: String): Boolean {
        if (id in active.value) return false
        active.value += id
        return true
    }

    @Synchronized
    fun finish(id: String) {
        active.value -= id
    }
}
