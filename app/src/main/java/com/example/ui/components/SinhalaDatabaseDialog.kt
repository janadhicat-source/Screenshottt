package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.live.SinhalaSpokenDatabase
import com.example.data.model.SinhalaCategory
import com.example.data.model.SinhalaPhraseEntry
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.StopCoral

@Composable
fun SinhalaDatabaseDialog(
    customPhrases: List<SinhalaPhraseEntry>,
    onDismiss: () -> Unit,
    onSpeakPhrase: (String) -> Unit,
    onAddCustomPhrase: (sinhala: String, singlish: String, meaning: String, note: String) -> Unit,
    onDeleteCustomPhrase: (Long) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<SinhalaCategory?>(null) }
    var showAddForm by remember { mutableStateOf(false) }

    var sinhalaDraft by remember { mutableStateOf("") }
    var singlishDraft by remember { mutableStateOf("") }
    var meaningDraft by remember { mutableStateOf("") }
    var noteDraft by remember { mutableStateOf("") }

    val allItems = remember(customPhrases) {
        SinhalaSpokenDatabase.allEntries(customPhrases)
    }

    val filteredItems = remember(allItems, selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allItems.filter { item ->
            val catMatch = selectedCategory == null || item.category == selectedCategory
            val qMatch = q.isEmpty() ||
                item.sinhala.lowercase().contains(q) ||
                item.singlish.lowercase().contains(q) ||
                item.englishMeaning.lowercase().contains(q) ||
                item.pronunciationTip.lowercase().contains(q) ||
                item.avoidBrokenForm.lowercase().contains(q)
            catMatch && qMatch
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Translate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Casual Sinhala Database")
                    Text(
                        text = "${allItems.size} spoken rules & phrases · zero textbook stiffness",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search Sinhala, Singlish, or rule") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sinhala_db_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${allItems.size})", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("sinhala_cat_all")
                    )
                    SinhalaCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                selectedCategory = if (selectedCategory == cat) null else cat
                            },
                            label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("sinhala_cat_${cat.name.lowercase()}")
                        )
                    }
                }

                TextButton(
                    onClick = { showAddForm = !showAddForm },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("toggle_add_sinhala_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (showAddForm) "Hide Add Slang Form" else "Teach Maya Your Sinhala Slang / Word",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                AnimatedVisibility(visible = showAddForm) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = sinhalaDraft,
                            onValueChange = { sinhalaDraft = it },
                            label = { Text("Sinhala (සිංහල)") },
                            placeholder = { Text("e.g. අඩෝ මරුනේ!") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_sinhala_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = singlishDraft,
                                onValueChange = { singlishDraft = it },
                                label = { Text("Singlish") },
                                placeholder = { Text("ado marunee") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_singlish_input")
                            )
                            OutlinedTextField(
                                value = meaningDraft,
                                onValueChange = { meaningDraft = it },
                                label = { Text("Meaning") },
                                placeholder = { Text("Whoa awesome!") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_meaning_input")
                            )
                        }
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it },
                            label = { Text("When/how to pronounce (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (sinhalaDraft.isNotBlank() || singlishDraft.isNotBlank()) {
                                    onAddCustomPhrase(sinhalaDraft, singlishDraft, meaningDraft, noteDraft)
                                    sinhalaDraft = ""
                                    singlishDraft = ""
                                    meaningDraft = ""
                                    noteDraft = ""
                                    showAddForm = false
                                }
                            },
                            enabled = sinhalaDraft.isNotBlank() || singlishDraft.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_custom_sinhala_button")
                        ) {
                            Text("Save to Sinhala Database")
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 270.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredItems, key = { it.id }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.category.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = entry.sinhala,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${entry.singlish} · ${entry.englishMeaning}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onSpeakPhrase(entry.sinhala) },
                                        modifier = Modifier.testTag("speak_sinhala_${entry.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Speak Sinhala phrase",
                                            tint = LiveEmerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    entry.customId?.let { cid ->
                                        IconButton(
                                            onClick = { onDeleteCustomPhrase(cid) },
                                            modifier = Modifier.testTag("delete_sinhala_$cid")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete custom phrase",
                                                tint = StopCoral,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                if (entry.avoidBrokenForm.isNotBlank()) {
                                    Text(
                                        text = "Avoid broken/stiff: ${entry.avoidBrokenForm}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StopCoral
                                    )
                                }
                                Text(
                                    text = "Tip: ${entry.pronunciationTip}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_sinhala_db_button")
            ) {
                Text("Done")
            }
        }
    )
}
