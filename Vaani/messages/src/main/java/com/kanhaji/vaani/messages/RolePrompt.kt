package com.kanhaji.vaani.messages

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.routes.SuiteRoute

@Composable
fun RolePrompt(route: SuiteRoute, onChanged: () -> Unit) {
    val context = LocalContext.current
    val shell = LocalShellController.current
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChanged() }
    val runtime = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS,
        Manifest.permission.RECEIVE_MMS, Manifest.permission.RECEIVE_WAP_PUSH, Manifest.permission.POST_NOTIFICATIONS,
        Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CONTACTS)
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (MessagingRole.held(context)) permissions.launch(runtime)
        onChanged()
    }
    Column {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Set up vMessages", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Make vMessages your default SMS app to send, receive, and read conversations.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (MessagingRole.held(context)) permissions.launch(runtime)
                        else MessagingRole.request(context)?.let(role::launch) ?: shell.showSnackbar("SMS role unavailable")
                    }) { Text(if (MessagingRole.held(context)) "Grant access" else "Set default") }
                    TextButton(onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        runCatching { context.startActivity(intent) }
                    }) { Text("App settings") }
                }
            }
        }
        TextButton(onClick = {
            if (!SuiteIntents.openSystem(context, route)) shell.showSnackbar("No other messaging app found")
        }) { Text("Open system messaging") }
    }
}
