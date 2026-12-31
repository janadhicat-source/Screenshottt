package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.CaptureMode
import com.example.data.model.CaptureStatus
import com.example.data.model.ChatMessage
import com.example.data.model.CompanionMemory
import com.example.data.model.CompanionMemoryCategory
import com.example.data.model.CompanionPersona
import com.example.data.model.EmotionMood
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveSessionSnapshot
import com.example.data.model.MessageRole
import com.example.data.model.SessionConnectionState
import com.example.data.model.SinhalaPhraseEntry
import com.example.data.model.SpokenLanguage
import com.example.ui.components.CompanionMemoryDialog
import com.example.ui.components.CompanionSoulCard
import com.example.ui.components.FirebaseNoticeBanner
import com.example.ui.components.PulseWaveform
import com.example.ui.components.SinhalaDatabaseDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LiveEmeraldContainer
import com.example.ui.theme.ShieldAmber
import com.example.ui.theme.ShieldAmberContainer
import com.example.ui.theme.StopCoral
import com.example.ui.theme.StopCoralContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val quickPrompts = listOf(
    "Ask me something personal",
    "Tease me & share a thought",
    "සිංහලෙන් කතා කරමුද?",
    "Read all comments"
)

@Composable
fun LiveStudioScreen(
    snapshot: LiveSessionSnapshot,
    settings: AppSettings,
    memories: List<CompanionMemory>,
    customSinhalaPhrases: List<SinhalaPhraseEntry>,
    hasOverlayPermission: Boolean,
    onRequestScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onPauseResumeCapture: (Boolean) -> Unit,
    onRequestAccessibility: () -> Unit,
    onStartAutoRead: () -> Unit,
    onStopAutoRead: () -> Unit,
    onSetCaptureMode: (CaptureMode) -> Unit,
    onToggleOverlayBubble: () -> Unit,
    onTogglePrivacyShield: () -> Unit,
    onToggleVoiceOutput: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleMic: () -> Unit,
    onInterrupt: () -> Unit,
    onReconnect: () -> Unit,
    onSwitchModel: (LiveModelOption) -> Unit,
    onSwitchPersona: (CompanionPersona) -> Unit,
    onSwitchLanguage: (SpokenLanguage) -> Unit,
    onPokeCompanion: () -> Unit,
    onToggleClingyFlirty: (Boolean) -> Unit,
    onToggleProactiveReachOut: (Boolean) -> Unit,
    onSaveCompanionNames: (String, String) -> Unit,
    onAddManualMemory: (CompanionMemoryCategory, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearAllMemories: () -> Unit,
    onAddCustomSinhalaPhrase: (String, String, String, String) -> Unit,
    onDeleteCustomSinhalaPhrase: (Long) -> Unit,
    onNewSession: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onReplayVoice: (String) -> Unit,
    onDismissNotice: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var showMemoryDialog by rememberSaveable { mutableStateOf(false) }
    var showSinhalaDialog by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val isCapturing = snapshot.frameTelemetry.captureStatus == CaptureStatus.CAPTURING
    val isCaptureActive = snapshot.frameTelemetry.captureStatus != CaptureStatus.OFF

    LaunchedEffect(snapshot.messages.size, snapshot.streamingDraft.isNotEmpty()) {
        val totalItems = snapshot.messages.size + if (snapshot.streamingDraft.isNotEmpty()) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Top Studio Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ScreenPulse Live",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val models = LiveModelOption.entries
                        val nextIndex = (models.indexOf(snapshot.activeModel) + 1) % models.size
                        val nextModel = models[nextIndex]
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSwitchModel(nextModel) }
                                .testTag("model_switcher_pill"),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "${snapshot.activeModel.id} ⇄",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        val languages = SpokenLanguage.entries
                        val nextLangIdx = (languages.indexOf(settings.spokenLanguage) + 1) % languages.size
                        val nextLang = languages[nextLangIdx]
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSwitchLanguage(nextLang) }
                                .testTag("language_switcher_pill"),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = settings.spokenLanguage.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = if (snapshot.resumeToken.isNotBlank()) "tok:${snapshot.resumeToken.take(9)}" else "ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = onNewSession,
                    modifier = Modifier.testTag("new_session_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddComment,
                        contentDescription = "Start new session",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live Telemetry Status Deck
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val connColor = when (snapshot.connectionState) {
                            SessionConnectionState.CONNECTED -> LiveEmerald
                            SessionConnectionState.CONNECTING,
                            SessionConnectionState.RECONNECTING -> ShieldAmber
                            SessionConnectionState.ERROR -> StopCoral
                            SessionConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        StatusPill(
                            label = snapshot.connectionState.label,
                            dotColor = connColor,
                            containerColor = when (snapshot.connectionState) {
                                SessionConnectionState.CONNECTED -> LiveEmeraldContainer.copy(alpha = 0.5f)
                                SessionConnectionState.CONNECTING,
                                SessionConnectionState.RECONNECTING -> ShieldAmberContainer.copy(alpha = 0.5f)
                                SessionConnectionState.ERROR -> StopCoralContainer.copy(alpha = 0.5f)
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = connColor
                        )

                        val capColor = when (snapshot.frameTelemetry.captureStatus) {
                            CaptureStatus.CAPTURING -> MaterialTheme.colorScheme.primary
                            CaptureStatus.PRIVACY_SHIELD -> ShieldAmber
                            CaptureStatus.PAUSED -> MaterialTheme.colorScheme.secondary
                            CaptureStatus.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        StatusPill(
                            label = snapshot.frameTelemetry.captureStatus.label,
                            dotColor = capColor,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = capColor
                        )

                        if (snapshot.isAutoReading) {
                            StatusPill(
                                label = "Reading p.#${snapshot.autoReadPageIndex}",
                                dotColor = StopCoral,
                                containerColor = StopCoralContainer.copy(alpha = 0.65f),
                                contentColor = StopCoral
                            )
                        } else {
                            StatusPill(
                                label = if (snapshot.accessibilityConnected) "Control Ready" else "No Control",
                                dotColor = if (snapshot.accessibilityConnected) LiveEmerald else ShieldAmber,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (snapshot.accessibilityConnected) LiveEmerald else ShieldAmber
                            )
                        }

                        if (snapshot.isMicActive) {
                            StatusPill(
                                label = "Mic Live",
                                dotColor = LiveEmerald,
                                containerColor = LiveEmeraldContainer.copy(alpha = 0.55f),
                                contentColor = LiveEmerald
                            )
                        }

                        if (snapshot.isSpeaking || snapshot.isGenerating) {
                            StatusPill(
                                label = if (snapshot.isSpeaking) "Speaking" else "Streaming",
                                dotColor = MaterialTheme.colorScheme.secondary,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                contentColor = MaterialTheme.colorScheme.secondary
                            )
                        }

                        if (snapshot.currentMood != EmotionMood.NEUTRAL) {
                            StatusPill(
                                label = "Mood: ${snapshot.currentMood.label}",
                                dotColor = MaterialTheme.colorScheme.tertiary,
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                contentColor = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Capture Mode Switcher: Battery-Smart Snapshot vs Continuous Live Video
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CaptureMode.entries.forEach { mode ->
                            val selected = settings.captureMode == mode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSetCaptureMode(mode) }
                                    .testTag("capture_mode_${mode.name.lowercase()}"),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (mode == CaptureMode.ON_DEMAND) {
                                            Icons.Filled.BatteryChargingFull
                                        } else {
                                            Icons.Filled.ScreenShare
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (mode == CaptureMode.ON_DEMAND) "Snapshot (Saver)" else "Live Video",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Quick Persona Switcher Row (Best Friend, Coach, Calm, Assistant, plus active Custom)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val personaOptions = CompanionPersona.entries.filter {
                            it != CompanionPersona.CUSTOM || snapshot.activePersona == CompanionPersona.CUSTOM
                        }
                        personaOptions.forEach { persona ->
                            val isSelected = snapshot.activePersona == persona
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSwitchPersona(persona) },
                                label = {
                                    Text(
                                        text = persona.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("persona_chip_${persona.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    PulseWaveform(
                        isSpeaking = snapshot.isSpeaking,
                        isGenerating = snapshot.isGenerating || snapshot.isAutoReading,
                        isCapturing = isCapturing
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Telemetry Metrics Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TelemetryStat(
                            label = if (settings.captureMode == CaptureMode.ON_DEMAND) "MODE" else "RATE",
                            value = if (settings.captureMode == CaptureMode.ON_DEMAND) {
                                "On-Demand"
                            } else if (isCapturing) {
                                "${String.format("%.1f", snapshot.frameTelemetry.actualFps)} FPS"
                            } else {
                                "${settings.frameRateFps} FPS"
                            }
                        )
                        TelemetryStat(
                            label = "FRAME",
                            value = snapshot.frameTelemetry.lastFrameKb
                        )
                        TelemetryStat(
                            label = "SENT",
                            value = "${snapshot.frameTelemetry.framesSent}"
                        )
                        TelemetryStat(
                            label = "OVERLAP",
                            value = "${settings.scrollOverlapPercent}%"
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Primary Action Row adapts cleanly to CaptureMode
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (snapshot.isAutoReading) {
                            Button(
                                onClick = onStopAutoRead,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("stop_auto_read_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StopCoral,
                                    contentColor = Color(0xFF1A070B)
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.StopCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Stop Reading",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        } else if (settings.captureMode == CaptureMode.ON_DEMAND) {
                            Button(
                                onClick = {
                                    if (snapshot.accessibilityConnected) onStartAutoRead()
                                    else onRequestAccessibility()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("read_all_or_enable_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = if (snapshot.accessibilityConnected) Icons.Filled.AutoAwesome else Icons.Filled.TouchApp,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (snapshot.accessibilityConnected) "Read All" else "Enable Control",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (isCaptureActive) onStopScreenShare() else onRequestScreenShare()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_screen_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isCaptureActive) StopCoral else MaterialTheme.colorScheme.primary,
                                    contentColor = if (isCaptureActive) Color(0xFF1A070B) else MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCaptureActive) Icons.Filled.StopScreenShare else Icons.Filled.ScreenShare,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isCaptureActive) "Stop Share" else "Share Screen",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onToggleOverlayBubble,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("bubble_toggle_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (snapshot.overlayActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BubbleChart,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (snapshot.overlayActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    snapshot.overlayActive -> "Hide Bubble"
                                    hasOverlayPermission -> "Float Bubble"
                                    else -> "Enable Bubble"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                color = if (snapshot.overlayActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Compact Secondary Hardware/Audio Control Strip (all 48dp IconButtons)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (isCaptureActive) {
                                    onPauseResumeCapture(snapshot.frameTelemetry.captureStatus != CaptureStatus.PAUSED)
                                }
                            },
                            enabled = isCaptureActive,
                            modifier = Modifier.testTag("pause_capture_button")
                        ) {
                            Icon(
                                imageVector = if (snapshot.frameTelemetry.captureStatus == CaptureStatus.PAUSED) {
                                    Icons.Filled.PlayArrow
                                } else {
                                    Icons.Filled.PauseCircle
                                },
                                contentDescription = "Pause or resume screen capture",
                                tint = if (isCaptureActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                            )
                        }

                        IconButton(
                            onClick = onTogglePrivacyShield,
                            modifier = Modifier.testTag("privacy_shield_button")
                        ) {
                            Icon(
                                imageVector = if (settings.privacyShieldActive) Icons.Filled.Shield else Icons.Outlined.Shield,
                                contentDescription = "Toggle Privacy Shield",
                                tint = if (settings.privacyShieldActive) ShieldAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onToggleVoiceOutput,
                            modifier = Modifier.testTag("voice_output_button")
                        ) {
                            Icon(
                                imageVector = if (settings.voiceOutputEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = "Toggle voice output",
                                tint = if (settings.voiceOutputEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onToggleMic,
                            modifier = Modifier.testTag("live_mic_button")
                        ) {
                            Icon(
                                imageVector = if (settings.isMuted || !snapshot.isMicActive) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = if (snapshot.isMicActive) "Stop live microphone" else "Start live microphone",
                                tint = when {
                                    snapshot.isMicActive -> LiveEmerald
                                    settings.isMuted -> StopCoral
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        IconButton(
                            onClick = onToggleMute,
                            modifier = Modifier.testTag("mute_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = "Mute or unmute speaker output",
                                tint = if (settings.isMuted) StopCoral else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onInterrupt,
                            enabled = snapshot.isGenerating || snapshot.isSpeaking,
                            modifier = Modifier.testTag("barge_in_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.StopCircle,
                                contentDescription = "Interrupt response (barge-in)",
                                tint = if (snapshot.isGenerating || snapshot.isSpeaking) {
                                    StopCoral
                                } else {
                                    MaterialTheme.colorScheme.outline
                                }
                            )
                        }

                        IconButton(
                            onClick = onReconnect,
                            modifier = Modifier.testTag("reconnect_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Reconnect and resume session",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (snapshot.activePersona == CompanionPersona.BEST_FRIEND ||
                snapshot.activePersona == CompanionPersona.CUSTOM
            ) {
                CompanionSoulCard(
                    vibe = snapshot.companionVibe,
                    settings = settings,
                    currentMood = snapshot.currentMood,
                    memoriesCount = snapshot.memoriesCount,
                    isLiveBusy = snapshot.isSpeaking || snapshot.isGenerating,
                    onPokeCompanion = onPokeCompanion,
                    onToggleClingyFlirty = onToggleClingyFlirty,
                    onToggleProactive = onToggleProactiveReachOut,
                    onOpenMemories = { showMemoryDialog = true },
                    onOpenSinhalaDb = { showSinhalaDialog = true }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (snapshot.isPlaceholderBackend) {
                FirebaseNoticeBanner()
            }

            AnimatedVisibility(visible = snapshot.isAutoReading) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = StopCoralContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, StopCoral.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = StopCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Read Active · Page #${snapshot.autoReadPageIndex}",
                                style = MaterialTheme.typography.labelLarge,
                                color = StopCoral
                            )
                            if (snapshot.autoReadStatus.isNotBlank()) {
                                Text(
                                    text = snapshot.autoReadStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Button(
                            onClick = onStopAutoRead,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StopCoral,
                                contentColor = Color(0xFF1A070B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("stop_auto_read_banner_button")
                        ) {
                            Text("Stop", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = snapshot.statusNotice != null) {
                snapshot.statusNotice?.let { notice ->
                    val isErrorNotice = snapshot.connectionState == SessionConnectionState.ERROR
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isErrorNotice) {
                            StopCoralContainer.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isErrorNotice) StopCoral else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(onClick = onDismissNotice) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss status notice",
                                    tint = if (isErrorNotice) StopCoral else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Transcript area
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (snapshot.messages.isEmpty() && snapshot.streamingDraft.isBlank()) {
                    item {
                        EmptyStudioHeroCard(
                            onPromptSelected = { prompt ->
                                onSendPrompt(prompt)
                            }
                        )
                    }
                } else {
                    items(snapshot.messages, key = { it.id }) { msg ->
                        TranscriptBubble(
                            message = msg,
                            companionLabel = if (snapshot.activePersona == CompanionPersona.BEST_FRIEND) {
                                "${settings.companionName} · ${msg.modelId}"
                            } else {
                                msg.modelId
                            },
                            onReplayVoice = onReplayVoice
                        )
                    }
                    if (snapshot.streamingDraft.isNotBlank()) {
                        item(key = "streaming_draft") {
                            TranscriptBubble(
                                message = ChatMessage(
                                    role = MessageRole.ASSISTANT,
                                    content = "${snapshot.streamingDraft} ▍",
                                    modelId = snapshot.activeModel.id,
                                    isPlaceholder = snapshot.isPlaceholderBackend
                                ),
                                companionLabel = if (snapshot.activePersona == CompanionPersona.BEST_FRIEND) {
                                    "${settings.companionName} · ${snapshot.activeModel.id}"
                                } else {
                                    snapshot.activeModel.id
                                },
                                onReplayVoice = {}
                            )
                        }
                    }
                }
            }

            // Text-In Composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("prompt_input_field"),
                    placeholder = {
                        Text(
                            text = "Ask about your screen…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    shape = RoundedCornerShape(18.dp),
                    maxLines = 3,
                    singleLine = false,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSendPrompt(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )

                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSendPrompt(inputText)
                            inputText = ""
                        }
                    },
                    enabled = inputText.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("send_prompt_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send prompt",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showMemoryDialog) {
        CompanionMemoryDialog(
            companionName = settings.companionName,
            userNickname = settings.userNickname,
            affectionLevel = snapshot.companionVibe.affectionLevel,
            memories = memories,
            onDismiss = { showMemoryDialog = false },
            onSaveNames = { newCompName, newUserNick ->
                onSaveCompanionNames(newCompName, newUserNick)
            },
            onAddMemory = onAddManualMemory,
            onDeleteMemory = onDeleteMemory,
            onClearAll = onClearAllMemories
        )
    }

    if (showSinhalaDialog) {
        SinhalaDatabaseDialog(
            customPhrases = customSinhalaPhrases,
            onDismiss = { showSinhalaDialog = false },
            onSpeakPhrase = onReplayVoice,
            onAddCustomPhrase = onAddCustomSinhalaPhrase,
            onDeleteCustomPhrase = onDeleteCustomSinhalaPhrase
        )
    }
}

@Composable
private fun TelemetryStat(
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EmptyStudioHeroCard(
    onPromptSelected: (String) -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_banner)
    } else {
        null
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                AsyncImage(
                    model = R.drawable.img_studio_banner,
                    contentDescription = "ScreenPulse Live studio artwork",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xE00B0F17),
                                    Color(0x880B0F17),
                                    Color(0x220B0F17)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(18.dp)
                        .fillMaxWidth(0.76f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Battery-Smart\nScreen Control",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFF1F5F9)
                    )
                    Text(
                        text = "Snaps a clean screenshot only when you send a question, hides the bubble automatically, and scrolls posts to read all comments until you say Stop.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFCBD5E1)
                    )
                }
            }
        }

        Text(
            text = "Try a quick prompt",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            quickPrompts.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { prompt ->
                        AssistChip(
                            onClick = { onPromptSelected(prompt) },
                            label = {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_prompt_chip"),
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TranscriptBubble(
    message: ChatMessage,
    onReplayVoice: (String) -> Unit,
    modifier: Modifier = Modifier,
    companionLabel: String = message.modelId
) {
    val isUser = message.role == MessageRole.USER
    val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestampMs))

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                1.dp,
                if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isUser) "You" else companionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    )
                    if (!isUser && message.isPlaceholder) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ShieldAmberContainer)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "PLACEHOLDER",
                                style = MaterialTheme.typography.labelSmall,
                                color = ShieldAmber
                            )
                        }
                    }
                    if (message.wasInterrupted) {
                        Text(
                            text = "· interrupted",
                            style = MaterialTheme.typography.labelSmall,
                            color = StopCoral
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildString {
                            append(timeText)
                            if (message.frameCountAtTurn > 0) {
                                append(" · ${message.frameCountAtTurn}f")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!isUser && message.id > 0L) {
                        IconButton(
                            onClick = { onReplayVoice(message.content) },
                            modifier = Modifier.testTag("replay_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Replay spoken response",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
