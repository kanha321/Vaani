package com.kanhaji.vaani.ui.contacts.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.model.ContactDraft
import com.kanhaji.vaani.ui.components.VaaniOutlinedButton
import com.kanhaji.vaani.ui.components.VaaniOutlinedCard

@Composable
internal fun EditIdentityCard(
    draft: ContactDraft,
    onGivenName: (String) -> Unit,
    onFamilyName: (String) -> Unit,
    onToggleStarred: () -> Unit
) {
    VaaniOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Name", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                VaaniOutlinedButton(onClick = onToggleStarred, active = draft.isStarred, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                    Icon(if (draft.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder, null, modifier = Modifier.size(16.dp))
                    Text(if (draft.isStarred) " Favorite" else " Add to Favorites", style = MaterialTheme.typography.labelMedium)
                }
            }
            EditorTextField(draft.givenName, onGivenName, "First name", KeyboardCapitalization.Words, KeyboardType.Text)
            EditorTextField(draft.familyName, onFamilyName, "Last name", KeyboardCapitalization.Words, KeyboardType.Text)
        }
    }
}

@Composable
internal fun <T> EditableListSectionCard(
    title: String,
    items: List<T>,
    addLabel: String,
    onAdd: () -> Unit,
    itemContent: @Composable (T) -> Unit
) {
    VaaniOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            items.forEach { itemContent(it) }
            VaaniOutlinedButton(onClick = onAdd, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                Text(" $addLabel", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun EditWorkAndNotesCard(
    draft: ContactDraft,
    onCompany: (String) -> Unit,
    onJobTitle: (String) -> Unit,
    onNote: (String) -> Unit
) {
    VaaniOutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Work & Notes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            EditorTextField(draft.company, onCompany, "Company", KeyboardCapitalization.Words, KeyboardType.Text)
            EditorTextField(draft.jobTitle, onJobTitle, "Job title", KeyboardCapitalization.Words, KeyboardType.Text)
            OutlinedTextField(
                value = draft.note,
                onValueChange = onNote,
                label = { Text("Note") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
