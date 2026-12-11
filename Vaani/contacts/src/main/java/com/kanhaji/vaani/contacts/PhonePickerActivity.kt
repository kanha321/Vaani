package com.kanhaji.vaani.contacts

import android.content.ContentUris
import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.design.SuiteScrollScaffold
import com.kanhaji.core.shell.ui.ShellScaffold
import com.kanhaji.core.theme.composable.AppTheme
import com.kanhaji.vaani.navigation.ContactsPermission
import com.kanhaji.vaani.ui.components.VaaniLoading
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PhonePickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action != Intent.ACTION_PICK) { finish(); return }
        setContent {
            AppTheme {
                ShellScaffold(canPop = false, onBack = ::finish) {
                    val listState = rememberLazyListState()
                    SuiteScrollScaffold(
                        title = "Choose a phone number",
                        showBack = true,
                        onBack = ::finish,
                        canExpand = { !listState.canScrollBackward }
                    ) { pad ->
                        Column {
                            ContactsPermission(permissionModifier = Modifier.padding(pad)) {
                                val list by produceState<List<PhoneOption>?>(null) {
                                    value = withContext(Dispatchers.IO) { load() }
                                }
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentPadding = PaddingValues(
                                        top = pad.calculateTopPadding() + 8.dp,
                                        bottom = pad.calculateBottomPadding() + 16.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (list == null) item { VaaniLoading("Loading phone numbers") }
                                    else if (list.orEmpty().isEmpty()) item { Text("No phone numbers", Modifier.padding(16.dp)) }
                                    items(list.orEmpty(), key = { it.id }) { phone ->
                                        VaaniOutlinedCard(onClick = { select(phone) }, modifier = Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                                Text(phone.name, style = MaterialTheme.typography.titleSmall)
                                                Text(phone.number, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun select(phone: PhoneOption) {
        val uri = ContentUris.withAppendedId(Phone.CONTENT_URI, phone.id)
        setResult(RESULT_OK, Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        finish()
    }

    private fun load(): List<PhoneOption> = runCatching {
        contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone._ID, Phone.DISPLAY_NAME, Phone.NUMBER),
            null, null, "${Phone.DISPLAY_NAME} COLLATE LOCALIZED")?.use {
            buildList {
                while (it.moveToNext()) {
                    val number = it.getString(2)?.takeIf(String::isNotBlank) ?: continue
                    add(PhoneOption(it.getLong(0), it.getString(1).orEmpty(), number))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())

    private data class PhoneOption(val id: Long, val name: String, val number: String)
}
