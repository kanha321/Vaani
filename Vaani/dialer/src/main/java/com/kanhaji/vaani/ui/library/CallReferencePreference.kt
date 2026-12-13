package com.kanhaji.vaani.ui.library

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel

@Composable
internal fun CallReferencePreference(model: ReferenceLibraryViewModel = koinViewModel()) {
    val config by model.config.collectAsStateWithLifecycle()
    val status by model.status.collectAsStateWithLifecycle()
    Text("Call references are optional and shared by Practice and live cellular calls.")
    ReferencePicker(model, config.callReferenceIds, saveForCalls = true, onSelection = model::saveCallReferences)
    status?.let { Text(it) }
}
