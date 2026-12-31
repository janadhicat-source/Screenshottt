package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ActionStepLog
import com.example.data.model.ActionTaskStatus
import com.example.data.model.AppSettings
import com.example.data.model.CaptureStatus
import com.example.data.model.LiveSessionSnapshot
import com.example.ui.components.StatusPill
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.LiveEmeraldContainer
import com.example.ui.theme.ShieldAmber
import com.example.ui.theme.ShieldAmberContainer
import com.example.ui.theme.StopCoral
import com.example.ui.theme.StopCoralContainer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val actionPresetGoals = listOf(
    "Turn off notifications for Facebook app",
    "Turn off auto-play videos in settings",
    "Clear app cache in Android Settings",
    "Guide me step-by-step on this screen"
)

@Composable
fun ActionGuideScreen(
    snapshot: LiveSessionSnapshot,
    settings: AppSettings,
    hasOverlayPermission: Boolean,
    onToggleActionMode: (Boolean) -> Unit,
    onStartActionTask: (String) -> Unit,
    onStopActionTask: () -> Unit,
    onToggleMagicPreview: () -> Unit,
    onSetCheckIntervalSec: (Int) -> Unit,
    onSetNudgeIntervalSec: (Int) -> Unit,
    onToggleSpotlight: (Boolean) -> Unit,
    onToggleVisualGrid: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onToggleMic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val guide = snapshot.actionGuide
    val isGuiding = guide.status == ActionTaskStatus.GUIDING
    val isCaptureReady = snapshot.accessibilityConnected ||
        snapshot.frameTelemetry.captureStatus != CaptureStatus.OFF

    var goalInput by rememberSaveable {
        mutableStateOf("Turn off notifications for Facebook app")
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.action_mode_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Persistent voice + magical screen pointer",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val pillColor = when (guide.status) {
                        ActionTaskStatus.GUIDING -> MaterialTheme.colorScheme.primary
                        ActionTaskStatus.COMPLETED -> LiveEmerald
                        ActionTaskStatus.IDLE -> if (guide.isActionModeEnabled) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    }
                    StatusPill(
                        label = when {
                            isGuiding -> "Step #${guide.stepCount.coerceAtLeast(1)} Live"
                            guide.status == ActionTaskStatus.COMPLETED -> "Done"
                            guide.isActionModeEnabled -> "Action ON"
                            else -> "Standby"
                        },
                        dotColor = pillColor,
                        containerColor = if (isGuiding) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = pillColor
                    )
                }
            }

            // Hero Magical Orb + Master Action Mode Switch
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isGuiding || guide.isActionModeEnabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            MagicOrbCanvas(
                                isActive = isGuiding || guide.isActionModeEnabled || guide.isPreviewActive,
                                isGuiding = isGuiding,
                                modifier = Modifier.size(76.dp)
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lock Until Done",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.action_mode_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Switch(
                                checked = guide.isActionModeEnabled,
                                onCheckedChange = onToggleActionMode,
                                modifier = Modifier.testTag("action_mode_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (!hasOverlayPermission) {
                                        onRequestOverlayPermission()
                                    } else {
                                        onToggleMagicPreview()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("preview_magic_pointer_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (guide.isPreviewActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    }
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        !hasOverlayPermission -> "Enable Overlay"
                                        guide.isPreviewActive -> "Hide Pulse"
                                        else -> stringResource(R.string.action_preview_pointer)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = onToggleMic,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("action_mic_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (snapshot.isMicActive) LiveEmerald else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (snapshot.isMicActive) LiveEmerald else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (snapshot.isMicActive) "Mic Live" else "Talk Live",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (snapshot.isMicActive) LiveEmerald else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Permissions Readiness Card (shown if Overlay or Screen Control is missing)
            if (!hasOverlayPermission || !isCaptureReady) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = ShieldAmberContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, ShieldAmber.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Setup for Cross-App Guidance",
                                style = MaterialTheme.typography.titleSmall,
                                color = ShieldAmber
                            )
                            Text(
                                text = "To draw glowing pointers over other apps and inspect your screen every ${settings.actionCheckIntervalSec}s, turn on both permissions below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!hasOverlayPermission) {
                                    OutlinedButton(
                                        onClick = onRequestOverlayPermission,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("action_grant_overlay_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Layers,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Overlay", maxLines = 1)
                                    }
                                }
                                if (!isCaptureReady) {
                                    OutlinedButton(
                                        onClick = onRequestAccessibility,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("action_grant_control_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.TouchApp,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Screen Control", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Task Launcher Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Start a Guided Goal",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        OutlinedTextField(
                            value = goalInput,
                            onValueChange = { goalInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("action_goal_input"),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.action_goal_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            maxLines = 3,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (goalInput.isNotBlank() && !isGuiding) {
                                        onStartActionTask(goalInput)
                                    }
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            actionPresetGoals.forEachIndexed { index, preset ->
                                AssistChip(
                                    onClick = { goalInput = preset },
                                    label = {
                                        Text(
                                            text = preset,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("action_preset_chip_$index")
                                )
                            }
                        }

                        if (isGuiding) {
                            Button(
                                onClick = onStopActionTask,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("stop_action_task_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StopCoral,
                                    contentColor = Color(0xFF1A070B)
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.StopCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_stop_button),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (goalInput.isNotBlank()) {
                                        onStartActionTask(goalInput)
                                    }
                                },
                                enabled = goalInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("start_action_task_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_start_button),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Live Task Radar & Active Step Telemetry
            item {
                AnimatedVisibility(
                    visible = guide.status != ActionTaskStatus.IDLE || guide.history.isNotEmpty()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = if (isGuiding) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                        } else {
                            LiveEmeraldContainer.copy(alpha = 0.28f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isGuiding) MaterialTheme.colorScheme.primary else LiveEmerald
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isGuiding) Icons.Filled.Radar else Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = if (isGuiding) MaterialTheme.colorScheme.primary else LiveEmerald,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (isGuiding) "Live Watcher Active" else "Task Completed",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isGuiding) MaterialTheme.colorScheme.primary else LiveEmerald
                                    )
                                }

                                Text(
                                    text = "Checks: ${guide.screenChecksCount} · Nudges: ${guide.voiceNudgesCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (guide.goal.isNotBlank()) {
                                Text(
                                    text = "Goal: ${guide.goal}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            if (guide.currentInstruction.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = guide.activePointer?.let { ptr ->
                                                val prefix = if (ptr.snappedToBounds) "◎ Snapped" else "✦ Step ${ptr.stepNumber}"
                                                "$prefix · ${ptr.label} (${ptr.xPercent.toInt()}%, ${ptr.yPercent.toInt()}%)"
                                            } ?: "Current Guidance",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = guide.currentInstruction,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            if (isGuiding) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CountdownPill(
                                        icon = Icons.Filled.Radar,
                                        label = "Next screen check",
                                        value = "${guide.secondsUntilNextCheck}s / ${guide.checkIntervalSec}s",
                                        accent = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    CountdownPill(
                                        icon = Icons.Filled.RecordVoiceOver,
                                        label = "Voice reminder",
                                        value = "${guide.secondsUntilNextNudge}s / ${guide.nudgeIntervalSec}s",
                                        accent = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Guided Step Timeline
            if (guide.history.isNotEmpty()) {
                item {
                    Text(
                        text = "Guided Steps",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(guide.history.reversed(), key = { "${it.stepNumber}_${it.timestampMs}" }) { step ->
                    ActionStepTimelineRow(step = step)
                }
            }

            // Cadence Settings Card (5s Screenshot Check / 10s Voice Nudge)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Watcher & Voice Cadence",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Screen check interval (default 5s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(3, 5, 8).forEach { sec ->
                                FilterChip(
                                    selected = settings.actionCheckIntervalSec == sec,
                                    onClick = { onSetCheckIntervalSec(sec) },
                                    label = { Text("${sec}s") },
                                    modifier = Modifier.testTag("check_interval_${sec}s")
                                )
                            }
                        }

                        Text(
                            text = "Voice reminder if idle (default 10s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(8, 10, 15).forEach { sec ->
                                FilterChip(
                                    selected = settings.actionNudgeIntervalSec == sec,
                                    onClick = { onSetNudgeIntervalSec(sec) },
                                    label = { Text("${sec}s") },
                                    modifier = Modifier.testTag("nudge_interval_${sec}s")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Spotlight Dimming Mask",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Dim surrounding screen with AGSL aurora + laser tether",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.spotlightOverlayEnabled,
                                onCheckedChange = onToggleSpotlight,
                                modifier = Modifier.testTag("action_spotlight_switch")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Hybrid Grid + Bounds Snap",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Overlay 0–100 coordinate ruler & snap onto exact UI buttons",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.visualGridEnabled,
                                onCheckedChange = onToggleVisualGrid,
                                modifier = Modifier.testTag("action_grid_snap_switch")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MagicOrbCanvas(
    isActive: Boolean,
    isGuiding: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "magic_orb")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isGuiding) 1800 else 3600,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )

    val cyan = MaterialTheme.colorScheme.primary
    val indigo = MaterialTheme.colorScheme.secondary
    val emerald = MaterialTheme.colorScheme.tertiary

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = size.minDimension * 0.28f

        // Soft ambient glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    cyan.copy(alpha = if (isActive) 0.48f else 0.22f),
                    indigo.copy(alpha = if (isActive) 0.22f else 0.08f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = size.minDimension * 0.52f
            ),
            radius = size.minDimension * 0.52f,
            center = Offset(cx, cy)
        )

        // Pulsing outer ring
        val pulse = (sin(phase * 2f) * 0.5f + 0.5f)
        drawCircle(
            color = cyan.copy(alpha = if (isActive) 0.35f + 0.45f * pulse else 0.28f),
            radius = baseR * (1.15f + 0.32f * pulse),
            center = Offset(cx, cy),
            style = Stroke(width = 3f)
        )

        // Core orb
        drawCircle(
            brush = Brush.linearGradient(listOf(cyan, indigo)),
            radius = baseR * (0.72f + 0.08f * pulse),
            center = Offset(cx, cy)
        )

        // Orbiting magic particles
        val count = if (isActive) 10 else 6
        for (i in 0 until count) {
            val angle = phase + (i * (2f * PI.toFloat() / count))
            val orbitR = baseR * (1.35f + (i % 3) * 0.28f)
            val px = cx + cos(angle) * orbitR
            val py = cy + sin(angle) * orbitR
            val pColor = when (i % 3) {
                0 -> cyan
                1 -> indigo
                else -> emerald
            }
            drawCircle(
                color = pColor.copy(alpha = if (isActive) 0.92f else 0.5f),
                radius = if (i % 2 == 0) 4.5f else 3f,
                center = Offset(px, py)
            )
        }
    }
}

@Composable
private fun CountdownPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ActionStepTimelineRow(step: ActionStepLog) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        if (step.completed) {
                            LiveEmeraldContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${step.stepNumber}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (step.completed) LiveEmerald else MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = step.pointerLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = step.instruction,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
