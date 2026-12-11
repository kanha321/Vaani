package com.kanhaji.vaani.ui.scheduling

import android.content.ComponentName
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.kanhaji.core.shell.controller.LocalShellController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ContactNumberAction(onNumber: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shell = LocalShellController.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        scope.launch {
            val number = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(uri, arrayOf(Phone.NUMBER), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull()
            }
            if (number != null) onNumber(number) else shell.showSnackbar("Could not read the selected number")
        }
    }
    TextButton(onClick = {
        val request = Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)
        val vContacts = Intent(request).setComponent(
            ComponentName("com.kanhaji.vaani.contacts", "com.kanhaji.vaani.contacts.PhonePickerActivity")
        )
        if (runCatching { picker.launch(vContacts) }.isFailure && runCatching { picker.launch(request) }.isFailure) {
            shell.showSnackbar("No contacts app can choose a phone number")
        }
    }) { Text("Choose contact") }
}
