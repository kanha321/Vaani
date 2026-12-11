package com.kanhaji.vaani.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanhaji.vaani.data.assistant.ContactAlias
import com.kanhaji.vaani.data.assistant.ResolutionDao
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.assistant.NameNormalizer
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

internal class AliasViewModel(private val store: ResolutionDao, private val repo: ContactsRepository) : ViewModel() {
    val aliases = store.aliases()
    val contacts = repo.contacts
    init { viewModelScope.launch { repo.refresh() } }
    fun remove(key: String) = viewModelScope.launch { store.remove(key) }
    fun save(name: String, id: String) = viewModelScope.launch {
        val key = NameNormalizer.key(name.trim())
        if (key.isNotBlank() && contacts.value.any { it.lookupKey == id })
            store.put(ContactAlias(key, id, true, System.currentTimeMillis()))
    }
}

@Composable
internal fun AliasSettings(vm: AliasViewModel = koinViewModel()) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("Contact aliases") }
    if (!open) return
    val aliases by vm.aliases.collectAsStateWithLifecycle(emptyList())
    val contacts by vm.contacts.collectAsStateWithLifecycle()
    var alias by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = { open = false }, title = { Text("Contact aliases") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            aliases.forEach { item ->
                val target = contacts.find { it.lookupKey == item.contactKey }?.displayName ?: "Unavailable contact"
                Text("${item.key} · $target · ${if (item.manual) "Manual" else "Learned"}")
                TextButton(onClick = { vm.remove(item.key) }) { Text("Remove ${item.key}") }
            }
            OutlinedTextField(alias, { alias = it.take(120) }, label = { Text("Nickname") })
            OutlinedTextField(query, { query = it; chosen = null }, label = { Text("Find contact") })
            if (query.isNotBlank() && chosen == null) contacts.filter { it.displayName.contains(query, true) && it.phones.isNotEmpty() }
                .take(10).forEach { contact -> TextButton(onClick = { chosen = contact.lookupKey; query = contact.displayName }) {
                    Text(contact.displayName + " · " + contact.phones.first().number.takeLast(4))
                } }
        }
    }, confirmButton = {
        TextButton(enabled = alias.isNotBlank() && chosen != null, onClick = {
            chosen?.let { vm.save(alias, it) }; alias = ""; chosen = null; query = ""
        }) { Text("Save alias") }
    }, dismissButton = { TextButton(onClick = { open = false }) { Text("Close") } })
}
