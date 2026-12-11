package com.kanhaji.vaani.domain

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PendingDeleteStoreTest {

    @Test
    fun stageRestoreAndCommit_preventsDuplicateOrCanceledCommits() = runTest {
        val committed = mutableListOf<String>()
        val store = PendingDeleteStore<String, String>(this, { it }) { committed.add(it) }

        store.stage("a")
        store.stage("b")
        assertThat(store.staged.value.keys).containsExactly("a", "b")

        store.restore("a")
        store.commit("a") // Restored already -> must not commit
        store.commit("b")
        store.commit("b") // Already committed -> must commit only once
        runCurrent()

        assertThat(committed).containsExactly("b")
        assertThat(store.staged.value).isEmpty()
    }
}
