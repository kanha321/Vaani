package com.kanhaji.vaani.ui.library

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.kanhaji.vaani.domain.library.ReferenceLibrary

@Composable
internal fun BookNameField(name: String, books: List<String>, onChange: (String) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    OutlinedTextField(
        name,
        { onChange(it.take(ReferenceLibrary.MAX_BOOK)) },
        Modifier.fillMaxWidth(),
        label = { Text("Book name (optional)") },
        supportingText = { Text("Files with the same book name appear as chapters.") },
        singleLine = true
    )
    if (books.isNotEmpty()) {
        TextButton(onClick = { choosing = true }) { Text("Choose an existing book") }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            books.forEach { book ->
                DropdownMenuItem(text = { Text(book) }, onClick = { onChange(book); choosing = false })
            }
        }
    }
}
