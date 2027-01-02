package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.live.readAppCheckDebugToken
import com.example.data.live.resetAppCheckDebugToken
import com.example.data.live.saveAppCheckDebugToken
import com.example.data.model.AppSettings
import com.example.data.model.CaptureMode
import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveVoiceOption
import com.example.data.model.ResponseLengthMode
import com.example.data.model.SpokenLanguage
import com.example.data.model.ThemeMode
import com.example.ui.components.GeminiLive1ConfigCard
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ShieldAmber
import com.example.ui.theme.StopCoral
import androidx.compose.ui.res.stringResource
import kotlin.math.roundToInt

@Composable
fun SettingsGuideScreen(
    settings: AppSettings,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit,
    onSetPrimaryModel: (LiveModelOption) -> Unit,
    onSetFallbackModel: (LiveModelOption) -> Unit,
    onSetCaptureMode: (CaptureMode) -> Unit,
    onSetScrollOverlap: (Int) -> Unit,
    onToggleHideOverlay: (Boolean) -> Unit,
    onToggleSpotlight: (Boolean) -> Unit,
    onToggleVisualGrid: (Boolean) -> Unit,
    onSetFrameRate: (Float) -> Unit,
    onSetJpegQuality: (Int) -> Unit,
    onSetMaxWidth: (Int) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onToggleVoiceOutput: () -> Unit,
    onToggleIncludeTranscripts: (Boolean) -> Unit,
    onTogglePrivacyShield: () -> Unit,
    onToggleAutoBubble: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSwitchPersona: (CompanionPersona, String?) -> Unit,
    onSetExpressiveVoice: (Boolean) -> Unit,
    onSetSafetyBlockNone: (Boolean) -> Unit,
    onSetResponseLengthMode: (ResponseLengthMode) -> Unit,
    onSetEchoGuard: (Boolean) -> Unit,
    onToggleClingyFlirty: (Boolean) -> Unit,
    onToggleProactiveReachOut: (Boolean) -> Unit,
    onSetProactiveIntervalSec: (Int) -> Unit,
    onSetLanguage: (SpokenLanguage) -> Unit,
    onSetLive1Voice: (LiveVoiceOption) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onDebugTokenUpdated: () -> Unit,
    onTestFailoverReconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Settings & Guide",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Model routing, frame throttling, permissions & Play Store notes",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Permissions Deck
            item {
                SectionCard(
                    title = "Permissions & System Access",
                    icon = Icons.Filled.Security
                ) {
                    PermissionRow(
                        title = "Screen Control & Snapshots",
                        subtitle = "AccessibilityService for on-demand screenshots, button bounds snapping & scroll/tap gestures",
                        granted = hasAccessibilityPermission,
                        actionLabel = if (hasAccessibilityPermission) "Active" else "Enable",
                        onAction = onRequestAccessibilityPermission,
                        icon = Icons.Filled.TouchApp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    PermissionRow(
                        title = "Floating Corner Bubble",
                        subtitle = "SYSTEM_ALERT_WINDOW overlay over other apps",
                        granted = hasOverlayPermission,
                        actionLabel = if (hasOverlayPermission) "Manage" else "Grant",
                        onAction = onRequestOverlayPermission,
                        icon = Icons.Filled.Layers
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    PermissionRow(
                        title = "Ongoing Notifications",
                        subtitle = "POST_NOTIFICATIONS indicator on Android 13+",
                        granted = hasNotificationPermission,
                        actionLabel = if (hasNotificationPermission) "Granted" else "Allow",
                        onAction = onRequestNotificationPermission,
                        icon = Icons.Filled.Notifications
                    )
                }
            }

            if (BuildConfig.DEBUG) {
                item {
                    AppCheckDebugTokenCard(onTokenUpdated = onDebugTokenUpdated)
                }
            }

            // Companion Persona & Emotional Expression
            item {
                var customRoleDraft by remember(settings.customPersonaPrompt) {
                    mutableStateOf(settings.customPersonaPrompt)
                }
                SectionCard(
                    title = "Companion Persona & Emotion",
                    icon = Icons.Filled.Mood
                ) {
                    SwitchSettingRow(
                        title = "Expressive Voice Acting",
                        subtitle = "Natural breaths, giggles, pitch shifts & unscripted delivery (less robotic)",
                        checked = settings.expressiveVoiceEnabled,
                        onCheckedChange = onSetExpressiveVoice
                    )
                    SwitchSettingRow(
                        title = "Safety: BLOCK_NONE (All Themes Allowed)",
                        subtitle = "All-times-allowed across every model (API BLOCK_NONE on direct Live models; directive on Firebase Live)",
                        checked = settings.safetyBlockNone,
                        onCheckedChange = onSetSafetyBlockNone,
                        switchTestTag = "settings_safety_block_none_switch"
                    )
                    SwitchSettingRow(
                        title = "Clingy & Flirty Real-Person Mode",
                        subtitle = "Teasing banter, playful pout when ignored, curious personal questions & inside jokes",
                        checked = settings.clingyFlirtyEnabled,
                        onCheckedChange = onToggleClingyFlirty,
                        switchTestTag = "settings_clingy_flirty_switch"
                    )
                    SwitchSettingRow(
                        title = "Proactive Spontaneous Check-Ins",
                        subtitle = "She starts conversations, shares random thoughts & playfully peeks when things go quiet",
                        checked = settings.proactiveReachOutEnabled,
                        onCheckedChange = onToggleProactiveReachOut,
                        switchTestTag = "settings_proactive_switch"
                    )
                    AnimatedVisibility(visible = settings.proactiveReachOutEnabled) {
                        Column(modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)) {
                            Text(
                                text = "Check-In Patience (when quiet)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(20, 30, 45, 60).forEach { sec ->
                                    FilterChip(
                                        selected = settings.proactiveIntervalSec == sec,
                                        onClick = { onSetProactiveIntervalSec(sec) },
                                        label = { Text("${sec}s", style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("proactive_interval_${sec}s")
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Voice Personality",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompanionPersona.entries.forEach { persona ->
                            FilterChip(
                                selected = settings.companionPersona == persona,
                                onClick = {
                                    onSwitchPersona(
                                        persona,
                                        if (persona == CompanionPersona.CUSTOM) customRoleDraft else null
                                    )
                                },
                                label = {
                                    Text(
                                        text = persona.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("settings_persona_${persona.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.voice_language_label),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SpokenLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.spokenLanguage == lang,
                                onClick = { onSetLanguage(lang) },
                                label = {
                                    Text(
                                        text = lang.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("settings_language_${lang.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Reply Length & Conversational Depth",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ResponseLengthMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.responseLengthMode == mode,
                                onClick = { onSetResponseLengthMode(mode) },
                                label = {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("response_length_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = settings.responseLengthMode.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = settings.companionPersona.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AnimatedVisibility(visible = settings.companionPersona == CompanionPersona.CUSTOM) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            OutlinedTextField(
                                value = customRoleDraft,
                                onValueChange = { customRoleDraft = it },
                                label = { Text("Custom role instructions") },
                                placeholder = { Text("e.g., Act like my playful best friend who jokes and cheers me up") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("custom_persona_input"),
                                maxLines = 3
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { onSwitchPersona(CompanionPersona.CUSTOM, customRoleDraft) },
                                enabled = customRoleDraft.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("apply_custom_persona_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Apply Custom Persona")
                            }
                        }
                    }
                }
            }

            // Gemini Live 1 Voice & Free-Tier API Key
            item {
                GeminiLive1ConfigCard(
                    settings = settings,
                    onSelectVoice = onSetLive1Voice,
                    onSaveApiKey = onSaveGeminiApiKey
                )
            }

            // Live Model Routing
            item {
                SectionCard(
                    title = "Gemini Live Model Routing",
                    icon = Icons.Filled.Tune
                ) {
                    Text(
                        text = "Primary Live Model",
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
                        LiveModelOption.entries.forEach { option ->
                            FilterChip(
                                selected = settings.primaryModel == option,
                                onClick = { onSetPrimaryModel(option) },
                                label = {
                                    Text(
                                        text = option.id,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("primary_model_${option.id}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Automatic Fallback Model",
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
                        LiveModelOption.entries.forEach { option ->
                            FilterChip(
                                selected = settings.fallbackModel == option,
                                onClick = { onSetFallbackModel(option) },
                                label = {
                                    Text(
                                        text = option.id,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = onTestFailoverReconnect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_failover_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Test Fallback Reconnect (${settings.fallbackModel.id})")
                    }
                }
            }

            // Screen Capture & Compression Tuning
            item {
                SectionCard(
                    title = "Capture, Scroll & Compression",
                    icon = Icons.Filled.Layers
                ) {
                    Text(
                        text = "Capture Mode",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CaptureMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.captureMode == mode,
                                onClick = { onSetCaptureMode(mode) },
                                label = {
                                    Text(
                                        text = mode.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_capture_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    SwitchSettingRow(
                        title = "Auto-hide bubble during capture",
                        subtitle = "Temporarily hides our overlay before snapping so it never blocks the screen",
                        checked = settings.hideOverlayDuringCapture,
                        onCheckedChange = onToggleHideOverlay
                    )

                    SwitchSettingRow(
                        title = "Spotlight Dimming Vignette",
                        subtitle = "Dim screen outside the highlighted target with laser tether & stardust",
                        checked = settings.spotlightOverlayEnabled,
                        onCheckedChange = onToggleSpotlight,
                        switchTestTag = "settings_spotlight_switch"
                    )

                    SwitchSettingRow(
                        title = "Precision Coordinate Grid",
                        subtitle = "Annotate outbound frames with subtle 0–100 rulers for exact button targeting",
                        checked = settings.visualGridEnabled,
                        onCheckedChange = onToggleVisualGrid,
                        switchTestTag = "settings_grid_switch"
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    SliderSettingRow(
                        label = "Read-All Scroll Overlap",
                        valueText = "${settings.scrollOverlapPercent}% kept visible",
                        value = settings.scrollOverlapPercent.toFloat(),
                        range = 15f..50f,
                        steps = 6,
                        onValueChange = { onSetScrollOverlap(it.roundToInt()) }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    SliderSettingRow(
                        label = "Live Video Frame Rate",
                        valueText = "${String.format("%.1f", settings.frameRateFps)} FPS",
                        value = settings.frameRateFps,
                        range = 0.5f..3.0f,
                        steps = 4,
                        onValueChange = onSetFrameRate
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    SliderSettingRow(
                        label = "JPEG Compression Quality",
                        valueText = "${settings.jpegQuality}%",
                        value = settings.jpegQuality.toFloat(),
                        range = 30f..90f,
                        steps = 5,
                        onValueChange = { onSetJpegQuality(it.roundToInt()) }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Max Resized Width (1080px crisp on QHD+)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(480, 720, 1080).forEach { width ->
                            FilterChip(
                                selected = settings.maxFrameWidth == width,
                                onClick = { onSetMaxWidth(width) },
                                label = {
                                    Text(
                                        text = if (width == 1080) "1080px ★" else "${width}px",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    SwitchSettingRow(
                        title = "Privacy Shield",
                        subtitle = "Pause frame uploads without stopping MediaProjection",
                        checked = settings.privacyShieldActive,
                        onCheckedChange = { onTogglePrivacyShield() }
                    )
                    SwitchSettingRow(
                        title = "Auto-bubble when leaving app",
                        subtitle = "Show floating corner bubble during active capture",
                        checked = settings.autoBubbleOnLeave,
                        onCheckedChange = onToggleAutoBubble
                    )
                }
            }

            // Voice & Appearance
            item {
                SectionCard(
                    title = "Voice Output & Theme",
                    icon = Icons.Filled.Tune
                ) {
                    SwitchSettingRow(
                        title = "Voice Output (TextToSpeech)",
                        subtitle = "Speak live replies aloud with instant barge-in support",
                        checked = settings.voiceOutputEnabled,
                        onCheckedChange = { onToggleVoiceOutput() }
                    )
                    SwitchSettingRow(
                        title = "Show Transcripts",
                        subtitle = "Display written transcript text alongside spoken audio",
                        checked = settings.includeTranscripts,
                        onCheckedChange = onToggleIncludeTranscripts
                    )
                    SwitchSettingRow(
                        title = "Echo-Guard Mic Protection",
                        subtitle = "Prevents speaker playback echo from cutting off long replies mid-sentence; speak loudly to barge in",
                        checked = settings.echoGuardEnabled,
                        onCheckedChange = onSetEchoGuard,
                        switchTestTag = "settings_echo_guard_switch"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SliderSettingRow(
                        label = "Speech Rate",
                        valueText = "${String.format("%.2f", settings.speechRate)}x",
                        value = settings.speechRate,
                        range = 0.75f..1.5f,
                        steps = 5,
                        onValueChange = onSetSpeechRate
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Studio Theme",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Deliverables & Compliance Guides
            item {
                ExpandableGuideCard(
                    title = "Firebase AI Logic & App Check Setup",
                    icon = Icons.Filled.Security,
                    body = """
                        • Connected: ScreenPulse Live uses Firebase AI Logic Live API (`liveModel`) + App Check over a persistent bidirectional WebSocket.
                        • Default keyless model: gemini-3.8-live (Leda native voice) with optional gemini-live-1 / gemini-3.1-flash-live-preview direct WebSocket routing.
                        • Screen frames stream continuously via sendVideoRealtime() (JPEG), optional mic audio streams at 16kHz PCM via sendAudioRealtime(), and Gemini replies instantaneously with 24kHz PCM voice + live transcripts.
                        • Privacy Shield immediately pauses frame streaming without stopping MediaProjection.
                    """.trimIndent()
                )
            }

            item {
                ExpandableGuideCard(
                    title = "Android 14 / 15+ Foreground Service Rules",
                    icon = Icons.Filled.Build,
                    body = """
                        • Explicit manifest types: ScreenCaptureService declares foregroundServiceType="mediaProjection|dataSync" with FOREGROUND_SERVICE_MEDIA_PROJECTION and FOREGROUND_SERVICE_DATA_SYNC.
                        • Ordering rule (API 34+): Call ServiceCompat.startForeground() BEFORE getMediaProjection(), and register MediaProjection.Callback BEFORE createVirtualDisplay().
                        • Single-use consent: Each capture session requires a fresh MediaProjection consent prompt — never reuse stale Intent tokens across stops.
                        • Android 15+ dataSync quota: Handle Service.onTimeout() cleanly to avoid ForegroundServiceDidNotStopInTimeException.
                        • Android 13+ notifications: Request POST_NOTIFICATIONS at runtime so users always see Pause/Stop controls.
                    """.trimIndent()
                )
            }

            item {
                ExpandableGuideCard(
                    title = "Play Store Review Caveats",
                    icon = Icons.Filled.Gavel,
                    body = """
                        • Prominent Disclosure: Explain why Screen Control (Accessibility), screen capture, and SYSTEM_ALERT_WINDOW are needed before opening system settings.
                        • Least-privilege Accessibility: ScreenPulse inspects only visible non-password clickable bounds strictly at the moment of an on-demand capture—never scraping keystrokes, passwords, or background events.
                        • User-initiated actions only: Screenshots, bounds snapping, and scroll/tap gestures run only when you submit a prompt, tap Read All, or run an active Action Guide task.
                        • Overlay integrity: The floating bubble hides itself automatically before every snapshot so it never obscures the underlying app.
                    """.trimIndent()
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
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
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    icon: ImageVector
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = if (granted) "Granted" else "Needs attention",
            tint = if (granted) LiveEmerald else ShieldAmber,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Button(
            onClick = onAction,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(48.dp)
        ) {
            Text(actionLabel, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SliderSettingRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps
        )
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}

@Composable
private fun ExpandableGuideCard(
    title: String,
    icon: ImageVector,
    body: String
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun AppCheckDebugTokenCard(
    onTokenUpdated: () -> Unit
) {
    val context = LocalContext.current
    var debugToken by remember { mutableStateOf(readAppCheckDebugToken(context)) }
    var customTokenInput by remember { mutableStateOf("") }
    var revealToken by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    SectionCard(
        title = "App Check Debug Token",
        icon = Icons.Filled.Key
    ) {
        Text(
            text = "Copy this device token into Firebase App Check → Manage debug tokens, OR paste an already-defined Firebase debug token below and tap Apply Token.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (debugToken == null) {
            Text(
                text = "Token unavailable — ensure Firebase initialized cleanly.",
                style = MaterialTheme.typography.labelSmall,
                color = ShieldAmber
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeToken = debugToken.orEmpty()
                    Text(
                        text = if (revealToken) activeToken else "•".repeat(16) + activeToken.takeLast(6),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { revealToken = !revealToken },
                        modifier = Modifier.testTag("toggle_debug_token_visibility")
                    ) {
                        Icon(
                            imageVector = if (revealToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (revealToken) "Hide debug token" else "Show debug token",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", debugToken))
                        feedbackMessage = "Copied current debug token!" to true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("copy_debug_token_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy", maxLines = 1)
                }

                OutlinedButton(
                    onClick = {
                        val result = resetAppCheckDebugToken(context)
                        result.onSuccess { updated ->
                            debugToken = updated
                            onTokenUpdated()
                            feedbackMessage = "Generated new UUID debug token." to true
                        }.onFailure { err ->
                            feedbackMessage = (err.message ?: "Unable to reset token.") to false
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reset_debug_token_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New UUID", maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = customTokenInput,
                onValueChange = { customTokenInput = it },
                label = { Text("Paste Firebase debug token") },
                placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                singleLine = true,
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clipText = clipboard.primaryClip
                                ?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)
                                ?.coerceToText(context)
                                ?.toString()
                                ?.trim()
                            if (!clipText.isNullOrEmpty()) {
                                customTokenInput = clipText
                            } else {
                                feedbackMessage = "Clipboard is empty." to false
                            }
                        },
                        modifier = Modifier.testTag("paste_debug_token_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = "Paste token from clipboard"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_debug_token_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    saveAppCheckDebugToken(context, customTokenInput)
                        .onSuccess { saved ->
                            debugToken = saved
                            customTokenInput = ""
                            onTokenUpdated()
                            feedbackMessage = "Applied custom debug token! Ready to reconnect." to true
                        }
                        .onFailure { err ->
                            feedbackMessage = (err.message ?: "Invalid debug token.") to false
                        }
                },
                enabled = customTokenInput.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("apply_debug_token_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Apply Token")
            }

            feedbackMessage?.let { (msg, ok) ->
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
