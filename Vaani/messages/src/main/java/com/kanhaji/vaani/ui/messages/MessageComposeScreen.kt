package com.kanhaji.vaani.ui.messages

import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kanhaji.core.navigation.navigator.LocalNavigator
import com.kanhaji.core.navigation.screen.NavScreen
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.vaani.design.LocalSuiteBack
import kotlinx.serialization.Serializable

@Serializable
data class MessageComposeScreen(val draft: String? = null) : NavScreen {
    @Composable override fun Content() {
        val navigator = LocalNavigator.current
        val back = LocalSuiteBack.current
        val context = LocalContext.current
        val shell = com.kanhaji.core.shell.controller.LocalShellController.current
        var recipient by rememberSaveable { mutableStateOf("") }
        val pickPhone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data
            if (uri != null) runCatching {
                context.contentResolver.query(uri, arrayOf(Phone.NUMBER), null, null, null)?.use {
                    if (it.moveToFirst()) recipient = it.getString(0)
                }
            }
        }
        val scroll = rememberScrollState()
        SuiteScrollScaffold(
            title = "New message",
            showBack = true,
            onBack = back,
            canExpand = { !scroll.canScrollBackward }
        ) { padding ->
            Column(
                Modifier.imePadding().verticalScroll(scroll).padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MessageTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("To") },
                    placeholder = { Text("Phone number") },
                    trailingIcon = {
                        IconButton(onClick = {
                            val request = android.content.Intent(android.content.Intent.ACTION_PICK, Phone.CONTENT_URI)
                            val preferred = android.content.Intent(request).setComponent(android.content.ComponentName(
                                "com.kanhaji.vaani.contacts", "com.kanhaji.vaani.contacts.PhonePickerActivity"
                            ))
                            if (runCatching { pickPhone.launch(preferred) }.isFailure &&
                                runCatching { pickPhone.launch(request) }.isFailure) {
                                shell.showSnackbar("No contacts app can choose a phone number")
                            }
                        }) {
                            Icon(Icons.Outlined.PersonAdd, contentDescription = "Choose contact")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true
                )
                TextButton(enabled = recipient.any(Char::isDigit), onClick = {
                    navigator.navigate(MessageThreadScreen(recipient.trim(), draft))
                }) { Text("Open conversation") }
            }
        }
    }
}
