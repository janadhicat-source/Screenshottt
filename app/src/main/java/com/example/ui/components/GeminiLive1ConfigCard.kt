package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.live.LivePromptBuilder
import com.example.data.model.AppSettings
import com.example.data.model.LiveVoiceOption
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ShieldAmber
import com.example.ui.theme.StopCoral

@Composable
fun GeminiLive1ConfigCard(
    settings: AppSettings,
    onSelectVoice: (LiveVoiceOption) -> Unit,
    onSaveApiKey: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val effectiveKey = LivePromptBuilder.resolveEffectiveApiKey(settings.geminiApiKey)
    val hasEffectiveKey = effectiveKey.isNotEmpty()
    var keyDraft by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var revealKey by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = stringResource(R.string.gemini_live1_key_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (hasEffectiveKey) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (hasEffectiveKey) LiveEmerald else ShieldAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (hasEffectiveKey) {
                        "Ready for gemini-live-1 (no Cloud Billing required on Free Tier)."
                    } else {
                        "Optional: paste a free Google AI Studio key (no billing needed) to unlock gemini-live-1, or use keyless gemini-3.8-live."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasEffectiveKey) LiveEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Gemini Live 1 Voice",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveVoiceOption.entries.forEach { voice ->
                    FilterChip(
                        selected = settings.live1Voice == voice,
                        onClick = { onSelectVoice(voice) },
                        label = {
                            Text(
                                text = voice.voiceId,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("live1_voice_${voice.voiceId.lowercase()}")
                    )
                }
            }
            Text(
                text = "${settings.live1Voice.voiceId} · ${settings.live1Voice.subtitle}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = keyDraft,
                onValueChange = {
                    keyDraft = it
                    feedback = null
                },
                label = { Text("AI Studio API Key (Free Tier)") },
                placeholder = { Text("AIza...") },
                singleLine = true,
                visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row {
                        IconButton(
                            onClick = { revealKey = !revealKey },
                            modifier = Modifier.testTag("toggle_gemini_key_visibility")
                        ) {
                            Icon(
                                imageVector = if (revealKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (revealKey) "Hide API key" else "Show API key"
                            )
                        }
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = clipboard.primaryClip
                                    ?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)
                                    ?.coerceToText(context)
                                    ?.toString()
                                    ?.trim()
                                if (!clip.isNullOrEmpty()) {
                                    keyDraft = clip
                                    feedback = null
                                } else {
                                    feedback = "Clipboard is empty." to false
                                }
                            },
                            modifier = Modifier.testTag("paste_gemini_key_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = "Paste API key"
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemini_api_key_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onSaveApiKey(keyDraft)
                        feedback = "Saved key for gemini-live-1." to true
                    },
                    enabled = keyDraft.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_gemini_key_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Save Key")
                }
                OutlinedButton(
                    onClick = {
                        keyDraft = ""
                        onSaveApiKey("")
                        feedback = "Cleared saved key." to true
                    },
                    enabled = settings.geminiApiKey.isNotBlank() || keyDraft.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("clear_gemini_key_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Clear")
                }
            }

            feedback?.let { (msg, ok) ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ok) LiveEmerald else StopCoral
                )
            }
        }
    }
}
