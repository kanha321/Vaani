package com.kanhaji.vaani.ui.incall.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils
import com.kanhaji.vaani.model.ActiveCallPhase
import com.kanhaji.vaani.model.ActiveCallState

@Composable
fun InCallCallerHeader(
    call: ActiveCallState,
    elapsedSeconds: Long,
    modifier: Modifier = Modifier
) {
    val title = PhoneNumberUtils.maskPhoneNumber(
        call.contactName?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Unknown" }
    )
    val initial = title.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val statusText = when (call.phase) {
        ActiveCallPhase.SELECT_SIM -> "Choose SIM"
        ActiveCallPhase.DIALING -> "Dialing..."
        ActiveCallPhase.RINGING -> "Incoming call"
        ActiveCallPhase.ACTIVE -> PhoneNumberUtils.formatCallDuration(elapsedSeconds)
        ActiveCallPhase.HOLDING -> "On hold · ${PhoneNumberUtils.formatCallDuration(elapsedSeconds)}"
        ActiveCallPhase.DISCONNECTING -> "Disconnecting..."
        ActiveCallPhase.DISCONNECTED -> "Call ended"
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        call.simLabel?.let { sim ->
            AssistChip(onClick = {}, label = { Text(sim) })
            Spacer(modifier = Modifier.height(10.dp))
        }
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        if (!call.contactName.isNullOrBlank() && call.number.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = PhoneNumberUtils.maskPhoneNumber(call.number),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = statusText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}
