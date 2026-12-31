package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.model.CompanionMemory
import com.example.data.model.CompanionMemoryCategory
import com.example.data.model.CompanionVibeState
import com.example.data.model.EmotionMood

@Composable
fun CompanionSoulCard(
    vibe: CompanionVibeState,
    settings: AppSettings,
    currentMood: EmotionMood,
    memoriesCount: Int,
    isLiveBusy: Boolean,
    onPokeCompanion: () -> Unit,
    onToggleClingyFlirty: (Boolean) -> Unit,
    onToggleProactive: (Boolean) -> Unit,
    onOpenMemories: () -> Unit,
    onOpenSinhalaDb: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "soul_heartbeat")
    val heartScale by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isLiveBusy || settings.clingyFlirtyEnabled) 1.16f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isLiveBusy) 650 else 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heart_scale"
    )

    val roseAccent = Color(0xFFFB7185)
    val roseContainer = Color(0xFF4C1124)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (settings.clingyFlirtyEnabled) roseAccent.copy(alpha = 0.48f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .scale(heartScale)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(roseAccent, MaterialTheme.colorScheme.secondary)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "Companion living bond heart",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = vibe.companionName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = roseContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = vibe.vibeTag.ifBlank { currentMood.label },
                                style = MaterialTheme.typography.labelSmall,
                                color = roseAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "💭 ${vibe.innerThought}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenMemories() }
                        .testTag("bond_level_pill")
                ) {
                    Text(
                        text = "♡ ${vibe.affectionLevel}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = roseAccent,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPokeCompanion,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = roseAccent,
                        contentColor = Color(0xFF1F060F)
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("poke_companion_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Poke ${vibe.companionName}", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }

                FilterChip(
                    selected = settings.clingyFlirtyEnabled,
                    onClick = { onToggleClingyFlirty(!settings.clingyFlirtyEnabled) },
                    label = { Text("Clingy & Flirty", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                    modifier = Modifier.testTag("clingy_flirty_chip")
                )

                FilterChip(
                    selected = settings.proactiveReachOutEnabled,
                    onClick = { onToggleProactive(!settings.proactiveReachOutEnabled) },
                    label = { Text("Auto Check-In", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                    modifier = Modifier.testTag("proactive_checkin_chip")
                )

                FilterChip(
                    selected = memoriesCount > 0,
                    onClick = onOpenMemories,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Bookmarks,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text("Memory ($memoriesCount)", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                    modifier = Modifier.testTag("companion_memories_button")
                )

                FilterChip(
                    selected = false,
                    onClick = onOpenSinhalaDb,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text("Sinhala DB", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                    modifier = Modifier.testTag("open_sinhala_db_button")
                )
            }
        }
    }
}

@Composable
fun CompanionMemoryDialog(
    companionName: String,
    userNickname: String,
    affectionLevel: Int,
    memories: List<CompanionMemory>,
    onDismiss: () -> Unit,
    onSaveNames: (companionName: String, userNickname: String) -> Unit,
    onAddMemory: (CompanionMemoryCategory, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearAll: () -> Unit
) {
    var nameDraft by remember(companionName) { mutableStateOf(companionName) }
    var nickDraft by remember(userNickname) { mutableStateOf(userNickname) }
    var memoryDraft by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CompanionMemoryCategory.USER_FACT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Psychology,
                    contentDescription = null,
                    tint = Color(0xFFFB7185)
                )
                Column {
                    Text("$companionName's Heart & Memory")
                    Text(
                        text = "Bond $affectionLevel% · ${memories.size} saved note(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Her Name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("companion_name_input")
                    )
                    OutlinedTextField(
                        value = nickDraft,
                        onValueChange = { nickDraft = it },
                        label = { Text("Your Pet Name") },
                        placeholder = { Text("e.g. Janadhi") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("user_nickname_input")
                    )
                }

                if (nameDraft != companionName || nickDraft != userNickname) {
                    Button(
                        onClick = { onSaveNames(nameDraft, nickDraft) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_companion_names_button")
                    ) {
                        Text("Save Names")
                    }
                }

                OutlinedTextField(
                    value = memoryDraft,
                    onValueChange = { memoryDraft = it },
                    label = { Text("Teach her something about you") },
                    placeholder = { Text("e.g. Loves iced coffee & late-night coding") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_memory_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        CompanionMemoryCategory.USER_FACT,
                        CompanionMemoryCategory.INSIDE_JOKE,
                        CompanionMemoryCategory.PREFERENCE,
                        CompanionMemoryCategory.PROMISE
                    ).forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                AnimatedVisibility(visible = memoryDraft.isNotBlank()) {
                    Button(
                        onClick = {
                            onAddMemory(selectedCategory, memoryDraft)
                            memoryDraft = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_manual_memory_button")
                    ) {
                        Text("Remember This ♡")
                    }
                }

                if (memories.isEmpty()) {
                    Text(
                        text = "Talk with her naturally — she will automatically save your jokes, likes, and stories right here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(memories, key = { it.id }) { mem ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mem.category.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFFB7185)
                                        )
                                        Text(
                                            text = mem.content,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteMemory(mem.id) },
                                        modifier = Modifier.testTag("delete_memory_${mem.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Forget memory",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_memories_button")
            ) {
                Text("Close")
            }
        },
        dismissButton = {
            if (memories.isNotEmpty()) {
                TextButton(
                    onClick = onClearAll,
                    modifier = Modifier.testTag("clear_memories_button")
                ) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}
