package com.kanhaji.vaani.ui.keypad

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.vaani.ui.keypad.components.DialPadGrid
import com.kanhaji.vaani.ui.keypad.components.NumberDisplayBar
import com.kanhaji.vaani.ui.keypad.components.T9SuggestionList
import com.kanhaji.vaani.ui.keypad.components.playDtmfTone

@Composable
fun KeypadTab(
    viewModel: KeypadViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val shell = LocalShellController.current
    val clipboard = LocalClipboardManager.current
    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 65) }.getOrNull()
    }

    DisposableEffect(toneGenerator) {
        onDispose { toneGenerator?.release() }
    }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            shell.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 12.dp)
    ) {
        T9SuggestionList(
            suggestions = state.suggestions,
            onFillNumber = viewModel::setNumber,
            onDialNumber = { viewModel.placeCall(it) },
            modifier = Modifier.weight(1f)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.availableSims.size > 1) {
                val activeSim = state.availableSims.firstOrNull { it.id == state.selectedSimId }
                AssistChip(
                    onClick = viewModel::cycleSim,
                    label = { Text(activeSim?.label ?: "Select SIM") },
                    leadingIcon = { Icon(Icons.Filled.SimCard, contentDescription = null) }
                )
            }

            NumberDisplayBar(
                input = state.input,
                onPaste = { clipboard.getText()?.text?.let(viewModel::setNumber) },
                onBackspace = viewModel::backspace,
                onClear = viewModel::clear
            )

            Spacer(modifier = Modifier.height(6.dp))

            DialPadGrid(
                onKeyPress = { digit ->
                    playDtmfTone(toneGenerator, digit)
                    viewModel.appendDigit(digit)
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            FloatingActionButton(
                onClick = { viewModel.placeCall() },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(width = 96.dp, height = 56.dp)
            ) {
                Icon(Icons.Filled.Call, contentDescription = "Call", modifier = Modifier.size(ButtonDefaults.IconSize * 1.4f))
            }
        }
    }
}
