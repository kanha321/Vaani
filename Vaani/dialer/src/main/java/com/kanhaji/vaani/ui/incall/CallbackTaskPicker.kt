package com.kanhaji.vaani.ui.incall

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.vaani.telecom.scheduling.CallbackCoordinator
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun CallbackTaskPicker(callId: String?, active: Boolean) {
    val callbacks: CallbackCoordinator = koinInject()
    val state by callbacks.choices.collectAsStateWithLifecycle()
    val choices = state?.takeIf { if (active) it.callId == callId else it.ended } ?: return
    val scope = rememberCoroutineScope()
    Column {
        Text("Which task did you handle?")
        choices.tasks.forEach { task ->
            TextButton(onClick = { scope.launch { callbacks.chooseHandled(choices.callId, task) } }) { Text(task.draft.goal) }
        }
        TextButton(onClick = { callbacks.dismiss(choices.callId) }) { Text("Leave unfinished") }
    }
}
