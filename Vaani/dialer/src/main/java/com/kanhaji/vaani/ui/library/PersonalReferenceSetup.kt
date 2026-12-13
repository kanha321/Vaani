package com.kanhaji.vaani.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.vaani.design.LocalSuiteBack
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.domain.library.ReferenceAccessException
import com.kanhaji.vaani.domain.library.SessionReferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
internal fun PersonalReferenceSetup(
    model: ReferenceLibraryViewModel = koinViewModel(),
    content: @Composable (SessionReferences) -> Unit
) {
    val documents by model.documents.collectAsStateWithLifecycle(initialValue = null)
    val back = LocalSuiteBack.current
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var session by remember { mutableStateOf<SessionReferences?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var preparing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val current = session
    val catalog = documents
    when {
        current != null -> content(current)
        catalog?.isEmpty() == true -> {
            val empty = remember { SessionReferences(emptyList()) }
            content(empty)
        }
        else -> SuiteScrollScaffold(title = "Personal Live", showBack = true, onBack = back) { padding ->
            Column(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (catalog == null) {
                    CircularProgressIndicator()
                } else {
                    ReferencePicker(model, selection) { selection = it }
                    VaaniOutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !preparing, onClick = {
                        val approved = selection
                        preparing = true
                        status = null
                        scope.launch {
                            try {
                                session = model.snapshot(approved)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: ReferenceAccessException) {
                                status = error.message
                            } catch (_: Exception) {
                                status = "Could not prepare the selected reference files."
                            } finally {
                                preparing = false
                            }
                        }
                    }) { Text("Start Personal Live") }
                    status?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}
