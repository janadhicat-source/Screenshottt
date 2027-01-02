package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.live.configureAppCheck
import com.example.data.model.CaptureStatus
import com.example.service.OverlayBubbleService
import com.example.service.ScreenControlBridge
import com.example.service.ScreenCaptureService
import com.example.ui.screens.ActionGuideScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveStudioScreen
import com.example.ui.screens.SettingsGuideScreen
import com.example.ui.theme.ScreenPulseTheme
import com.example.ui.viewmodel.MainViewModel

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    LIVE("Live", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, "nav_live"),
    ACTION("Action", Icons.Filled.AutoFixHigh, Icons.Outlined.AutoFixHigh, "nav_action"),
    HISTORY("History", Icons.Filled.History, Icons.Outlined.History, "nav_history"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {

    private val sessionManager by lazy {
        (application as ScreenPulseApp).container.liveSessionManager
    }

    private var openAccessibilityGuideFlag = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)
        if (intent?.getBooleanExtra(EXTRA_OPEN_ACCESSIBILITY_GUIDE, false) == true) {
            openAccessibilityGuideFlag.value = true
        }

        enableEdgeToEdge()

        val container = (application as ScreenPulseApp).container
        val factory = MainViewModel.Factory(
            sessionManager = container.liveSessionManager,
            sessionRepository = container.sessionRepository,
            preferencesManager = container.preferencesManager
        )

        setContent {
            val viewModel: MainViewModel = viewModel(factory = factory)
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            ScreenPulseTheme(themeMode = settings.themeMode) {
                ScreenPulseRoot(
                    viewModel = viewModel,
                    openAccessibilityTrigger = openAccessibilityGuideFlag.value,
                    onConsumeAccessibilityTrigger = { openAccessibilityGuideFlag.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_ACCESSIBILITY_GUIDE, false)) {
            openAccessibilityGuideFlag.value = true
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val settings = sessionManager.settings.value
        val snap = sessionManager.snapshot.value
        if (settings.autoBubbleOnLeave &&
            snap.frameTelemetry.captureStatus != CaptureStatus.OFF &&
            Settings.canDrawOverlays(this) &&
            !snap.overlayActive
        ) {
            startOverlayBubbleService()
        }
    }

    private fun startOverlayBubbleService() {
        val intent = OverlayBubbleService.showIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(this, intent)
        } else {
            startService(intent)
        }
    }

    companion object {
        const val EXTRA_OPEN_ACCESSIBILITY_GUIDE = "extra_open_accessibility_guide"
    }
}

@Composable
private fun ScreenPulseRoot(
    viewModel: MainViewModel,
    openAccessibilityTrigger: Boolean,
    onConsumeAccessibilityTrigger: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val snapshot by viewModel.liveSnapshot.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val historyQuery by viewModel.historyQuery.collectAsStateWithLifecycle()
    val selectedSessionId by viewModel.selectedSessionId.collectAsStateWithLifecycle()
    val selectedSessionMessages by viewModel.selectedSessionMessages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val customSinhalaPhrases by viewModel.customSinhalaPhrases.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.LIVE) }
    var showScreenShareDisclosure by remember { mutableStateOf(false) }
    var showOverlayDisclosure by remember { mutableStateOf(false) }
    var showAccessibilityDisclosure by remember(openAccessibilityTrigger) {
        mutableStateOf(openAccessibilityTrigger)
    }
    if (openAccessibilityTrigger) {
        onConsumeAccessibilityTrigger()
    }

    var hasOverlayPermission by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    var hasNotificationPermission by remember {
        mutableStateOf(checkNotificationPermission(context))
    }

    // Refresh permission badges whenever returning from System Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasNotificationPermission = checkNotificationPermission(context)
                ScreenControlBridge.refreshAccessibilityState(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || checkNotificationPermission(context)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            viewModel.startMic()
        } else {
            viewModel.showStatusNotice("Microphone permission denied. Allow Microphone in App Info to use live voice.")
        }
    }

    fun toggleLiveMic() {
        if (snapshot.isMicActive) {
            viewModel.stopMic()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = granted
        if (granted) {
            viewModel.startMic()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = ScreenCaptureService.startIntent(context, result.resultCode, result.data!!)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }

    fun launchProjectionConsent() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val projectionManager = context.getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        runCatching { context.startActivity(intent) }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        runCatching { context.startActivity(intent) }
    }

    fun openAppInfoSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        runCatching { context.startActivity(intent) }
    }

    fun ensureOverlayRunningIfPermitted(): Boolean {
        if (!Settings.canDrawOverlays(context)) {
            showOverlayDisclosure = true
            return false
        }
        if (!snapshot.overlayActive) {
            val intent = OverlayBubbleService.showIntent(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
        return true
    }

    fun toggleOverlayBubble() {
        if (!Settings.canDrawOverlays(context)) {
            showOverlayDisclosure = true
            return
        }
        if (snapshot.overlayActive) {
            context.startService(OverlayBubbleService.stopIntent(context))
        } else {
            val intent = OverlayBubbleService.showIntent(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        AppTab.LIVE -> LiveStudioScreen(
                            snapshot = snapshot,
                            settings = settings,
                            memories = memories,
                            customSinhalaPhrases = customSinhalaPhrases,
                            hasOverlayPermission = hasOverlayPermission,
                            onRequestScreenShare = { showScreenShareDisclosure = true },
                            onStopScreenShare = {
                                context.startService(ScreenCaptureService.stopIntent(context))
                            },
                            onPauseResumeCapture = { shouldPause ->
                                context.startService(
                                    if (shouldPause) ScreenCaptureService.pauseIntent(context)
                                    else ScreenCaptureService.resumeIntent(context)
                                )
                            },
                            onRequestAccessibility = { showAccessibilityDisclosure = true },
                            onStartAutoRead = viewModel::startAutoRead,
                            onStopAutoRead = viewModel::stopAutoRead,
                            onSetCaptureMode = viewModel::setCaptureMode,
                            onToggleOverlayBubble = ::toggleOverlayBubble,
                            onTogglePrivacyShield = viewModel::togglePrivacyShield,
                            onToggleVoiceOutput = viewModel::toggleVoiceOutput,
                            onToggleMute = viewModel::toggleMute,
                            onToggleMic = ::toggleLiveMic,
                            onInterrupt = viewModel::interrupt,
                            onReconnect = { viewModel.reconnect(useFallback = false) },
                            onSwitchModel = viewModel::switchPrimaryModel,
                            onSwitchPersona = { persona -> viewModel.switchPersona(persona) },
                            onSwitchLanguage = viewModel::switchLanguage,
                            onPokeCompanion = viewModel::pokeCompanion,
                            onToggleClingyFlirty = viewModel::setClingyFlirtyEnabled,
                            onToggleProactiveReachOut = viewModel::setProactiveReachOutEnabled,
                            onSaveCompanionNames = { newCompName, newUserNick ->
                                viewModel.setCompanionName(newCompName)
                                viewModel.setUserNickname(newUserNick)
                            },
                            onAddManualMemory = viewModel::addManualMemory,
                            onDeleteMemory = viewModel::deleteMemory,
                            onClearAllMemories = viewModel::clearAllMemories,
                            onAddCustomSinhalaPhrase = viewModel::addCustomSinhalaPhrase,
                            onDeleteCustomSinhalaPhrase = viewModel::deleteCustomSinhalaPhrase,
                            onNewSession = viewModel::startNewSession,
                            onSendPrompt = viewModel::sendPrompt,
                            onReplayVoice = viewModel::replayVoice,
                            onDismissNotice = viewModel::dismissNotice
                        )

                        AppTab.ACTION -> ActionGuideScreen(
                            snapshot = snapshot,
                            settings = settings,
                            hasOverlayPermission = hasOverlayPermission,
                            onToggleActionMode = viewModel::setActionModeEnabled,
                            onStartActionTask = { goal ->
                                if (Settings.canDrawOverlays(context)) {
                                    ensureOverlayRunningIfPermitted()
                                }
                                viewModel.startActionTask(goal)
                            },
                            onStopActionTask = viewModel::stopActionTask,
                            onToggleMagicPreview = {
                                if (ensureOverlayRunningIfPermitted()) {
                                    viewModel.toggleMagicPointerPreview()
                                }
                            },
                            onSetCheckIntervalSec = viewModel::setActionCheckIntervalSec,
                            onSetNudgeIntervalSec = viewModel::setActionNudgeIntervalSec,
                            onToggleSpotlight = viewModel::setSpotlightOverlayEnabled,
                            onToggleVisualGrid = viewModel::setVisualGridEnabled,
                            onRequestOverlayPermission = { showOverlayDisclosure = true },
                            onRequestAccessibility = { showAccessibilityDisclosure = true },
                            onToggleMic = ::toggleLiveMic
                        )

                        AppTab.HISTORY -> HistoryScreen(
                            sessions = sessions,
                            query = historyQuery,
                            selectedSessionId = selectedSessionId,
                            selectedSessionMessages = selectedSessionMessages,
                            onQueryChange = viewModel::updateHistoryQuery,
                            onSelectSession = viewModel::selectSessionForPreview,
                            onDeleteSession = viewModel::deleteSession,
                            onClearAll = viewModel::clearAllSessions,
                            onReplayVoice = viewModel::replayVoice
                        )

                        AppTab.SETTINGS -> SettingsGuideScreen(
                            settings = settings,
                            hasOverlayPermission = hasOverlayPermission,
                            hasNotificationPermission = hasNotificationPermission,
                            hasAccessibilityPermission = snapshot.accessibilityConnected,
                            onRequestOverlayPermission = {
                                if (hasOverlayPermission) {
                                    openOverlayPermissionSettings()
                                } else {
                                    showOverlayDisclosure = true
                                }
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onRequestAccessibilityPermission = {
                                if (snapshot.accessibilityConnected) {
                                    openAccessibilitySettings()
                                } else {
                                    showAccessibilityDisclosure = true
                                }
                            },
                            onSetPrimaryModel = viewModel::switchPrimaryModel,
                            onSetFallbackModel = viewModel::setFallbackModel,
                            onSetCaptureMode = viewModel::setCaptureMode,
                            onSetScrollOverlap = viewModel::setScrollOverlapPercent,
                            onToggleHideOverlay = viewModel::setHideOverlayDuringCapture,
                            onToggleSpotlight = viewModel::setSpotlightOverlayEnabled,
                            onToggleVisualGrid = viewModel::setVisualGridEnabled,
                            onSetFrameRate = viewModel::setFrameRate,
                            onSetJpegQuality = viewModel::setJpegQuality,
                            onSetMaxWidth = viewModel::setMaxFrameWidth,
                            onSetSpeechRate = viewModel::setSpeechRate,
                            onToggleVoiceOutput = viewModel::toggleVoiceOutput,
                            onToggleIncludeTranscripts = viewModel::setIncludeTranscripts,
                            onTogglePrivacyShield = viewModel::togglePrivacyShield,
                            onToggleAutoBubble = viewModel::setAutoBubbleOnLeave,
                            onSetThemeMode = viewModel::setThemeMode,
                            onSwitchPersona = viewModel::switchPersona,
                            onSetExpressiveVoice = viewModel::setExpressiveVoiceEnabled,
                            onSetSafetyBlockNone = viewModel::setSafetyBlockNone,
                            onSetResponseLengthMode = viewModel::setResponseLengthMode,
                            onSetEchoGuard = viewModel::setEchoGuardEnabled,
                            onToggleClingyFlirty = viewModel::setClingyFlirtyEnabled,
                            onToggleProactiveReachOut = viewModel::setProactiveReachOutEnabled,
                            onSetProactiveIntervalSec = viewModel::setProactiveIntervalSec,
                            onSetLanguage = viewModel::switchLanguage,
                            onSetLive1Voice = viewModel::switchLive1Voice,
                            onSaveGeminiApiKey = viewModel::saveGeminiApiKey,
                            onDebugTokenUpdated = viewModel::onDebugTokenUpdated,
                            onTestFailoverReconnect = {
                                currentTab = AppTab.LIVE
                                viewModel.reconnect(useFallback = true)
                            }
                        )
                    }
                }
            }
        }
    }

    // Play Store compliant prominent disclosure before MediaProjection consent
    if (showScreenShareDisclosure) {
        AlertDialog(
            onDismissRequest = { showScreenShareDisclosure = false },
            title = { Text("Screen Sharing Disclosure") },
            text = {
                Text(
                    "ScreenPulse Live captures compressed screen frames at ${settings.frameRateFps} FPS inside an ongoing foreground service so it can understand what you are viewing.\n\n" +
                        "You can pause, activate Privacy Shield, or stop sharing at any time from the app, notification, or corner bubble. Frames are never saved to disk."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showScreenShareDisclosure = false
                        launchProjectionConsent()
                    }
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showScreenShareDisclosure = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Play Store compliant prominent disclosure before SYSTEM_ALERT_WINDOW settings
    if (showOverlayDisclosure) {
        AlertDialog(
            onDismissRequest = { showOverlayDisclosure = false },
            title = { Text("Floating Bubble Permission") },
            text = {
                Text(
                    "Allow 'Display over other apps' so ScreenPulse Live can show a draggable corner bubble while you browse. Tap the bubble to chat without switching apps, or long-press it to stop capture and audio."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOverlayDisclosure = false
                        openOverlayPermissionSettings()
                    }
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverlayDisclosure = false }) {
                    Text("Not Now")
                }
            }
        )
    }

    // Play Store compliant prominent disclosure before enabling Accessibility Service
    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            title = { Text("Enable Screen Control") },
            text = {
                Text(
                    "Turn on 'ScreenPulse Screen Control' in Android Accessibility Settings (Installed apps) so we can:\n\n" +
                        "1. Snap a clean screenshot on-demand (hiding our bubble automatically).\n" +
                        "2. Inspect visible non-password button bounds solely during capture so glowing pointers snap cleanly onto exact buttons (zero password reading or background logging).\n" +
                        "3. Scroll, swipe, tap, or read all comments when you ask.\n\n" +
                        "Sideloaded APK tip (Android 13+): If the toggle is greyed out as a 'Restricted setting', tap 'App Info' below → tap ⋮ (top right) → 'Allow restricted settings', then open Accessibility."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAccessibilityDisclosure = false
                        openAccessibilitySettings()
                    }
                ) {
                    Text("Accessibility")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            openAppInfoSettings()
                        }
                    ) {
                        Text("App Info")
                    }
                    TextButton(onClick = { showAccessibilityDisclosure = false }) {
                        Text("Close")
                    }
                }
            }
        )
    }
}

private fun checkNotificationPermission(context: android.content.Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
