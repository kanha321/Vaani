package com.kanhaji.vaani.transfer

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.feature.settings.presentation.viewmodel.SettingsViewModel
import com.kanhaji.vaani.domain.CallRecordingRepository
import com.kanhaji.vaani.domain.CallTranscriptRepository
import com.kanhaji.vaani.domain.GeminiSettingsRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import com.kanhaji.vaani.model.SavedCallRecording
import org.koin.compose.koinInject

@Composable
internal fun CallTransferAction(importing: Boolean, theme: SettingsViewModel) {
    val context = LocalContext.current
    val shell = LocalShellController.current
    val recordings: CallRecordingRepository = koinInject()
    val transcripts: CallTranscriptRepository = koinInject()
    val settings: GeminiSettingsRepository = koinInject()
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }

    fun transfer(uri: Uri) {
        if (working) return
        working = true
        scope.launch {
            try {
                recordings.awaitLoaded()
                transcripts.awaitLoaded()
                val message = if (importing) {
                    val (manifest, summary) = withContext(Dispatchers.IO) {
                        importArchive(context, uri, recordings, transcripts)
                    }
                    manifest.dialer.restore(settings)
                    manifest.appearance.events().forEach(theme::onEvent)
                    summary
                } else {
                    val appearance = TransferAppearance(theme.uiState.value.settings)
                    val missing = withContext(Dispatchers.IO) {
                        CallArchive.export(
                            requireNotNull(context.contentResolver.openOutputStream(uri, "wt")),
                            context.contentResolver, exportRecordingIndex(context, recordings), transcripts.sessions.value,
                            TransferDialerSettings(settings.config.value), appearance
                        )
                    }
                    "Export complete. $missing recordings unavailable."
                }
                shell.showSnackbar(message)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("VaaniTransfer", "Call archive operation failed", error)
                shell.showSnackbar(if (importing) "Could not complete import. You can retry." else "Could not export Vaani data")
            } finally {
                working = false
            }
        }
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::transfer) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(::transfer) }
    TextButton(enabled = !working, onClick = {
        if (importing) open.launch(arrayOf("application/zip", "application/octet-stream"))
        else create.launch("vaani-call-history.zip")
    }) {
        if (working) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(if (working) "Transferring…" else if (importing) "Import from Vaani" else "Export to vDialer")
    }
}

private val importLock = Mutex()
private val legacyIndexJson = Json { ignoreUnknownKeys = true }

private fun exportRecordingIndex(context: Context, repository: CallRecordingRepository): List<SavedCallRecording> {
    val index = File(context.filesDir, "vaani_call_recordings.json")
    return runCatching {
        legacyIndexJson.decodeFromString<List<SavedCallRecording>>(index.readText())
    }.getOrElse { repository.recordings.value }
}

private suspend fun importArchive(
    context: Context, uri: Uri, recordings: CallRecordingRepository, transcripts: CallTranscriptRepository
): Pair<CallArchiveManifest, String> = importLock.withLock {
    val folder = kotlin.io.path.createTempDirectory(context.cacheDir.toPath(), "vaani-import-").toFile()
    try {
        val manifest = requireNotNull(context.contentResolver.openInputStream(uri)).use { CallArchive.stage(it, folder) }
        val existingRecordings = recordings.recordings.value.map { it.id }.toSet()
        val existingTranscripts = transcripts.sessions.value.map { it.sessionId }.toSet()
        val newRecordings = manifest.recordings.filterNot { it.id in existingRecordings }
        val newTranscripts = manifest.transcripts.filterNot { it.sessionId in existingTranscripts }
        require(existingRecordings.size + newRecordings.size <= CallArchive.MAX_RECORDINGS)
        require(existingTranscripts.size + newTranscripts.size <= CallArchive.MAX_TRANSCRIPTS)
        newRecordings.forEach {
            val destination = recordings.createOutputFile("import_${it.id}")
            File(folder, it.filePath).copyTo(destination, overwrite = true)
            recordings.saveRecording(it.copy(filePath = destination.absolutePath))
        }
        newTranscripts.forEach { transcripts.saveSession(it) }
        val existing = manifest.recordings.size + manifest.transcripts.size - newRecordings.size - newTranscripts.size
        manifest to "Imported ${newRecordings.size} recordings and ${newTranscripts.size} transcripts. " +
            "$existing already present, ${manifest.missingRecordings} unavailable."
    } finally {
        folder.deleteRecursively()
    }
}
