package com.example.data.live

import com.example.data.local.PreferencesManager
import com.example.data.local.SessionRepository
import com.example.data.model.ActionGuideState
import com.example.data.model.ActionStepLog
import com.example.data.model.ActionTaskStatus
import com.example.data.model.AppSettings
import com.example.data.model.CaptureMode
import com.example.data.model.CaptureStatus
import com.example.data.model.ChatMessage
import com.example.data.model.CompanionMemory
import com.example.data.model.CompanionMemoryCategory
import com.example.data.model.CompanionPersona
import com.example.data.model.CompanionVibeState
import com.example.data.model.EmotionMood
import com.example.data.model.FrameTelemetry
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveSessionSnapshot
import com.example.data.model.LiveVoiceOption
import com.example.data.model.MessageRole
import com.example.data.model.PointerShape
import com.example.data.model.ResponseLengthMode
import com.example.data.model.ScreenPointerTarget
import com.example.data.model.SessionConnectionState
import com.example.data.model.SinhalaPhraseEntry
import com.example.data.model.SpokenLanguage
import com.example.service.CapturedFrame
import com.example.service.ScreenControlBridge
import com.example.service.ScreenPulseAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Stateful orchestrator for the real-time Gemini Live WebSocket session:
 * - Bridges FirebaseLiveSessionRepository (`gemini-3.8-live` native audio) & DirectGeminiLiveRepository (`gemini-live-1`)
 * - Executes Gemini Live Tool Calls (`scroll_screen`, `swipe_screen`, `tap_screen`, `press_back`,
 *   `start_read_all`, `stop_read_all`, `capture_fresh_screenshot`, `set_companion_mood`)
 * - Handles compound typed gestures ("scroll down and read the top reply") deterministically in 1 turn
 * - Manages Companion Persona & Emotional expression (Best Friend, Coach, Calm, Custom)
 * - Streams battery-smart on-demand screenshots or continuous MediaProjection frames
 */
class LiveSessionManager(
    private val aiRepository: AiRepository,
    private val voiceEngine: VoiceOutputEngine,
    private val micStreamer: LiveMicStreamer,
    private val pcmPlayer: PcmAudioPlayer,
    private val sessionRepository: SessionRepository,
    private val preferencesManager: PreferencesManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _snapshot = MutableStateFlow(
        LiveSessionSnapshot(isPlaceholderBackend = aiRepository.isPlaceholderBackend)
    )
    val snapshot: StateFlow<LiveSessionSnapshot> = _snapshot.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private var messageObserverJob: Job? = null
    private var reconnectJob: Job? = null
    private var autoReadJob: Job? = null
    private var actionGuideJob: Job? = null
    private var previewPointerJob: Job? = null
    private var companionLifeJob: Job? = null
    private var pendingTurnComplete: CompletableDeferred<String>? = null
    private val recentFrameTimestamps = ArrayDeque<Long>()

    @Volatile
    private var lastActionCheckAtMs: Long = 0L

    @Volatile
    private var lastActionNudgeAtMs: Long = 0L

    @Volatile
    private var lastActionCheckedFrame: CapturedFrame? = null

    @Volatile
    private var lastUserActivityAtMs: Long = System.currentTimeMillis()

    @Volatile
    private var lastProactiveCheckInAtMs: Long = 0L

    @Volatile
    private var cachedMemories: List<CompanionMemory> = emptyList()

    @Volatile
    private var cachedCustomSinhalaPhrases: List<SinhalaPhraseEntry> = emptyList()

    @Volatile
    private var lastProactivePeekFrame: CapturedFrame? = null

    @Volatile
    private var userTurnCounter: Int = 0

    private val recentAssistantReplies = ArrayDeque<String>()
    private val recentProactiveScenarios = ArrayDeque<Int>()

    private val assistantDraftBuffer = StringBuilder()
    private val userTranscriptBuffer = StringBuilder()

    init {
        scope.launch {
            preferencesManager.settingsFlow.collect { updated ->
                _settings.value = updated
                ScreenControlBridge.visualGridEnabled = updated.visualGridEnabled
                voiceEngine.setSpeechRate(updated.speechRate)
                val muteOutput = !updated.voiceOutputEnabled || updated.isMuted
                aiRepository.setAudioMuted(muteOutput)
                if (muteOutput) {
                    voiceEngine.stop()
                }
                _snapshot.update { current ->
                    val captureStatus = when {
                        current.frameTelemetry.captureStatus == CaptureStatus.OFF -> CaptureStatus.OFF
                        updated.privacyShieldActive -> CaptureStatus.PRIVACY_SHIELD
                        current.frameTelemetry.captureStatus == CaptureStatus.PAUSED -> CaptureStatus.PAUSED
                        else -> CaptureStatus.CAPTURING
                    }
                    current.copy(
                        activeModel = if (current.isUsingFallback) updated.fallbackModel else updated.primaryModel,
                        activePersona = updated.companionPersona,
                        activeLanguage = updated.spokenLanguage,
                        frameTelemetry = current.frameTelemetry.copy(captureStatus = captureStatus),
                        actionGuide = current.actionGuide.copy(
                            isActionModeEnabled = updated.actionModeEnabled,
                            checkIntervalSec = updated.actionCheckIntervalSec,
                            nudgeIntervalSec = updated.actionNudgeIntervalSec
                        ),
                        companionVibe = current.companionVibe.copy(
                            companionName = updated.companionName,
                            userNickname = updated.userNickname
                        )
                    )
                }
            }
        }

        scope.launch {
            preferencesManager.affectionLevelFlow.collect { level ->
                _snapshot.update { current ->
                    current.copy(
                        companionVibe = current.companionVibe.copy(affectionLevel = level)
                    )
                }
            }
        }

        scope.launch {
            sessionRepository.observeMemories().collect { memories ->
                cachedMemories = memories
                _snapshot.update { it.copy(memoriesCount = memories.size) }
            }
        }

        scope.launch {
            sessionRepository.observeCustomSinhalaPhrases().collect { phrases ->
                cachedCustomSinhalaPhrases = phrases
            }
        }

        scope.launch {
            aiRepository.isSpeakingAudio.collect { speaking ->
                _snapshot.update { it.copy(isSpeaking = speaking) }
            }
        }

        scope.launch {
            aiRepository.events.collect { event ->
                handleLiveEvent(event)
            }
        }

        scope.launch {
            pcmPlayer.warnings.collect { warning ->
                _snapshot.update { it.copy(statusNotice = warning) }
            }
        }

        scope.launch {
            ScreenControlBridge.accessibilityConnected.collect { connected ->
                _snapshot.update { it.copy(accessibilityConnected = connected) }
            }
        }
    }

    private suspend fun handleLiveEvent(event: LiveServerEvent) {
        when (event) {
            is LiveServerEvent.Connected -> {
                _snapshot.update {
                    it.copy(
                        connectionState = SessionConnectionState.CONNECTED,
                        statusNotice = null
                    )
                }
            }

            is LiveServerEvent.InputTranscript -> {
                markUserEngaged()
                userTranscriptBuffer.append(event.text)
                val currentHeard = userTranscriptBuffer.toString().trim()
                if (isStopTaskCommand(currentHeard)) {
                    stopActionTask(announce = true)
                    stopAutoRead(announce = false)
                    interruptCurrentTurnSync(recordInterruption = true)
                    flushUserTranscript()
                    return
                }
                if (isStopCommand(currentHeard)) {
                    stopAutoRead(announce = false)
                    interruptCurrentTurnSync(recordInterruption = true)
                    flushUserTranscript()
                    return
                }
                // Let Gemini Live's native tool calls handle spoken gestures & Read-All without double-firing.
                if (currentHeard.endsWith(".") || currentHeard.endsWith("?") || currentHeard.endsWith("!")) {
                    flushUserTranscript()
                    inferMoodFromUserText(currentHeard)
                    detectAndApplyPersonaSwitch(currentHeard)
                }
            }

            is LiveServerEvent.ToolCalls -> {
                handleModelToolCalls(event.calls)
            }

            is LiveServerEvent.OutputTranscriptDelta -> {
                flushUserTranscript()
                assistantDraftBuffer.append(event.delta)
                val draft = assistantDraftBuffer.toString()
                inferMoodFromAssistantText(draft)
                _snapshot.update {
                    it.copy(
                        isGenerating = true,
                        streamingDraft = draft,
                        lastAssistantReply = draft
                    )
                }
            }

            is LiveServerEvent.TurnComplete -> {
                flushUserTranscript()
                val turnAudioBytes = pcmPlayer.currentTurnAudioBytes()
                pcmPlayer.resetTurnAudioCounter()
                val finalReply = assistantDraftBuffer.toString().trim()
                assistantDraftBuffer.clear()
                val displayReply = finalReply.replace(END_MARKER, "").trim()
                if (displayReply.isNotBlank()) {
                    recordAssistantReply(displayReply)
                }
                val sessionId = _snapshot.value.activeSessionId
                if (displayReply.isNotBlank() && sessionId != null) {
                    sessionRepository.appendMessage(
                        ChatMessage(
                            sessionId = sessionId,
                            role = MessageRole.ASSISTANT,
                            content = displayReply,
                            modelId = event.modelId,
                            isPlaceholder = false,
                            frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
                        )
                    )
                }
                var audioNotice: String? = null
                val voiceEnabledNow = _settings.value.voiceOutputEnabled && !_settings.value.isMuted
                if (voiceEnabledNow && displayReply.isNotBlank()) {
                    if (turnAudioBytes == 0L) {
                        audioNotice = "Live turn returned text without audio — playing backup voice."
                        voiceEngine.speak(displayReply)
                    } else if (pcmPlayer.isMediaVolumeZero()) {
                        audioNotice = "Media volume is 0 — turn up Media volume to hear her voice."
                    }
                }
                _snapshot.update {
                    it.copy(
                        isGenerating = false,
                        streamingDraft = "",
                        lastAssistantReply = displayReply.ifBlank { it.lastAssistantReply },
                        statusNotice = audioNotice ?: it.statusNotice
                    )
                }
                pendingTurnComplete?.complete(finalReply)
            }

            is LiveServerEvent.Interrupted -> {
                pcmPlayer.resetTurnAudioCounter()
                savePartialAssistantAsInterrupted()
                pendingTurnComplete?.cancel()
                _snapshot.update {
                    it.copy(
                        isGenerating = false,
                        isSpeaking = false,
                        streamingDraft = "",
                        statusNotice = "Interrupted (barge-in)."
                    )
                }
            }

            is LiveServerEvent.GoAway -> {
                _snapshot.update { it.copy(statusNotice = event.reason) }
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }

            is LiveServerEvent.Error -> {
                val hadNoDraft = assistantDraftBuffer.isEmpty()
                val wasGenerating = _snapshot.value.isGenerating
                savePartialAssistantAsInterrupted()
                pendingTurnComplete?.cancel()
                _snapshot.update {
                    it.copy(
                        isGenerating = false,
                        streamingDraft = "",
                        connectionState = if (event.isTransient) {
                            SessionConnectionState.RECONNECTING
                        } else {
                            SessionConnectionState.ERROR
                        },
                        lastAssistantReply = if (wasGenerating && hadNoDraft) {
                            "Live error: ${event.message}"
                        } else {
                            it.lastAssistantReply
                        },
                        statusNotice = event.message
                    )
                }
            }

            is LiveServerEvent.Disconnected -> {
                stopMic()
                if (_snapshot.value.connectionState == SessionConnectionState.CONNECTED) {
                    _snapshot.update {
                        it.copy(
                            connectionState = SessionConnectionState.DISCONNECTED,
                            isGenerating = false
                        )
                    }
                }
            }
        }
    }

    private suspend fun handleModelToolCalls(calls: List<LiveToolCall>) {
        val prefs = _settings.value
        val sessionId = _snapshot.value.activeSessionId
        val responses = mutableListOf<LiveToolResult>()

        for (call in calls) {
            when (call.name) {
                FirebaseLiveSessionRepository.TOOL_SET_MOOD -> {
                    val mood = EmotionMood.fromTag(call.args["mood"])
                    voiceEngine.setMood(mood)
                    val rawPersona = call.args["persona"]?.trim()?.lowercase().orEmpty()
                    val matchedPersona = when {
                        "best" in rawPersona || "friend" in rawPersona -> CompanionPersona.BEST_FRIEND
                        "coach" in rawPersona -> CompanionPersona.COACH
                        "calm" in rawPersona -> CompanionPersona.CALM_COMPANION
                        "assistant" in rawPersona -> CompanionPersona.ASSISTANT
                        else -> null
                    }
                    if (matchedPersona != null && matchedPersona != _settings.value.companionPersona) {
                        preferencesManager.setCompanionPersona(matchedPersona)
                    }
                    _snapshot.update {
                        it.copy(
                            currentMood = mood,
                            activePersona = matchedPersona ?: it.activePersona
                        )
                    }
                    responses += LiveToolResult(
                        id = call.id,
                        name = call.name,
                        result = mapOf("status" to "ok", "mood" to mood.label)
                    )
                }

                LivePromptBuilder.TOOL_SAVE_MEMORY -> {
                    val category = CompanionMemoryCategory.fromTag(call.args["category"])
                    val content = call.args["content"]?.trim().orEmpty()
                    val importance = call.args["importance"]?.toIntOrNull()?.coerceIn(1, 5) ?: 4
                    val nickname = call.args["user_nickname"]?.trim().orEmpty()

                    if (nickname.isNotBlank()) {
                        preferencesManager.setUserNickname(nickname)
                    }
                    val savedId = if (content.isNotBlank()) {
                        sessionRepository.saveCompanionMemory(category, content, importance)
                    } else null
                    val updatedAffection = preferencesManager.adjustAffection(2)
                    val notice = when {
                        nickname.isNotBlank() && content.isNotBlank() ->
                            "♡ Remembered ($nickname): $content"
                        content.isNotBlank() ->
                            "♡ Remembered: $content"
                        nickname.isNotBlank() ->
                            "♡ New pet name: $nickname"
                        else -> null
                    }
                    if (notice != null) {
                        _snapshot.update {
                            it.copy(
                                companionVibe = it.companionVibe.copy(
                                    affectionLevel = updatedAffection,
                                    userNickname = nickname.ifBlank { it.companionVibe.userNickname }
                                ),
                                statusNotice = notice
                            )
                        }
                    }
                    responses += LiveToolResult(
                        id = call.id,
                        name = call.name,
                        result = mapOf(
                            "status" to if (savedId != null || nickname.isNotBlank()) "saved" else "ignored",
                            "affection_level" to updatedAffection.toString()
                        )
                    )
                }

                LivePromptBuilder.TOOL_EXPRESS_STATE -> {
                    val mood = EmotionMood.fromTag(call.args["mood"])
                    val vibeTag = call.args["vibe_tag"]?.trim().orEmpty()
                    val innerThought = call.args["inner_thought"]?.trim().orEmpty()
                    val activity = call.args["activity"]?.trim().orEmpty()
                    val delta = (call.args["affection_delta"]?.toIntOrNull() ?: 1).coerceIn(-3, 5)

                    voiceEngine.setMood(mood)
                    val updatedAffection = if (delta != 0) {
                        preferencesManager.adjustAffection(delta)
                    } else {
                        _snapshot.value.companionVibe.affectionLevel
                    }
                    _snapshot.update { snap ->
                        snap.copy(
                            currentMood = mood,
                            companionVibe = snap.companionVibe.copy(
                                affectionLevel = updatedAffection,
                                vibeTag = vibeTag.ifBlank { mood.label },
                                innerThought = innerThought.ifBlank { snap.companionVibe.innerThought },
                                currentActivity = activity.ifBlank { snap.companionVibe.currentActivity }
                            )
                        )
                    }
                    responses += LiveToolResult(
                        id = call.id,
                        name = call.name,
                        result = mapOf(
                            "status" to "updated",
                            "affection_level" to updatedAffection.toString(),
                            "mood" to mood.label
                        )
                    )
                }

                FirebaseLiveSessionRepository.TOOL_START_READ_ALL -> {
                    val service = ScreenPulseAccessibilityService.instance
                    if (service == null) {
                        _snapshot.update {
                            it.copy(statusNotice = "Enable Screen Control (Accessibility) to auto-read & scroll.")
                        }
                        responses += LiveToolResult(
                            id = call.id,
                            name = call.name,
                            result = mapOf(
                                "status" to "accessibility_disabled",
                                "instruction" to "Tell the user kindly to tap 'Enable Control' so you can scroll and read comments."
                            )
                        )
                    } else if (_snapshot.value.isAutoReading) {
                        responses += LiveToolResult(
                            id = call.id,
                            name = call.name,
                            result = mapOf("status" to "already_reading")
                        )
                    } else {
                        startAutoRead()
                        responses += LiveToolResult(
                            id = call.id,
                            name = call.name,
                            result = mapOf(
                                "status" to "started_read_all_loop",
                                "instruction" to "Give a quick 2-4 word confirmation (e.g. 'On it!'); the Read-All loop will send page 1 immediately."
                            )
                        )
                    }
                }

                FirebaseLiveSessionRepository.TOOL_STOP_READ_ALL -> {
                    stopAutoRead(announce = true)
                    responses += LiveToolResult(
                        id = call.id,
                        name = call.name,
                        result = mapOf("status" to "stopped")
                    )
                }

                FirebaseLiveSessionRepository.TOOL_SCROLL_SCREEN -> {
                    val service = ScreenPulseAccessibilityService.instance
                    if (service == null) {
                        _snapshot.update {
                            it.copy(statusNotice = "Enable Screen Control (Accessibility) to scroll.")
                        }
                        responses += LiveToolResult(
                            id = call.id,
                            name = call.name,
                            result = mapOf(
                                "status" to "accessibility_disabled",
                                "instruction" to "Ask the user to tap 'Enable Control' in Accessibility Settings first."
                            )
                        )
                    } else if (_snapshot.value.isAutoReading) {
                        responses += LiveToolResult(
                            id = call.id,
                            name = call.name,
                            result = mapOf(
                                "status" to "managed_by_read_all",
                                "instruction" to "Do not manually scroll during an active Read-All page; the app scrolls automatically after your spoken turn."
                            )
                        )
                    } else {
                        val dir = call.args["direction"]?.lowercase() ?: "down"
                        val overlap = call.args["overlap_percent"]?.toIntOrNull()?.coerceIn(15, 50)
                            ?: prefs.scrollOverlapPercent
                        _snapshot.update { it.copy(statusNotice = "Scrolling $dir…") }
                        val ok = if (dir == "up") service.scrollUp(overlap) else service.scrollDown(overlap)
                        if (!ok) {
                            responses += LiveToolResult(
                                id = call.id,
                                name = call.name,
                                result = mapOf("status" to "gesture_failed")
                            )
                        } else {
                            delay(720L)
                            val captured = snapAndPushFrame(prefs, sessionId)
                            responses += LiveToolResult(
                                id = call.id,
                                name = call.name,
                                result = mapOf(
                                    "status" to if (captured) "scrolled_and_captured" else "scrolled",
                                    "direction" to dir,
                                    "overlap_percent" to overlap.toString()
                                )
                            )
                        }
                    }
                }

                FirebaseLiveSessionRepository.TOOL_SWIPE_SCREEN -> {
                    val service = ScreenPulseAccessibilityService.instance
                    if (service == null) {
                        responses += LiveToolResult(
                            id = call.id,
                            name = call.name,
                            result = mapOf("status" to "accessibility_disabled")
                        )
                    } else {
                        val dir = call.args["direction"]?.lowercase() ?: "left"
                        _snapshot.update { it.copy(statusNotice = "Swiping $dir…") }
                        val ok = if (dir == "right") service.swipeRight() else service.swipeLeft()
                        if (ok) {
                            delay(550L)
                            val captured = snapAndPushFrame(prefs, sessionId)
                            responses += LiveToolResult(
                                id = call.id,
                                name = call.name,
                                result = mapOf("status" to if (captured) "swiped_and_captured" else "swiped", "direction" to dir)
                            )
                        } else {
                            responses += LiveToolResult(id = call.id, name = call.name, result = mapOf("status" to "gesture_failed"))
                        }
                    }
                }

                FirebaseLiveSessionRepository.TOOL_TAP_SCREEN -> {
                    val service = ScreenPulseAccessibilityService.instance
                    if (service == null) {
                        responses += LiveToolResult(
                            id = call.id,
                            name = call.name,
                            result = mapOf("status" to "accessibility_disabled")
                        )
                    } else {
                        val (xPct, yPct) = com.example.service.ScreenGridAnnotator.resolveTapCoordinates(
                            args = call.args,
                            anchors = ScreenControlBridge.latestUiAnchors
                        )
                        _snapshot.update { it.copy(statusNotice = "Tapping (${xPct.toInt()}%, ${yPct.toInt()}%)…") }
                        val ok = service.tapNormalized(xPct / 100f, yPct / 100f)
                        if (ok) {
                            delay(650L)
                            val captured = snapAndPushFrame(prefs, sessionId)
                            responses += LiveToolResult(
                                id = call.id,
                                name = call.name,
                                result = mapOf("status" to if (captured) "tapped_and_captured" else "tapped")
                            )
                        } else {
                            responses += LiveToolResult(id = call.id, name = call.name, result = mapOf("status" to "gesture_failed"))
                        }
                    }
                }

                FirebaseLiveSessionRepository.TOOL_PRESS_BACK -> {
                    val service = ScreenPulseAccessibilityService.instance
                    if (service == null) {
                        responses += LiveToolResult(
                            id = call.id,
                            name = call.name,
                            result = mapOf("status" to "accessibility_disabled")
                        )
                    } else {
                        _snapshot.update { it.copy(statusNotice = "Pressing Back…") }
                        val ok = service.performBack()
                        if (ok) {
                            delay(600L)
                            val captured = snapAndPushFrame(prefs, sessionId)
                            responses += LiveToolResult(
                                id = call.id,
                                name = call.name,
                                result = mapOf("status" to if (captured) "went_back_and_captured" else "went_back")
                            )
                        } else {
                            responses += LiveToolResult(id = call.id, name = call.name, result = mapOf("status" to "gesture_failed"))
                        }
                    }
                }

                FirebaseLiveSessionRepository.TOOL_CAPTURE_FRESH -> {
                    val captured = snapAndPushFrame(prefs, sessionId)
                    responses += LiveToolResult(
                        id = call.id,
                        name = call.name,
                        result = mapOf("status" to if (captured) "captured" else "capture_unavailable")
                    )
                }

                FirebaseLiveSessionRepository.TOOL_SHOW_POINTER -> {
                    previewPointerJob?.cancel()
                    val now = System.currentTimeMillis()
                    lastActionNudgeAtMs = now
                    val anchors = ScreenControlBridge.latestUiAnchors
                    val currentScreenSig = LivePromptBuilder.buildScreenSignature(anchors)

                    var resolvedPointer: ScreenPointerTarget? = null
                    _snapshot.update { snap ->
                        val guide = snap.actionGuide
                        val candidateStep = guide.stepCount + 1
                        val pointer = com.example.service.ScreenGridAnnotator.resolvePointerTarget(
                            args = call.args,
                            anchors = anchors,
                            stepNumber = candidateStep,
                            fallbackInstruction = guide.currentInstruction
                        )
                        val normAnchor = pointer.anchorText.trim().lowercase()
                        val lastEntry = guide.history.lastOrNull()
                        val sameScreenAsLast = lastEntry != null && (
                            (currentScreenSig.isNotBlank() && lastEntry.screenSignature == currentScreenSig) ||
                                (currentScreenSig.isBlank() && lastEntry.screenSignature.isBlank())
                            )
                        val isSameAsLast = lastEntry != null && sameScreenAsLast && (
                            (normAnchor.isNotBlank() && lastEntry.anchorText.trim().lowercase() == normAnchor) ||
                                (
                                    guide.activePointer != null &&
                                        kotlin.math.abs(guide.activePointer.xPercent - pointer.xPercent) < 4f &&
                                        kotlin.math.abs(guide.activePointer.yPercent - pointer.yPercent) < 4f &&
                                        (
                                            pointer.label.equals(guide.activePointer.label, ignoreCase = true) ||
                                                pointer.stepInstruction.equals(guide.currentInstruction, ignoreCase = true)
                                            )
                                    )
                            )

                        val matchedEarlierCompleted = !isSameAsLast && normAnchor.isNotBlank() &&
                            guide.history.dropLast(1).any { prev ->
                                prev.completed &&
                                    prev.anchorText.trim().lowercase() == normAnchor &&
                                    (currentScreenSig.isBlank() || prev.screenSignature == currentScreenSig)
                            }

                        val finalStepNum = if (isSameAsLast && lastEntry != null) {
                            lastEntry.stepNumber
                        } else {
                            candidateStep
                        }
                        val finalPointer = pointer.copy(stepNumber = finalStepNum, updatedAtMs = now)
                        resolvedPointer = finalPointer

                        val updatedHistory = when {
                            isSameAsLast && lastEntry != null -> {
                                guide.history.dropLast(1) + lastEntry.copy(
                                    instruction = finalPointer.stepInstruction.ifBlank { lastEntry.instruction },
                                    pointerLabel = finalPointer.label.ifBlank { lastEntry.pointerLabel },
                                    anchorText = finalPointer.anchorText.ifBlank { lastEntry.anchorText },
                                    timestampMs = now,
                                    repeatCount = lastEntry.repeatCount + 1,
                                    outcomeNote = "Still active after ${lastEntry.repeatCount + 1} prompts"
                                )
                            }
                            finalPointer.stepInstruction.isNotBlank() || finalPointer.label.isNotBlank() -> {
                                val closedPrior = guide.history.map { prev ->
                                    if (!prev.completed) prev.copy(completed = true) else prev
                                }
                                (closedPrior + ActionStepLog(
                                    stepNumber = finalStepNum,
                                    instruction = finalPointer.stepInstruction.ifBlank { finalPointer.label },
                                    pointerLabel = finalPointer.label,
                                    timestampMs = now,
                                    completed = false,
                                    anchorText = finalPointer.anchorText,
                                    screenSignature = currentScreenSig,
                                    repeatCount = 1,
                                    outcomeNote = if (matchedEarlierCompleted) "Re-targeted earlier anchor — check alternate path" else ""
                                )).takeLast(20)
                            }
                            else -> guide.history
                        }

                        val updatedVisited = if (
                            currentScreenSig.isNotBlank() &&
                            guide.visitedScreenSignatures.lastOrNull() != currentScreenSig
                        ) {
                            (guide.visitedScreenSignatures + currentScreenSig).takeLast(12)
                        } else {
                            guide.visitedScreenSignatures
                        }

                        val snapTag = if (finalPointer.snappedToBounds) "◎ Snapped: " else "Guiding: "
                        snap.copy(
                            actionGuide = guide.copy(
                                activePointer = finalPointer,
                                currentInstruction = finalPointer.stepInstruction.ifBlank {
                                    finalPointer.label.ifBlank { guide.currentInstruction }
                                },
                                stepCount = finalStepNum,
                                isPreviewActive = false,
                                history = updatedHistory,
                                lastScreenSignature = currentScreenSig.ifBlank { guide.lastScreenSignature },
                                visitedScreenSignatures = updatedVisited
                            ),
                            statusNotice = "$snapTag${finalPointer.label}"
                        )
                    }

                    val activePtr = resolvedPointer
                    responses += LiveToolResult(
                        id = call.id,
                        name = call.name,
                        result = mapOf(
                            "status" to if (activePtr?.snappedToBounds == true) "pointer_snapped_to_button" else "pointer_shown",
                            "x_percent" to (activePtr?.xPercent?.toInt() ?: 50).toString(),
                            "y_percent" to (activePtr?.yPercent?.toInt() ?: 50).toString(),
                            "snapped" to (activePtr?.snappedToBounds == true).toString(),
                            "label" to (activePtr?.label ?: "")
                        )
                    )
                }

                FirebaseLiveSessionRepository.TOOL_CLEAR_POINTER -> {
                    previewPointerJob?.cancel()
                    _snapshot.update { snap ->
                        snap.copy(
                            actionGuide = snap.actionGuide.copy(
                                activePointer = null,
                                isPreviewActive = false
                            )
                        )
                    }
                    responses += LiveToolResult(
                        id = call.id,
                        name = call.name,
                        result = mapOf("status" to "pointer_cleared")
                    )
                }

                FirebaseLiveSessionRepository.TOOL_START_ACTION_TASK -> {
                    val goal = call.args["goal"]?.trim().orEmpty()
                        .ifBlank { "Guide user step-by-step on screen" }
                    if (_snapshot.value.actionGuide.status != ActionTaskStatus.GUIDING) {
                        startActionTask(goal = goal, sendKickoffTurn = false)
                    } else {
                        _snapshot.update { snap ->
                            snap.copy(actionGuide = snap.actionGuide.copy(goal = goal))
                        }
                    }
                    responses += LiveToolResult(
                        id = call.id,
                        name = call.name,
                        result = mapOf("status" to "action_task_active", "goal" to goal)
                    )
                }

                FirebaseLiveSessionRepository.TOOL_COMPLETE_ACTION_TASK -> {
                    val summary = call.args["summary"]?.trim().orEmpty()
                        .ifBlank { "Task completed!" }
                    completeActionTask(summary)
                    responses += LiveToolResult(
                        id = call.id,
                        name = call.name,
                        result = mapOf("status" to "action_task_completed", "summary" to summary)
                    )
                }
            }
        }

        if (responses.isNotEmpty()) {
            aiRepository.sendToolResponses(responses)
        }
    }

    private suspend fun snapAndPushFrame(prefs: AppSettings, sessionId: Long?): Boolean {
        if (prefs.privacyShieldActive) return false
        return when (val outcome = captureBestSingleFrame(prefs)) {
            is CaptureOutcome.Success -> {
                if (sessionId != null) {
                    recordFrameTelemetryOnly(outcome.frame, sessionId)
                }
                aiRepository.sendScreenFrame(outcome.frame.jpegBytes, outcome.frame.width, outcome.frame.height)
                delay(260L)
                true
            }
            else -> false
        }
    }

    private suspend fun flushUserTranscript() {
        val spoken = userTranscriptBuffer.toString().trim()
        userTranscriptBuffer.clear()
        val sessionId = _snapshot.value.activeSessionId ?: return
        if (spoken.isBlank()) return
        val isFirst = _snapshot.value.messages.none { it.role == MessageRole.USER }
        sessionRepository.appendMessage(
            ChatMessage(
                sessionId = sessionId,
                role = MessageRole.USER,
                content = spoken,
                modelId = _snapshot.value.activeModel.id,
                frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
            )
        )
        if (isFirst) {
            sessionRepository.updateTitle(sessionId, spoken)
        }
    }

    private suspend fun savePartialAssistantAsInterrupted() {
        val partial = assistantDraftBuffer.toString().trim()
        assistantDraftBuffer.clear()
        val sessionId = _snapshot.value.activeSessionId
        if (partial.isNotBlank() && sessionId != null) {
            sessionRepository.appendMessage(
                ChatMessage(
                    sessionId = sessionId,
                    role = MessageRole.ASSISTANT,
                    content = "$partial [Interrupted]",
                    modelId = _snapshot.value.activeModel.id,
                    isPlaceholder = false,
                    wasInterrupted = true,
                    frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
                )
            )
        }
    }

    suspend fun ensureConnected(useFallback: Boolean = false, forceReconnect: Boolean = false): Long {
        val current = _snapshot.value
        val existingId = current.activeSessionId
        if (!forceReconnect &&
            existingId != null &&
            current.connectionState == SessionConnectionState.CONNECTED &&
            aiRepository.isConnected &&
            !useFallback
        ) {
            return existingId
        }

        val prefs = preferencesManager.settingsFlow.first()
        val targetModel = if (useFallback) prefs.fallbackModel else prefs.primaryModel
        val tokenToResume = current.resumeToken.ifBlank { null }
        val memories = sessionRepository.getTopMemories(14)
        val customPhrases = sessionRepository.getCustomSinhalaPhrases().also {
            cachedCustomSinhalaPhrases = it
        }
        val affection = preferencesManager.affectionLevelFlow.first()
        val recentMsgs = _snapshot.value.messages.takeLast(8)
        val rotationSeed = (System.currentTimeMillis() / 1000L).toInt()
        val companionContext = LivePromptBuilder.buildCompanionContextPrompt(
            companionName = prefs.companionName,
            userNickname = prefs.userNickname,
            affectionLevel = affection,
            clingyFlirtyEnabled = prefs.clingyFlirtyEnabled,
            memories = memories,
            recentMessages = recentMsgs,
            lastCompletedTaskSummary = _snapshot.value.actionGuide.lastCompletedTaskSummary
        )
        val sinhalaTrainingPrompt = if (prefs.spokenLanguage != SpokenLanguage.ENGLISH) {
            SinhalaSpokenDatabase.buildSinhalaTrainingPrompt(
                customPhrases = customPhrases,
                rotationSeed = rotationSeed
            )
        } else {
            ""
        }

        _snapshot.update {
            it.copy(
                connectionState = if (tokenToResume != null) {
                    SessionConnectionState.RECONNECTING
                } else {
                    SessionConnectionState.CONNECTING
                },
                activeModel = targetModel,
                activePersona = prefs.companionPersona,
                activeLanguage = prefs.spokenLanguage,
                isUsingFallback = useFallback,
                statusNotice = null
            )
        }

        val result = aiRepository.connect(
            model = targetModel,
            resumeToken = tokenToResume,
            persona = prefs.companionPersona,
            expressiveVoice = prefs.expressiveVoiceEnabled,
            customPersonaPrompt = prefs.customPersonaPrompt,
            language = prefs.spokenLanguage,
            voiceOption = prefs.live1Voice,
            apiKeyOverride = prefs.geminiApiKey,
            companionContextPrompt = companionContext,
            sinhalaTrainingPrompt = sinhalaTrainingPrompt,
            safetyBlockNone = prefs.safetyBlockNone,
            responseLengthMode = prefs.responseLengthMode
        )
        val resumeToken = result.getOrElse { err ->
            val errMsg = err.message.orEmpty()
            val isFirebaseConfigError = errMsg.contains("app check", ignoreCase = true) ||
                errMsg.contains("google-services.json", ignoreCase = true)
            val isDirectKeyFailure = errMsg.contains("api key", ignoreCase = true) ||
                errMsg.contains("GEMINI_API_KEY", ignoreCase = true) ||
                errMsg.contains("403") ||
                errMsg.contains("401")
            val canFallbackToKeylessFirebase = !useFallback &&
                prefs.fallbackModel != prefs.primaryModel &&
                !isFirebaseConfigError &&
                (!isDirectKeyFailure || (prefs.primaryModel.requiresDirectApiKey && !prefs.fallbackModel.requiresDirectApiKey))
            if (canFallbackToKeylessFirebase) {
                return ensureConnected(useFallback = true, forceReconnect = forceReconnect)
            }
            _snapshot.update {
                it.copy(
                    connectionState = SessionConnectionState.ERROR,
                    statusNotice = errMsg.ifBlank { "Unable to connect live session." }
                )
            }
            throw err
        }

        val sessionId = existingId ?: sessionRepository.createSession(
            title = "Live Voice Session",
            modelId = targetModel.id,
            resumeToken = resumeToken
        )

        if (existingId != null) {
            sessionRepository.updateModel(sessionId, targetModel.id)
        }

        observeSessionMessages(sessionId)

        _snapshot.update {
            it.copy(
                activeSessionId = sessionId,
                connectionState = SessionConnectionState.CONNECTED,
                activeModel = targetModel,
                activePersona = prefs.companionPersona,
                activeLanguage = prefs.spokenLanguage,
                isUsingFallback = useFallback,
                resumeToken = resumeToken,
                reconnectAttempts = 0,
                statusNotice = if (useFallback) {
                    "Connected to fallback ${targetModel.id}"
                } else {
                    null
                }
            )
        }
        startCompanionLifeLoop()
        return sessionId
    }

    private fun observeSessionMessages(sessionId: Long) {
        messageObserverJob?.cancel()
        messageObserverJob = scope.launch {
            sessionRepository.observeMessages(sessionId).collect { list ->
                val latestAssistant = list.lastOrNull { it.role == MessageRole.ASSISTANT }?.content.orEmpty()
                _snapshot.update {
                    it.copy(
                        messages = list,
                        lastAssistantReply = latestAssistant.ifBlank { it.lastAssistantReply }
                    )
                }
            }
        }
    }

    fun startSession() {
        scope.launch {
            runCatching { ensureConnected(useFallback = false) }
        }
    }

    fun sendPrompt(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return

        markUserEngaged()

        // 0. Explicit Stop Task interception
        if (isStopTaskCommand(prompt)) {
            stopActionTask(announce = true)
            stopAutoRead(announce = false)
            interruptCurrentTurn(recordInterruption = true)
            return
        }

        // 1. Instant Stop command interception
        if (isStopCommand(prompt)) {
            stopAutoRead(announce = true)
            interruptCurrentTurn(recordInterruption = true)
            return
        }

        scope.launch {
            try {
                // 2. Detect natural mood & persona switch BEFORE Read-All / capture so voice locks immediately!
                inferMoodFromUserText(prompt)
                val previousPersona = _snapshot.value.activePersona
                val switchedPersona = detectAndApplyPersonaSwitch(prompt)

                // 3. Autonomous Read-All loop if user asked to read comments/thread
                if (isReadAllCommand(prompt)) {
                    if (switchedPersona != null && switchedPersona != previousPersona && aiRepository.isConnected) {
                        ensureConnected(useFallback = _snapshot.value.isUsingFallback, forceReconnect = true)
                    }
                    startAutoRead()
                    return@launch
                }

                // 4. Direct single-gesture commands ("scroll down", "can you scroll up", "go back", "swipe left")
                val pureGestureLabel = handleDirectGestureCommand(prompt, silentIfNone = false)
                if (pureGestureLabel != null) {
                    _snapshot.update { it.copy(statusNotice = pureGestureLabel) }
                    return@launch
                }

                // 4b. Action Mode / Guided Task auto-launch when Action Mode is ON or user asks to be guided
                val isCurrentlyGuiding = _snapshot.value.actionGuide.status == ActionTaskStatus.GUIDING
                if (!isCurrentlyGuiding && (_settings.value.actionModeEnabled || isActionGuideRequest(prompt))) {
                    startActionTask(goal = prompt, sendKickoffTurn = true)
                    return@launch
                }

                // 5. Stop any ongoing Read-All loop when user sends a fresh question
                stopAutoRead(announce = false)

                // 6. Instant synchronous barge-in flush before starting the new turn
                interruptCurrentTurnSync(recordInterruption = true)

                // 7. Reconnect Live WebSocket cleanly if persona shifted mid-session so systemInstruction updates
                val shouldRefreshSocket = switchedPersona != null &&
                    switchedPersona != previousPersona &&
                    aiRepository.isConnected
                val sessionId = ensureConnected(
                    useFallback = _snapshot.value.isUsingFallback,
                    forceReconnect = shouldRefreshSocket
                )

                // 8. Compound gesture pre-action ("scroll down and read the top reply")
                val prefs = _settings.value
                val preActionOutcome = executeLeadingCompoundGestureIfAny(prompt, prefs)
                if (preActionOutcome is PreActionOutcome.AccessibilityMissing) {
                    val helpMsg = "Screen Control is off, so I can't scroll or swipe yet. Tap 'Enable Control' below (on Android 13+, first open App Info → ⋮ → Allow restricted settings)."
                    sessionRepository.appendMessage(
                        ChatMessage(
                            sessionId = sessionId,
                            role = MessageRole.USER,
                            content = prompt,
                            modelId = _snapshot.value.activeModel.id,
                            frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
                        )
                    )
                    sessionRepository.appendMessage(
                        ChatMessage(
                            sessionId = sessionId,
                            role = MessageRole.SYSTEM,
                            content = helpMsg,
                            modelId = _snapshot.value.activeModel.id,
                            frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
                        )
                    )
                    _snapshot.update {
                        it.copy(
                            isGenerating = false,
                            streamingDraft = "",
                            lastAssistantReply = helpMsg,
                            statusNotice = "Enable Screen Control (Accessibility) to scroll & snap."
                        )
                    }
                    return@launch
                }

                // 9. Capture one clean screenshot on demand (only when needed & battery-smart)
                var capturedFrame: CapturedFrame? = null
                var capturedNotice: String? = null
                var noSnapshotContextNote: String? = null

                if (prefs.captureMode == CaptureMode.ON_DEMAND && !prefs.privacyShieldActive) {
                    val outcome = captureBestSingleFrame(prefs)
                    when (outcome) {
                        is CaptureOutcome.Success -> {
                            capturedFrame = outcome.frame
                            recordFrameTelemetryOnly(outcome.frame, sessionId)
                            val actionTag = (preActionOutcome as? PreActionOutcome.Executed)?.actionLabel
                            capturedNotice = if (actionTag != null) {
                                "$actionTag & snapped fresh screen (${String.format("%.1f", outcome.frame.jpegBytes.size / 1024f)} KB)."
                            } else {
                                "Snapshot attached (${String.format("%.1f", outcome.frame.jpegBytes.size / 1024f)} KB) · battery saved."
                            }
                        }
                        is CaptureOutcome.Unavailable -> {
                            if (looksLikeScreenQuery(prompt)) {
                                val helpMsg = "Can't see or scroll your screen yet because 'ScreenPulse Screen Control' is off in Android Accessibility Settings. Tap 'Enable Control' below (on Android 13+, first open App Info → ⋮ → Allow restricted settings), or switch to Live Video + Share Screen."
                                sessionRepository.appendMessage(
                                    ChatMessage(
                                        sessionId = sessionId,
                                        role = MessageRole.USER,
                                        content = prompt,
                                        modelId = _snapshot.value.activeModel.id,
                                        frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
                                    )
                                )
                                sessionRepository.appendMessage(
                                    ChatMessage(
                                        sessionId = sessionId,
                                        role = MessageRole.SYSTEM,
                                        content = helpMsg,
                                        modelId = _snapshot.value.activeModel.id,
                                        frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
                                    )
                                )
                                _snapshot.update {
                                    it.copy(
                                        isGenerating = false,
                                        streamingDraft = "",
                                        lastAssistantReply = helpMsg,
                                        statusNotice = "Screen Control is off — enable it to snap screenshots & scroll."
                                    )
                                }
                                return@launch
                            } else {
                                noSnapshotContextNote = "[System context: Screen Control is currently OFF so no screenshot is attached. Respond warmly and directly to the user's conversation or emotional request.]"
                                capturedNotice = switchedPersona?.let { "${it.title} active — chatting without screen capture." }
                                    ?: "Chatting without screenshot (Screen Control is off)."
                            }
                        }
                        is CaptureOutcome.Failed -> {
                            if (looksLikeScreenQuery(prompt)) {
                                val errMsg = "Screenshot failed (${outcome.reason}). Please try again in a second."
                                sessionRepository.appendMessage(
                                    ChatMessage(
                                        sessionId = sessionId,
                                        role = MessageRole.SYSTEM,
                                        content = errMsg,
                                        modelId = _snapshot.value.activeModel.id,
                                        frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
                                    )
                                )
                                _snapshot.update {
                                    it.copy(
                                        isGenerating = false,
                                        streamingDraft = "",
                                        lastAssistantReply = errMsg,
                                        statusNotice = errMsg
                                    )
                                }
                                return@launch
                            } else {
                                noSnapshotContextNote = "[System context: Screenshot skipped temporarily. Respond naturally to the user's message.]"
                            }
                        }
                    }
                }

                if (switchedPersona != null && capturedNotice == null) {
                    capturedNotice = "${switchedPersona.title} active — expressive emotion on."
                }

                val frameCount = _snapshot.value.frameTelemetry.framesSent
                val isFirstUserMessage = _snapshot.value.messages.none { it.role == MessageRole.USER }

                sessionRepository.appendMessage(
                    ChatMessage(
                        sessionId = sessionId,
                        role = MessageRole.USER,
                        content = prompt,
                        modelId = _snapshot.value.activeModel.id,
                        frameCountAtTurn = frameCount
                    )
                )
                if (isFirstUserMessage) {
                    sessionRepository.updateTitle(sessionId, prompt)
                }

                _snapshot.update {
                    it.copy(
                        isGenerating = true,
                        streamingDraft = "",
                        statusNotice = capturedNotice
                    )
                }

                val recentContextHint = if (shouldRefreshSocket && _snapshot.value.messages.isNotEmpty()) {
                    val lastSnippet = _snapshot.value.messages.takeLast(2)
                        .joinToString(" | ") { "${it.role.name}: ${it.content.take(90)}" }
                    "[Recent chat context before persona shift: $lastSnippet] "
                } else {
                    ""
                }

                val anchorSummary = capturedFrame?.uiAnchors
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { com.example.service.ScreenGridAnnotator.formatAnchorsForPrompt(it) }
                    .orEmpty()

                val promptToModel = buildString {
                    if (recentContextHint.isNotEmpty()) {
                        append(recentContextHint)
                    }
                    val activePersona = _snapshot.value.activePersona
                    val prefsNow = _settings.value
                    val currentTurn = userTurnCounter++
                    val personaCue = LivePromptBuilder.buildPersonaTurnReminder(
                        persona = activePersona,
                        clingyFlirtyEnabled = prefsNow.clingyFlirtyEnabled,
                        companionName = prefsNow.companionName,
                        userNickname = prefsNow.userNickname,
                        turnIndex = currentTurn,
                        recentAssistantReplies = recentAssistantReplies.toList(),
                        responseLengthMode = prefsNow.responseLengthMode
                    )
                    if (personaCue.isNotEmpty()) {
                        append(personaCue)
                    }
                    val guide = _snapshot.value.actionGuide
                    if (guide.status == ActionTaskStatus.GUIDING) {
                        val liveSig = capturedFrame?.uiAnchors?.let { LivePromptBuilder.buildScreenSignature(it) }.orEmpty()
                            .ifBlank { guide.lastScreenSignature }
                        val sigChanged = liveSig.isNotBlank() && guide.lastScreenSignature.isNotBlank() && liveSig != guide.lastScreenSignature
                        val ledger = LivePromptBuilder.buildActionGuideMemoryPrompt(
                            goal = guide.goal,
                            stepCount = guide.stepCount,
                            history = guide.history,
                            screenChanged = if (capturedFrame != null && guide.lastScreenSignature.isNotBlank()) sigChanged else null,
                            consecutiveSameScreenChecks = if (sigChanged) 0 else guide.consecutiveSameScreenChecks,
                            isRevisitedScreen = sigChanged && liveSig in guide.visitedScreenSignatures.dropLast(1),
                            currentScreenSignature = liveSig,
                            companionName = prefsNow.companionName,
                            userNickname = prefsNow.userNickname,
                            clingyFlirtyEnabled = prefsNow.clingyFlirtyEnabled
                        )
                        append(ledger).append(' ')
                        append("Call show_screen_pointer with matching anchor_text and bounds on the NEXT uncompleted target element and answer warmly in character. ")
                        lastActionNudgeAtMs = System.currentTimeMillis()
                    }
                    if (switchedPersona != null) {
                        append("[Persona Active: You are now ${switchedPersona.title} (${switchedPersona.subtitle}). Express genuine emotion vocally — soft giggles, breaths, warmth, or empathy — naturally.] ")
                    }
                    if (preActionOutcome is PreActionOutcome.Executed) {
                        append("[App already executed '${preActionOutcome.actionLabel}' for the user. This screenshot shows the NEW screen AFTER that gesture.] ")
                    }
                    if (noSnapshotContextNote != null) {
                        append(noSnapshotContextNote).append(' ')
                    }
                    if (anchorSummary.isNotEmpty()) {
                        append('\n').append(anchorSummary).append('\n')
                    }
                    append(prompt)
                }

                if (capturedFrame != null) {
                    aiRepository.sendSnapshotAndTextTurn(capturedFrame.jpegBytes, promptToModel)
                } else {
                    aiRepository.sendTextTurn(promptToModel)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errText = e.message?.takeIf { it.isNotBlank() } ?: "Live turn failed."
                _snapshot.update {
                    it.copy(
                        isGenerating = false,
                        streamingDraft = "",
                        connectionState = SessionConnectionState.ERROR,
                        lastAssistantReply = errText,
                        statusNotice = errText
                    )
                }
            }
        }
    }

    /**
     * Autonomous non-skipping Read & Scroll Loop (e.g., "read all comments on this Reddit post").
     * Hides our overlay before every capture, reads new visible comments, waits for speech to finish,
     * scrolls down with configurable overlap (~32%), and stops on Stop command or end-of-page detection.
     */
    fun startAutoRead() {
        val service = ScreenPulseAccessibilityService.instance
        if (service == null) {
            val helpMsg = "To auto-read and scroll comments, turn on 'ScreenPulse Screen Control' in Android Accessibility Settings (tap 'Enable Control' below; on Android 13+, first tap App Info → ⋮ → Allow restricted settings)."
            _snapshot.update {
                it.copy(
                    lastAssistantReply = helpMsg,
                    statusNotice = "Enable Screen Control (Accessibility) to auto-read & scroll."
                )
            }
            return
        }
        if (_settings.value.privacyShieldActive) {
            _snapshot.update {
                it.copy(
                    lastAssistantReply = "Privacy Shield is currently active. Turn off Privacy Shield before starting Read All.",
                    statusNotice = "Turn off Privacy Shield before starting Read All."
                )
            }
            return
        }

        stopAutoRead(announce = false)
        autoReadJob = scope.launch {
            var previousFrame: CapturedFrame? = null
            var lastSnippet = ""
            var page = 0
            val maxPages = 40

            try {
                val sessionId = ensureConnected(useFallback = _snapshot.value.isUsingFallback)
                _snapshot.update {
                    it.copy(
                        isAutoReading = true,
                        autoReadPageIndex = 1,
                        autoReadStatus = "Starting Read All…",
                        statusNotice = "Read All active — say or tap Stop anytime."
                    )
                }

                sessionRepository.appendMessage(
                    ChatMessage(
                        sessionId = sessionId,
                        role = MessageRole.USER,
                        content = "Read all comments (auto-scroll without skipping)",
                        modelId = _snapshot.value.activeModel.id,
                        frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
                    )
                )

                while (page < maxPages) {
                    page++
                    val prefs = _settings.value
                    _snapshot.update {
                        it.copy(
                            isAutoReading = true,
                            autoReadPageIndex = page,
                            autoReadStatus = "Snapping page #$page (overlay hidden)…"
                        )
                    }

                    val frame = when (val outcome = captureBestSingleFrame(prefs)) {
                        is CaptureOutcome.Success -> outcome.frame
                        is CaptureOutcome.Failed -> {
                            _snapshot.update {
                                it.copy(
                                    lastAssistantReply = "Couldn't capture page #$page: ${outcome.reason}",
                                    statusNotice = "Screenshot error on page #$page: ${outcome.reason}"
                                )
                            }
                            null
                        }
                        is CaptureOutcome.Unavailable -> {
                            _snapshot.update {
                                it.copy(
                                    lastAssistantReply = "Screen Control disconnected during Read All.",
                                    statusNotice = "Screen Control disconnected. Stopped Read All."
                                )
                            }
                            null
                        }
                    } ?: break

                    if (previousFrame != null) {
                        val diff = frame.meanLuminanceDiff(previousFrame)
                        if (diff < BOTTOM_DIFF_THRESHOLD) {
                            _snapshot.update {
                                it.copy(
                                    isAutoReading = false,
                                    autoReadStatus = "",
                                    statusNotice = "Reached the end of the page after ${page - 1} screen(s)."
                                )
                            }
                            break
                        }
                    }
                    previousFrame = frame

                    recordFrameTelemetryOnly(frame, sessionId)

                    val personaFlavor = LivePromptBuilder.buildPersonaTurnReminder(
                        persona = prefs.companionPersona,
                        isReadingContent = true,
                        clingyFlirtyEnabled = prefs.clingyFlirtyEnabled,
                        companionName = prefs.companionName,
                        userNickname = prefs.userNickname
                    )

                    val prompt = if (page == 1) {
                        "${personaFlavor}Read aloud ALL visible paragraphs, article text, or comments on this screenshot carefully in order, without skipping any real lines. Do NOT call scroll_screen or start_read_all during this turn because the app scrolls automatically after you finish. Skip UI chrome and ads. If you clearly see the end of the entire article or thread with no more content below, end with $END_MARKER."
                    } else {
                        "${personaFlavor}I scrolled down with ~${prefs.scrollOverlapPercent}% overlap so nothing is skipped. Read ONLY the NEW paragraphs or comments below where you stopped last time. Do NOT repeat lines already read (last read snippet: \"${lastSnippet.takeLast(140)}\"). Do NOT call scroll_screen during this turn. Skip UI buttons and ads. If the end is reached, end with $END_MARKER."
                    }

                    _snapshot.update {
                        it.copy(
                            isGenerating = true,
                            streamingDraft = "",
                            autoReadStatus = "Reading page #$page…"
                        )
                    }

                    val turnDeferred = CompletableDeferred<String>()
                    pendingTurnComplete = turnDeferred
                    aiRepository.sendSnapshotAndTextTurn(frame.jpegBytes, prompt)

                    val reply = withTimeoutOrNull(95_000L) {
                        turnDeferred.await()
                    }.orEmpty()
                    pendingTurnComplete = null

                    var waitMs = 0L
                    while ((_snapshot.value.isSpeaking || _snapshot.value.isGenerating) && waitMs < 95_000L) {
                        delay(150L)
                        waitMs += 150L
                    }
                    // Brief settle buffer so the final spoken word finishes before scrolling.
                    delay(220L)

                    if (reply.contains(END_MARKER)) {
                        _snapshot.update {
                            it.copy(
                                isAutoReading = false,
                                autoReadStatus = "",
                                statusNotice = "Finished reading all comments ($page page(s))."
                            )
                        }
                        break
                    }

                    val cleaned = reply.replace(END_MARKER, "").trim()
                    if (cleaned.isNotBlank()) {
                        lastSnippet = cleaned.takeLast(160)
                    }

                    val overlap = _settings.value.scrollOverlapPercent
                    _snapshot.update {
                        it.copy(autoReadStatus = "Scrolling down (${overlap}% overlap)…")
                    }
                    val scrolled = service.scrollDown(overlapPercent = overlap)
                    if (!scrolled) {
                        _snapshot.update {
                            it.copy(statusNotice = "Scroll gesture was cancelled or blocked. Stopped Read All.")
                        }
                        break
                    }
                    delay(880L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snapshot.update {
                    it.copy(
                        isGenerating = false,
                        statusNotice = e.message ?: "Read All interrupted."
                    )
                }
            } finally {
                pendingTurnComplete = null
                _snapshot.update {
                    it.copy(
                        isAutoReading = false,
                        autoReadStatus = ""
                    )
                }
            }
        }
    }

    fun stopAutoRead(announce: Boolean = true) {
        val wasReading = autoReadJob?.isActive == true || _snapshot.value.isAutoReading
        autoReadJob?.cancel()
        autoReadJob = null
        pendingTurnComplete?.cancel()
        pendingTurnComplete = null
        if (wasReading) {
            voiceEngine.stop()
            scope.launch { aiRepository.interrupt() }
            _snapshot.update {
                it.copy(
                    isAutoReading = false,
                    autoReadStatus = "",
                    isGenerating = false,
                    statusNotice = if (announce) "Stopped reading." else it.statusNotice
                )
            }
        }
    }

    // --- Autonomous Action Guide Loop (5s screen inspection + 10s voice guidance + Magic Pointer) ---

    fun setActionModeEnabled(enabled: Boolean) {
        scope.launch {
            preferencesManager.setActionModeEnabled(enabled)
            if (!enabled && _snapshot.value.actionGuide.status == ActionTaskStatus.GUIDING) {
                stopActionTask(announce = true)
            } else {
                _snapshot.update { snap ->
                    snap.copy(
                        actionGuide = snap.actionGuide.copy(isActionModeEnabled = enabled),
                        statusNotice = if (enabled) {
                            "Action Mode ON — AI stays locked onto guided tasks until finished."
                        } else {
                            "Action Mode OFF."
                        }
                    )
                }
            }
        }
    }

    fun setActionCheckIntervalSec(seconds: Int) {
        scope.launch { preferencesManager.setActionCheckIntervalSec(seconds) }
    }

    fun setActionNudgeIntervalSec(seconds: Int) {
        scope.launch { preferencesManager.setActionNudgeIntervalSec(seconds) }
    }

    fun toggleMagicPointerPreview() {
        val currentlyPreviewing = _snapshot.value.actionGuide.isPreviewActive
        previewPointerJob?.cancel()
        if (currentlyPreviewing) {
            _snapshot.update { snap ->
                snap.copy(
                    actionGuide = snap.actionGuide.copy(
                        activePointer = null,
                        isPreviewActive = false
                    )
                )
            }
            return
        }
        val previewTarget = ScreenPointerTarget(
            xPercent = 50f,
            yPercent = 52f,
            radiusPercent = 10f,
            leftPercent = 24f,
            topPercent = 47f,
            rightPercent = 76f,
            bottomPercent = 57f,
            anchorText = "Notifications",
            snappedToBounds = true,
            shape = PointerShape.BOX,
            label = "Tap Here · Spotlight",
            stepInstruction = "120Hz spotlight, laser tether & stardust preview",
            stepNumber = 1
        )
        _snapshot.update { snap ->
            snap.copy(
                actionGuide = snap.actionGuide.copy(
                    activePointer = previewTarget,
                    isPreviewActive = true
                ),
                statusNotice = "Magic Pointer preview active on screen."
            )
        }
        previewPointerJob = scope.launch {
            delay(6500L)
            _snapshot.update { snap ->
                if (snap.actionGuide.isPreviewActive) {
                    snap.copy(
                        actionGuide = snap.actionGuide.copy(
                            activePointer = null,
                            isPreviewActive = false
                        )
                    )
                } else {
                    snap
                }
            }
        }
    }

    fun clearPointer() {
        previewPointerJob?.cancel()
        _snapshot.update { snap ->
            snap.copy(
                actionGuide = snap.actionGuide.copy(
                    activePointer = null,
                    isPreviewActive = false
                )
            )
        }
    }

    fun startActionTask(goal: String, sendKickoffTurn: Boolean = true) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isEmpty()) return

        stopAutoRead(announce = false)
        previewPointerJob?.cancel()
        actionGuideJob?.cancel()
        lastActionCheckedFrame = null

        val now = System.currentTimeMillis()
        lastActionCheckAtMs = now
        lastActionNudgeAtMs = now

        actionGuideJob = scope.launch {
            try {
                preferencesManager.setActionModeEnabled(true)
                val prefs = _settings.value
                val checkIntervalSec = prefs.actionCheckIntervalSec
                val nudgeIntervalSec = prefs.actionNudgeIntervalSec

                _snapshot.update { snap ->
                    snap.copy(
                        actionGuide = ActionGuideState(
                            isActionModeEnabled = true,
                            status = ActionTaskStatus.GUIDING,
                            goal = cleanGoal,
                            currentInstruction = "Inspecting your screen to begin…",
                            activePointer = null,
                            stepCount = 0,
                            checkIntervalSec = checkIntervalSec,
                            nudgeIntervalSec = nudgeIntervalSec,
                            secondsUntilNextCheck = checkIntervalSec,
                            secondsUntilNextNudge = nudgeIntervalSec,
                            screenChecksCount = 0,
                            screenChangesCount = 0,
                            voiceNudgesCount = 0,
                            isPreviewActive = false,
                            history = emptyList(),
                            lastScreenSignature = "",
                            consecutiveSameScreenChecks = 0,
                            lastCompletedTaskSummary = snap.actionGuide.lastCompletedTaskSummary,
                            visitedScreenSignatures = emptyList()
                        ),
                        statusNotice = "Action Task locked: $cleanGoal"
                    )
                }

                val sessionId = ensureConnected(useFallback = _snapshot.value.isUsingFallback)

                if (sendKickoffTurn) {
                    sessionRepository.appendMessage(
                        ChatMessage(
                            sessionId = sessionId,
                            role = MessageRole.USER,
                            content = "[Action Task] $cleanGoal",
                            modelId = _snapshot.value.activeModel.id,
                            frameCountAtTurn = _snapshot.value.frameTelemetry.framesSent
                        )
                    )
                    sessionRepository.updateTitle(sessionId, cleanGoal)

                    val kickoffFrame = when (val outcome = captureBestSingleFrame(prefs)) {
                        is CaptureOutcome.Success -> {
                            lastActionCheckedFrame = outcome.frame
                            recordFrameTelemetryOnly(outcome.frame, sessionId)
                            outcome.frame
                        }
                        else -> null
                    }

                    lastActionCheckAtMs = System.currentTimeMillis()
                    lastActionNudgeAtMs = lastActionCheckAtMs

                    val langCue = when (prefs.spokenLanguage) {
                        SpokenLanguage.SINHALA -> "Speak in natural colloquial Sri Lankan Sinhala (කතා කරන සිංහල) keeping Android UI names in English. "
                        SpokenLanguage.BILINGUAL -> "Respond in the user's language (warm spoken Sinhala if asked in Sinhala/Singlish, or English). "
                        SpokenLanguage.ENGLISH -> ""
                    }
                    val personaCue = LivePromptBuilder.buildPersonaTurnReminder(
                        persona = prefs.companionPersona,
                        isActionStep = true,
                        clingyFlirtyEnabled = prefs.clingyFlirtyEnabled,
                        companionName = prefs.companionName,
                        userNickname = prefs.userNickname
                    )
                    val anchorsText = kickoffFrame?.uiAnchors
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { com.example.service.ScreenGridAnnotator.formatAnchorsForPrompt(it) }
                        .orEmpty()
                    val kickoffSig = kickoffFrame?.uiAnchors?.let { LivePromptBuilder.buildScreenSignature(it) }.orEmpty()
                    if (kickoffSig.isNotBlank()) {
                        _snapshot.update { s ->
                            s.copy(
                                actionGuide = s.actionGuide.copy(
                                    lastScreenSignature = kickoffSig,
                                    visitedScreenSignatures = listOf(kickoffSig)
                                )
                            )
                        }
                    }
                    val kickoffLedger = LivePromptBuilder.buildActionGuideMemoryPrompt(
                        goal = cleanGoal,
                        stepCount = 0,
                        history = emptyList(),
                        screenChanged = null,
                        consecutiveSameScreenChecks = 0,
                        currentScreenSignature = kickoffSig,
                        companionName = prefs.companionName,
                        userNickname = prefs.userNickname,
                        clingyFlirtyEnabled = prefs.clingyFlirtyEnabled
                    )
                    val kickoffPrompt = buildString {
                        append("[ACTION GUIDE - TASK STARTED] ")
                        append(personaCue)
                        append(kickoffLedger).append('\n')
                        append(langCue)
                        append("You MUST stay locked on this task and guide the user step-by-step until it is visibly finished on screen. ")
                        if (kickoffFrame == null) {
                            append("Note: No screenshot is available yet (Screen Control / Share Screen may be off). Tell the user kindly in 1 sentence to turn on Screen Control or Share Screen, and explain Step 1.")
                        } else {
                            if (anchorsText.isNotEmpty()) {
                                append('\n').append(anchorsText).append('\n')
                            }
                            append("Inspect the attached screenshot + [UI_ANCHORS] carefully. Call show_screen_pointer with matching anchor_text and bounds (x1_percent..y2_percent, x_percent, y_percent), a short label, and instruction on the VERY FIRST element they should press, and speak 1–2 warm, playful sentences.")
                        }
                    }

                    _snapshot.update { it.copy(isGenerating = true, streamingDraft = "") }
                    if (kickoffFrame != null) {
                        aiRepository.sendSnapshotAndTextTurn(kickoffFrame.jpegBytes, kickoffPrompt)
                    } else {
                        aiRepository.sendTextTurn(kickoffPrompt)
                    }
                }

                // Persistent 1s ticker checking screen every 5s and nudging by voice every 10s
                while (_snapshot.value.actionGuide.status == ActionTaskStatus.GUIDING) {
                    delay(1000L)
                    val currentSnap = _snapshot.value
                    if (currentSnap.actionGuide.status != ActionTaskStatus.GUIDING) break

                    val currentPrefs = _settings.value
                    val checkMs = currentPrefs.actionCheckIntervalSec * 1000L
                    val nudgeMs = currentPrefs.actionNudgeIntervalSec * 1000L
                    val tickNow = System.currentTimeMillis()

                    val elapsedCheck = (tickNow - lastActionCheckAtMs).coerceAtLeast(0L)
                    val elapsedNudge = (tickNow - lastActionNudgeAtMs).coerceAtLeast(0L)

                    val secToCheck = (((checkMs - elapsedCheck) + 999L) / 1000L).toInt().coerceAtLeast(0)
                    val secToNudge = (((nudgeMs - elapsedNudge) + 999L) / 1000L).toInt().coerceAtLeast(0)

                    _snapshot.update { s ->
                        s.copy(
                            actionGuide = s.actionGuide.copy(
                                checkIntervalSec = currentPrefs.actionCheckIntervalSec,
                                nudgeIntervalSec = currentPrefs.actionNudgeIntervalSec,
                                secondsUntilNextCheck = secToCheck,
                                secondsUntilNextNudge = secToNudge
                            )
                        )
                    }

                    if (currentPrefs.privacyShieldActive) continue

                    // 5-second screen inspection check
                    if (elapsedCheck >= checkMs) {
                        if (currentSnap.isGenerating) {
                            continue
                        }
                        lastActionCheckAtMs = System.currentTimeMillis()

                        val outcome = captureBestSingleFrame(currentPrefs)
                        if (outcome is CaptureOutcome.Success) {
                            val newFrame = outcome.frame
                            val prevFrame = lastActionCheckedFrame
                            val diff = prevFrame?.meanLuminanceDiff(newFrame) ?: 255f
                            val prevSig = _snapshot.value.actionGuide.lastScreenSignature
                            val newSig = LivePromptBuilder.buildScreenSignature(newFrame.uiAnchors)
                            val anchorSigChanged = prevSig.isNotBlank() && newSig.isNotBlank() && newSig != prevSig
                            val screenChanged = prevFrame == null || diff >= ACTION_SCREEN_CHANGE_THRESHOLD || anchorSigChanged

                            if (!screenChanged) {
                                _snapshot.update { s ->
                                    s.copy(
                                        actionGuide = s.actionGuide.copy(
                                            screenChecksCount = s.actionGuide.screenChecksCount + 1,
                                            consecutiveSameScreenChecks = s.actionGuide.consecutiveSameScreenChecks + 1
                                        )
                                    )
                                }
                            } else {
                                lastActionCheckedFrame = newFrame
                                lastActionNudgeAtMs = System.currentTimeMillis()
                                recordFrameTelemetryOnly(newFrame, sessionId)

                                val prevVisited = _snapshot.value.actionGuide.visitedScreenSignatures
                                val isRevisited = newSig.isNotBlank() && newSig in prevVisited.dropLast(1)

                                _snapshot.update { s ->
                                    val guide = s.actionGuide
                                    val advancedHistory = guide.history.mapIndexed { idx, step ->
                                        if (idx == guide.history.lastIndex && !step.completed) {
                                            step.copy(completed = true, outcomeNote = "Screen advanced")
                                        } else {
                                            step
                                        }
                                    }
                                    val updatedVisited = if (newSig.isNotBlank() && guide.visitedScreenSignatures.lastOrNull() != newSig) {
                                        (guide.visitedScreenSignatures + newSig).takeLast(12)
                                    } else {
                                        guide.visitedScreenSignatures
                                    }
                                    s.copy(
                                        isGenerating = true,
                                        streamingDraft = "",
                                        actionGuide = guide.copy(
                                            screenChecksCount = guide.screenChecksCount + 1,
                                            screenChangesCount = guide.screenChangesCount + 1,
                                            secondsUntilNextCheck = currentPrefs.actionCheckIntervalSec,
                                            secondsUntilNextNudge = currentPrefs.actionNudgeIntervalSec,
                                            history = advancedHistory,
                                            lastScreenSignature = newSig.ifBlank { guide.lastScreenSignature },
                                            consecutiveSameScreenChecks = 0,
                                            visitedScreenSignatures = updatedVisited
                                        )
                                    )
                                }

                                val updatedGuide = _snapshot.value.actionGuide
                                val updateAnchors = newFrame.uiAnchors
                                    .takeIf { it.isNotEmpty() }
                                    ?.let { "\n${com.example.service.ScreenGridAnnotator.formatAnchorsForPrompt(it)}\n" }
                                    .orEmpty()
                                val personaCue = LivePromptBuilder.buildPersonaTurnReminder(
                                    persona = currentPrefs.companionPersona,
                                    isActionStep = true,
                                    clingyFlirtyEnabled = currentPrefs.clingyFlirtyEnabled,
                                    companionName = currentPrefs.companionName,
                                    userNickname = currentPrefs.userNickname
                                )
                                val ledger = LivePromptBuilder.buildActionGuideMemoryPrompt(
                                    goal = cleanGoal,
                                    stepCount = updatedGuide.stepCount,
                                    history = updatedGuide.history,
                                    screenChanged = true,
                                    consecutiveSameScreenChecks = 0,
                                    isRevisitedScreen = isRevisited,
                                    currentScreenSignature = newSig,
                                    companionName = currentPrefs.companionName,
                                    userNickname = currentPrefs.userNickname,
                                    clingyFlirtyEnabled = currentPrefs.clingyFlirtyEnabled
                                )
                                val updatePrompt = "[ACTION GUIDE - 5s SCREEN UPDATED] ${personaCue}\n$ledger$updateAnchors" +
                                    "Look closely at this new screenshot: if \"$cleanGoal\" is now completely achieved on screen, call complete_action_task and clear_screen_pointer and celebrate warmly. " +
                                    "Otherwise, DO NOT repeat any ✓ DONE step — call show_screen_pointer with matching anchor_text and bounds on the NEXT brand-new element to press and tell the user in 1-2 short natural spoken sentences what to do next."

                                aiRepository.sendSnapshotAndTextTurn(newFrame.jpegBytes, updatePrompt)
                                continue
                            }
                        }
                    }

                    // 10-second voice guidance nudge if screen hasn't changed yet
                    val latestSnap = _snapshot.value
                    val latestElapsedNudge = (System.currentTimeMillis() - lastActionNudgeAtMs).coerceAtLeast(0L)
                    if (latestElapsedNudge >= nudgeMs && !latestSnap.isGenerating && !latestSnap.isSpeaking) {
                        lastActionNudgeAtMs = System.currentTimeMillis()
                        val outcome = captureBestSingleFrame(currentPrefs)
                        val frame = (outcome as? CaptureOutcome.Success)?.frame ?: lastActionCheckedFrame
                        val nextNudgeNum = latestSnap.actionGuide.voiceNudgesCount + 1

                        if (frame != null) {
                            recordFrameTelemetryOnly(frame, sessionId)
                            lastActionCheckedFrame = frame
                        }

                        _snapshot.update { s ->
                            s.copy(
                                isGenerating = true,
                                streamingDraft = "",
                                actionGuide = s.actionGuide.copy(
                                    voiceNudgesCount = nextNudgeNum,
                                    secondsUntilNextNudge = currentPrefs.actionNudgeIntervalSec
                                )
                            )
                        }

                        val guideNow = _snapshot.value.actionGuide
                        val nudgeSig = frame?.uiAnchors?.let { LivePromptBuilder.buildScreenSignature(it) }.orEmpty()
                            .ifBlank { guideNow.lastScreenSignature }
                        val nudgeAnchors = frame?.uiAnchors
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { "\n${com.example.service.ScreenGridAnnotator.formatAnchorsForPrompt(it)}\n" }
                            .orEmpty()
                        val personaCue = LivePromptBuilder.buildPersonaTurnReminder(
                            persona = currentPrefs.companionPersona,
                            isActionStep = true,
                            clingyFlirtyEnabled = currentPrefs.clingyFlirtyEnabled,
                            companionName = currentPrefs.companionName,
                            userNickname = currentPrefs.userNickname
                        )
                        val nudgeLedger = LivePromptBuilder.buildActionGuideMemoryPrompt(
                            goal = cleanGoal,
                            stepCount = guideNow.stepCount,
                            history = guideNow.history,
                            screenChanged = false,
                            consecutiveSameScreenChecks = guideNow.consecutiveSameScreenChecks.coerceAtLeast(nextNudgeNum),
                            currentScreenSignature = nudgeSig,
                            companionName = currentPrefs.companionName,
                            userNickname = currentPrefs.userNickname,
                            clingyFlirtyEnabled = currentPrefs.clingyFlirtyEnabled
                        )
                        val nudgePrompt = "[ACTION GUIDE - 10s VOICE REMINDER #$nextNudgeNum] ${personaCue}\n$nudgeLedger$nudgeAnchors" +
                            "Check the current screenshot: if the goal is already visibly done, call complete_action_task. " +
                            "Otherwise, DO NOT repeat the exact same sentence — playfully guide them from a fresh angle in 1-2 natural spoken sentences (suggest scrolling, Back, or a different visible anchor if stuck), and call show_screen_pointer with matching anchor_text to keep or refine the spotlight marker."

                        if (frame != null) {
                            aiRepository.sendSnapshotAndTextTurn(frame.jpegBytes, nudgePrompt)
                        } else {
                            aiRepository.sendTextTurn(nudgePrompt)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snapshot.update { s ->
                    s.copy(
                        isGenerating = false,
                        statusNotice = e.message ?: "Action Guide encountered an error.",
                        actionGuide = s.actionGuide.copy(
                            status = ActionTaskStatus.IDLE,
                            activePointer = null
                        )
                    )
                }
            }
        }
    }

    private fun completeActionTask(summary: String) {
        actionGuideJob?.cancel()
        actionGuideJob = null
        previewPointerJob?.cancel()
        lastActionCheckedFrame = null
        val completedGoal = _snapshot.value.actionGuide.goal.trim()
        val taskMemo = if (completedGoal.isNotBlank()) "$completedGoal — $summary" else summary
        _snapshot.update { snap ->
            val updatedHistory = snap.actionGuide.history.map { item ->
                if (!item.completed) item.copy(completed = true, outcomeNote = item.outcomeNote.ifBlank { "Completed" }) else item
            }
            snap.copy(
                actionGuide = snap.actionGuide.copy(
                    status = ActionTaskStatus.COMPLETED,
                    currentInstruction = summary,
                    activePointer = null,
                    isPreviewActive = false,
                    history = updatedHistory,
                    consecutiveSameScreenChecks = 0,
                    lastCompletedTaskSummary = taskMemo
                ),
                statusNotice = "Completed: $summary"
            )
        }
        if (completedGoal.isNotBlank()) {
            scope.launch {
                runCatching {
                    sessionRepository.saveCompanionMemory(
                        CompanionMemoryCategory.USER_FACT,
                        "Completed guided phone task together: $taskMemo",
                        3
                    )
                }
            }
        }
    }

    fun stopActionTask(announce: Boolean = true) {
        val wasGuiding = actionGuideJob?.isActive == true ||
            _snapshot.value.actionGuide.status == ActionTaskStatus.GUIDING ||
            _snapshot.value.actionGuide.activePointer != null
        actionGuideJob?.cancel()
        actionGuideJob = null
        previewPointerJob?.cancel()
        lastActionCheckedFrame = null
        if (wasGuiding) {
            voiceEngine.stop()
            scope.launch { aiRepository.interrupt() }
            _snapshot.update { snap ->
                snap.copy(
                    isGenerating = false,
                    actionGuide = snap.actionGuide.copy(
                        status = ActionTaskStatus.IDLE,
                        activePointer = null,
                        isPreviewActive = false
                    ),
                    statusNotice = if (announce) "Action task stopped." else snap.statusNotice
                )
            }
        }
    }

    fun performManualGesture(command: String) {
        scope.launch {
            val result = handleDirectGestureCommand(command, silentIfNone = true)
            if (result != null) {
                _snapshot.update { it.copy(statusNotice = result) }
            }
        }
    }

    private sealed interface CaptureOutcome {
        data class Success(val frame: CapturedFrame) : CaptureOutcome
        data class Failed(val reason: String) : CaptureOutcome
        data object Unavailable : CaptureOutcome
    }

    private sealed interface PreActionOutcome {
        data object None : PreActionOutcome
        data object AccessibilityMissing : PreActionOutcome
        data class Executed(val actionLabel: String) : PreActionOutcome
    }

    private suspend fun executeLeadingCompoundGestureIfAny(
        prompt: String,
        prefs: AppSettings
    ): PreActionOutcome {
        val lower = prompt.trim().lowercase()
        val hasConnector = " and " in lower || " then " in lower || ", " in lower
        if (!hasConnector) return PreActionOutcome.None

        val head = lower.substringBefore(" and ").substringBefore(" then ").substringBefore(", ").trim()
        val overlap = prefs.scrollOverlapPercent

        val action: Pair<String, suspend (ScreenPulseAccessibilityService) -> Boolean>? = when {
            "scroll down" in head || "page down" in head ->
                "Scrolled down" to { s -> s.scrollDown(overlap) }
            "scroll up" in head || "page up" in head ->
                "Scrolled up" to { s -> s.scrollUp(overlap) }
            "swipe left" in head || "next photo" in head || "next slide" in head ->
                "Swiped left" to { s -> s.swipeLeft() }
            "swipe right" in head || "previous photo" in head ->
                "Swiped right" to { s -> s.swipeRight() }
            "go back" in head || head == "back" || "press back" in head ->
                "Pressed Back" to { s -> s.performBack() }
            else -> null
        }

        if (action == null) return PreActionOutcome.None
        val service = ScreenPulseAccessibilityService.instance ?: return PreActionOutcome.AccessibilityMissing
        val ok = action.second(service)
        if (!ok) return PreActionOutcome.None
        delay(720L)
        return PreActionOutcome.Executed(action.first)
    }

    private suspend fun captureBestSingleFrame(prefs: AppSettings): CaptureOutcome {
        val service = ScreenPulseAccessibilityService.instance
        if (service != null) {
            val result = service.captureCleanScreenshot(
                maxWidth = prefs.maxFrameWidth,
                jpegQuality = prefs.jpegQuality,
                hideOverlay = prefs.hideOverlayDuringCapture
            )
            if (result.isSuccess) {
                val frame = result.getOrNull()
                if (frame != null) return CaptureOutcome.Success(frame)
            }
            val fallbackFrame = ScreenControlBridge.latestMediaProjectionFrame
            if (fallbackFrame != null) {
                return CaptureOutcome.Success(fallbackFrame)
            }
            return CaptureOutcome.Failed(
                result.exceptionOrNull()?.message ?: "Unable to capture screen."
            )
        }
        val mpFrame = ScreenControlBridge.latestMediaProjectionFrame
        return if (mpFrame != null) CaptureOutcome.Success(mpFrame) else CaptureOutcome.Unavailable
    }

    private suspend fun recordFrameTelemetryOnly(frame: CapturedFrame, sessionId: Long) {
        val now = System.currentTimeMillis()
        val currentTelemetry = _snapshot.value.frameTelemetry
        val newFrameCount = currentTelemetry.framesSent + 1
        _snapshot.update {
            it.copy(
                frameTelemetry = currentTelemetry.copy(
                    framesSent = newFrameCount,
                    lastFrameBytes = frame.jpegBytes.size,
                    lastFrameWidth = frame.width,
                    lastFrameHeight = frame.height,
                    lastFrameTimestampMs = now,
                    totalBytesSent = currentTelemetry.totalBytesSent + frame.jpegBytes.size
                )
            )
        }
        sessionRepository.updateFrameCount(sessionId, newFrameCount)
    }

    private suspend fun handleDirectGestureCommand(
        raw: String,
        silentIfNone: Boolean
    ): String? {
        val lower = raw.trim().lowercase()
            .removePrefix("please ")
            .removePrefix("can you ")
            .removePrefix("could you ")
            .trim()
            .trimEnd('.', '!', '?')
        val service = ScreenPulseAccessibilityService.instance
        val overlap = _settings.value.scrollOverlapPercent

        val isExactSingleGesture = lower in setOf(
            "scroll", "scroll down", "scroll down a bit", "scroll down a little", "next page", "page down",
            "scroll up", "scroll up a bit", "scroll up a little", "go up", "previous page", "page up",
            "swipe left", "next tab", "next photo", "next slide",
            "swipe right", "previous tab", "previous photo",
            "go back", "back", "press back"
        )
        if (!isExactSingleGesture) return null
        if (service == null) {
            val helpMsg = "Screen Control is off, so I can't scroll yet. Tap 'Enable Control' below (on Android 13+, first open App Info → ⋮ → Allow restricted settings)."
            if (!silentIfNone) {
                _snapshot.update { it.copy(lastAssistantReply = helpMsg) }
            }
            return if (silentIfNone) null else "Enable Screen Control (Accessibility) to scroll/swipe."
        }

        return when (lower) {
            "scroll", "scroll down", "scroll down a bit", "scroll down a little", "next page", "page down" -> {
                if (service.scrollDown(overlap)) "Scrolled down ($overlap% overlap)." else "Scroll down failed."
            }
            "scroll up", "scroll up a bit", "scroll up a little", "go up", "previous page", "page up" -> {
                if (service.scrollUp(overlap)) "Scrolled up ($overlap% overlap)." else "Scroll up failed."
            }
            "swipe left", "next tab", "next photo", "next slide" -> {
                if (service.swipeLeft()) "Swiped left." else "Swipe left failed."
            }
            "swipe right", "previous tab", "previous photo" -> {
                if (service.swipeRight()) "Swiped right." else "Swipe right failed."
            }
            "go back", "back", "press back" -> {
                if (service.performBack()) "Pressed Back." else "Back action failed."
            }
            else -> null
        }
    }

    private fun isStopTaskCommand(text: String): Boolean {
        val lower = text.trim().lowercase().trimEnd('.', '!', '?')
        return lower in setOf(
            "stop task", "stop guiding", "cancel task", "end task",
            "stop action", "stop guide", "i'm done", "im done", "task done"
        )
    }

    private fun isActionGuideRequest(text: String): Boolean {
        val lower = text.trim().lowercase()
        if (isStopCommand(lower) || isStopTaskCommand(lower)) return false
        return listOf(
            "guide me",
            "walk me through",
            "step by step",
            "step-by-step",
            "show me where to press",
            "show me where to tap",
            "help me turn off",
            "help me turn on",
            "help me disable",
            "help me enable",
            "help me change",
            "help me find"
        ).any { it in lower }
    }

    private fun isStopCommand(text: String): Boolean {
        val lower = text.trim().lowercase().trimEnd('.', '!', '?')
        return lower in setOf(
            "stop", "stop reading", "stop scrolling", "pause reading",
            "cancel", "quiet", "shut up", "that's enough", "enough"
        )
    }

    private fun isReadAllCommand(text: String): Boolean {
        val lower = text.trim().lowercase().trimEnd('.', '!', '?')
        if (lower.startsWith("did you ") || lower.startsWith("have you ")) return false
        return listOf(
            "read all",
            "read all comments",
            "read all the comments",
            "read every comment",
            "read all replies",
            "read the comments",
            "keep reading",
            "scroll and read",
            "read and scroll",
            "auto read",
            "read this whole post",
            "read the whole post",
            "read from top to bottom"
        ).any { it in lower }
    }

    private fun looksLikeScreenQuery(prompt: String): Boolean {
        val lower = prompt.lowercase()
        val keywords = listOf(
            "screen", "what is this", "what's this", "what do you see", "look at",
            "read ", "comment", "post", "thread", "reddit", "facebook", "instagram",
            "scroll", "swipe", "tap", "click", "error", "page", "button", "photo",
            "image", "video", "summarize this", "explain this", "on my phone"
        )
        return keywords.any { it in lower }
    }

    private suspend fun detectAndApplyPersonaSwitch(prompt: String): CompanionPersona? {
        val lower = prompt.lowercase()
        val detected: Pair<CompanionPersona, String?>? = when {
            listOf("best friend", "bestie", "close friend", "my buddy", "my bro", "my sis").any { it in lower } &&
                listOf("act", "be ", "talk", "pretend", "speak", "treat me", "switch").any { it in lower } ->
                CompanionPersona.BEST_FRIEND to null

            listOf("hype coach", "my coach", "motivate me", "be a coach").any { it in lower } ->
                CompanionPersona.COACH to null

            listOf("calm listener", "gentle friend", "talk softly", "comfort me").any { it in lower } ->
                CompanionPersona.CALM_COMPANION to null

            listOf("normal assistant", "regular assistant", "back to assistant", "professional mode").any { it in lower } ->
                CompanionPersona.ASSISTANT to null

            lower.startsWith("act like ") || lower.startsWith("pretend to be ") || lower.startsWith("talk like ") ->
                CompanionPersona.CUSTOM to prompt

            else -> null
        }
        val (target, custom) = detected ?: return null
        preferencesManager.setCompanionPersona(target, custom)
        val initialMood = when (target) {
            CompanionPersona.BEST_FRIEND -> EmotionMood.WARM
            CompanionPersona.COACH -> EmotionMood.EXCITED
            CompanionPersona.CALM_COMPANION -> EmotionMood.CALM
            CompanionPersona.ASSISTANT -> EmotionMood.NEUTRAL
            CompanionPersona.CUSTOM -> EmotionMood.WARM
        }
        voiceEngine.setMood(initialMood)
        _snapshot.update { it.copy(activePersona = target, currentMood = initialMood) }
        return target
    }

    private fun inferMoodFromUserText(text: String) {
        val lower = text.lowercase()
        val mood = when {
            listOf("sad", "cry", "depressed", "lonely", "heartbroken", "hurt", "stressed", "anxious", "rough day", "bad day", "miss ", "දුක", "පව්", "අනේ", "අඬ", "බය", "පාළු").any { it in lower } ->
                EmotionMood.EMPATHETIC
            listOf("cute", "pretty", "love you", "miss you", "flirt", "babe", "baby", "handsome", "crush", "kiss", "hug", "ආදරෙයි", "ලස්සන", "හුරතල්").any { it in lower } ->
                EmotionMood.FLIRTY
            listOf("haha", "lol", "lmao", "funny", "joke", "laugh", "hilarious", "😂", "🤣", "හහ්", "හිහි", "හාහා", "විහිළු").any { it in lower } ->
                EmotionMood.LAUGHING
            listOf("yay", "awesome", "amazing", "excited", "won", "celebrate", "lets go", "let's go", "🎉", "ෂා", "මාරයි", "සුපිරි", "සතුටු").any { it in lower } ->
                EmotionMood.EXCITED
            listOf("calm", "relax", "breathe", "sleep", "tired", "මහන්සි", "නිදි", "සනීප").any { it in lower } ->
                EmotionMood.CALM
            else -> null
        } ?: return
        voiceEngine.setMood(mood)
        _snapshot.update { it.copy(currentMood = mood) }
    }

    private fun inferMoodFromAssistantText(draft: String) {
        val lower = draft.lowercase()
        val mood = when {
            listOf("leave me on read", "ignoring me", "hmph", "pout", "rude", "ඊරිසිය", "නරකයි", "තරහයි").any { it in lower } ->
                EmotionMood.POUTY
            listOf("miss you", "don't go", "stay with me", "පාළුයි", "දාලා යන්න එපා").any { it in lower } ->
                EmotionMood.CLINGY
            listOf("cute", "cheeky", "flirt", "blush", "හුරතල්", "ලස්සන").any { it in lower } ->
                EmotionMood.FLIRTY
            listOf("haha", "hehe", "😂", "that's hilarious", "cracking me up", "හහ්", "හිහි", "හාහා").any { it in lower } ->
                EmotionMood.LAUGHING
            listOf("i'm so sorry", "here for you", "hug", "heavy", "tough", "අනේ පව්", "ගණන් ගන්න එපා", "මම ඉන්නවනේ").any { it in lower } ->
                EmotionMood.EMPATHETIC
            else -> null
        } ?: return
        voiceEngine.setMood(mood)
        _snapshot.update { it.copy(currentMood = mood) }
    }

    fun switchPersona(persona: CompanionPersona, customPrompt: String? = null) {
        scope.launch {
            preferencesManager.setCompanionPersona(persona, customPrompt)
            val mood = when (persona) {
                CompanionPersona.BEST_FRIEND -> EmotionMood.WARM
                CompanionPersona.COACH -> EmotionMood.EXCITED
                CompanionPersona.CALM_COMPANION -> EmotionMood.CALM
                CompanionPersona.ASSISTANT -> EmotionMood.NEUTRAL
                CompanionPersona.CUSTOM -> EmotionMood.WARM
            }
            voiceEngine.setMood(mood)
            val wasConnected = _snapshot.value.connectionState == SessionConnectionState.CONNECTED && aiRepository.isConnected
            _snapshot.update {
                it.copy(
                    activePersona = persona,
                    currentMood = mood,
                    statusNotice = "${persona.title} mode active."
                )
            }
            if (wasConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun setExpressiveVoiceEnabled(enabled: Boolean) {
        scope.launch {
            preferencesManager.setExpressiveVoiceEnabled(enabled)
            val wasConnected = _snapshot.value.connectionState == SessionConnectionState.CONNECTED && aiRepository.isConnected
            _snapshot.update {
                it.copy(
                    statusNotice = if (enabled) {
                        "Expressive emotional voice acting enabled."
                    } else {
                        "Neutral voice tone enabled."
                    }
                )
            }
            if (wasConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun setSafetyBlockNone(enabled: Boolean) {
        scope.launch {
            preferencesManager.setSafetyBlockNone(enabled)
            val wasConnected = _snapshot.value.connectionState == SessionConnectionState.CONNECTED && aiRepository.isConnected
            _snapshot.update {
                it.copy(
                    statusNotice = if (enabled) {
                        "Safety filters: BLOCK_NONE · all themes allowed."
                    } else {
                        "Standard safety filters restored."
                    }
                )
            }
            if (wasConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun setResponseLengthMode(mode: ResponseLengthMode) {
        scope.launch {
            preferencesManager.setResponseLengthMode(mode)
            val wasConnected = _snapshot.value.connectionState == SessionConnectionState.CONNECTED && aiRepository.isConnected
            _snapshot.update {
                it.copy(statusNotice = "Reply depth: ${mode.label}")
            }
            if (wasConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun setEchoGuardEnabled(enabled: Boolean) {
        scope.launch {
            preferencesManager.setEchoGuardEnabled(enabled)
            _snapshot.update {
                it.copy(
                    statusNotice = if (enabled) {
                        "Echo-Guard mic protection enabled (prevents speaker self-cutoffs)."
                    } else {
                        "Echo-Guard disabled (use headphones for cleanest hands-free barge-in)."
                    }
                )
            }
        }
    }

    fun switchLanguage(language: SpokenLanguage) {
        scope.launch {
            preferencesManager.setSpokenLanguage(language)
            val wasConnected = _snapshot.value.connectionState == SessionConnectionState.CONNECTED && aiRepository.isConnected
            _snapshot.update {
                it.copy(
                    activeLanguage = language,
                    statusNotice = "Voice language: ${language.label}"
                )
            }
            if (wasConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun switchLive1Voice(voice: LiveVoiceOption) {
        scope.launch {
            preferencesManager.setLive1Voice(voice)
            val wasConnected = _snapshot.value.connectionState == SessionConnectionState.CONNECTED && aiRepository.isConnected
            _snapshot.update {
                it.copy(statusNotice = "Live voice set to ${voice.voiceId} (${voice.subtitle}).")
            }
            if (wasConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun saveGeminiApiKey(apiKey: String) {
        scope.launch {
            preferencesManager.setGeminiApiKey(apiKey)
            val clean = apiKey.trim()
            val wasConnected = _snapshot.value.connectionState == SessionConnectionState.CONNECTED && aiRepository.isConnected
            _snapshot.update {
                it.copy(
                    statusNotice = if (clean.isNotEmpty()) {
                        "Saved Gemini API key for gemini-live-1."
                    } else {
                        "Cleared custom Gemini API key (using BuildConfig secret if configured)."
                    }
                )
            }
            if (wasConnected && _snapshot.value.activeModel == LiveModelOption.GEMINI_LIVE_1) {
                reconnectWithResumption(useFallbackModel = false)
            }
        }
    }

    fun onDebugTokenUpdated() {
        scope.launch {
            if (_snapshot.value.connectionState == SessionConnectionState.CONNECTED || aiRepository.isConnected) {
                aiRepository.disconnect()
                _snapshot.update {
                    it.copy(
                        connectionState = SessionConnectionState.DISCONNECTED,
                        statusNotice = "App Check debug token updated — ready to reconnect."
                    )
                }
            }
        }
    }

    fun startMic() {
        scope.launch {
            // Ensure speaker playback is unmuted whenever the user starts live voice chat.
            if (_settings.value.isMuted) {
                preferencesManager.setMuted(false)
            }
            if (!_settings.value.voiceOutputEnabled) {
                preferencesManager.setVoiceOutputEnabled(true)
            }
            aiRepository.setAudioMuted(false)

            val connected = runCatching { ensureConnected(useFallback = _snapshot.value.isUsingFallback) }
            if (connected.isFailure) {
                _snapshot.update { it.copy(isMicActive = false) }
                return@launch
            }

            val started = micStreamer.start(
                scope = scope,
                onChunk = { pcmBytes ->
                    aiRepository.sendAudioChunk(pcmBytes)
                },
                onError = { err ->
                    _snapshot.update {
                        it.copy(
                            isMicActive = false,
                            statusNotice = err
                        )
                    }
                },
                isPlaybackActive = { pcmPlayer.isPlaying.value || _snapshot.value.isSpeaking },
                isEchoGuardEnabled = { _settings.value.echoGuardEnabled }
            )
            val notice = when {
                !started -> _snapshot.value.statusNotice
                pcmPlayer.isMediaVolumeZero() ->
                    "Live mic active — turn up Media volume to hear her voice."
                else -> "Live mic active — speak naturally."
            }
            _snapshot.update {
                it.copy(
                    isMicActive = started,
                    statusNotice = notice
                )
            }
        }
    }

    fun stopMic() {
        micStreamer.stop()
        if (_snapshot.value.isMicActive) {
            _snapshot.update { it.copy(isMicActive = false) }
        }
    }

    private suspend fun interruptCurrentTurnSync(recordInterruption: Boolean = false) {
        val wasActive = _snapshot.value.isGenerating || _snapshot.value.isSpeaking
        voiceEngine.stop()
        aiRepository.interrupt()
        pcmPlayer.resetTurnAudioCounter()
        if (recordInterruption) {
            savePartialAssistantAsInterrupted()
        } else {
            assistantDraftBuffer.clear()
        }
        _snapshot.update {
            it.copy(
                isGenerating = false,
                isSpeaking = false,
                streamingDraft = "",
                statusNotice = if (wasActive) "Response interrupted (barge-in)." else it.statusNotice
            )
        }
    }

    fun interruptCurrentTurn(recordInterruption: Boolean = false) {
        val wasActive = _snapshot.value.isGenerating || _snapshot.value.isSpeaking
        voiceEngine.stop()
        pcmPlayer.resetTurnAudioCounter()
        scope.launch {
            aiRepository.interrupt()
            if (recordInterruption) {
                savePartialAssistantAsInterrupted()
            } else {
                assistantDraftBuffer.clear()
            }
        }
        _snapshot.update {
            it.copy(
                isGenerating = false,
                isSpeaking = false,
                streamingDraft = "",
                statusNotice = if (wasActive) "Response interrupted (barge-in)." else it.statusNotice
            )
        }
    }

    fun reconnectWithResumption(useFallbackModel: Boolean = false) {
        reconnectJob?.cancel()
        interruptCurrentTurn(recordInterruption = false)
        reconnectJob = scope.launch {
            val attempts = _snapshot.value.reconnectAttempts + 1
            _snapshot.update {
                it.copy(
                    connectionState = SessionConnectionState.RECONNECTING,
                    reconnectAttempts = attempts,
                    statusNotice = if (useFallbackModel) {
                        "Switching to fallback ${_settings.value.fallbackModel.id}…"
                    } else {
                        "Refreshing live session…"
                    }
                )
            }
            val backoffMs = (350L * attempts).coerceAtMost(1800L)
            delay(backoffMs)
            runCatching {
                ensureConnected(useFallback = useFallbackModel, forceReconnect = true)
            }.onSuccess {
                val activeModel = _snapshot.value.activeModel
                val activePersona = _snapshot.value.activePersona
                val voiceName = _settings.value.live1Voice.voiceId
                _snapshot.update {
                    it.copy(statusNotice = "Live on ${activeModel.id} · ${activePersona.shortLabel} ($voiceName).")
                }
            }
        }
    }

    fun startNewSession() {
        val previousId = _snapshot.value.activeSessionId
        companionLifeJob?.cancel()
        companionLifeJob = null
        stopMic()
        interruptCurrentTurn(recordInterruption = false)
        messageObserverJob?.cancel()
        scope.launch {
            aiRepository.disconnect()
            if (previousId != null) {
                sessionRepository.endSession(previousId)
            }
            _snapshot.update {
                it.copy(
                    activeSessionId = null,
                    connectionState = SessionConnectionState.DISCONNECTED,
                    isUsingFallback = false,
                    isMicActive = false,
                    resumeToken = "",
                    reconnectAttempts = 0,
                    streamingDraft = "",
                    lastAssistantReply = "",
                    statusNotice = "Ready for a new live voice session.",
                    messages = emptyList()
                )
            }
        }
    }

    fun disconnectAll() {
        val previousId = _snapshot.value.activeSessionId
        reconnectJob?.cancel()
        actionGuideJob?.cancel()
        previewPointerJob?.cancel()
        companionLifeJob?.cancel()
        companionLifeJob = null
        stopMic()
        interruptCurrentTurn(recordInterruption = false)
        messageObserverJob?.cancel()
        scope.launch {
            aiRepository.disconnect()
            if (previousId != null) {
                sessionRepository.endSession(previousId)
            }
            _snapshot.update {
                it.copy(
                    activeSessionId = null,
                    connectionState = SessionConnectionState.DISCONNECTED,
                    isGenerating = false,
                    isSpeaking = false,
                    isMicActive = false,
                    streamingDraft = "",
                    frameTelemetry = FrameTelemetry(captureStatus = CaptureStatus.OFF),
                    actionGuide = it.actionGuide.copy(
                        status = ActionTaskStatus.IDLE,
                        activePointer = null,
                        isPreviewActive = false
                    ),
                    statusNotice = "Disconnected cleanly."
                )
            }
        }
    }

    fun onCaptureStatusChanged(status: CaptureStatus) {
        if (status == CaptureStatus.OFF) {
            recentFrameTimestamps.clear()
        }
        _snapshot.update {
            it.copy(
                frameTelemetry = it.frameTelemetry.copy(
                    captureStatus = status,
                    actualFps = if (status == CaptureStatus.CAPTURING) it.frameTelemetry.actualFps else 0f
                )
            )
        }
    }

    fun onCompressedFrame(jpegBytes: ByteArray, width: Int, height: Int) {
        if (_settings.value.privacyShieldActive) {
            _snapshot.update {
                it.copy(
                    frameTelemetry = it.frameTelemetry.copy(
                        captureStatus = CaptureStatus.PRIVACY_SHIELD,
                        actualFps = 0f
                    )
                )
            }
            return
        }

        val now = System.currentTimeMillis()
        recentFrameTimestamps.addLast(now)
        while (recentFrameTimestamps.isNotEmpty() && now - recentFrameTimestamps.first() > 4000L) {
            recentFrameTimestamps.removeFirst()
        }
        val measuredFps = if (recentFrameTimestamps.size >= 2) {
            val spanSec = (now - recentFrameTimestamps.first()).coerceAtLeast(1L) / 1000f
            ((recentFrameTimestamps.size - 1) / spanSec).coerceIn(0f, 10f)
        } else {
            _settings.value.frameRateFps
        }

        val currentTelemetry = _snapshot.value.frameTelemetry
        val newFrameCount = currentTelemetry.framesSent + 1
        _snapshot.update {
            it.copy(
                frameTelemetry = currentTelemetry.copy(
                    captureStatus = CaptureStatus.CAPTURING,
                    framesSent = newFrameCount,
                    lastFrameBytes = jpegBytes.size,
                    lastFrameWidth = width,
                    lastFrameHeight = height,
                    lastFrameTimestampMs = now,
                    actualFps = measuredFps,
                    totalBytesSent = currentTelemetry.totalBytesSent + jpegBytes.size
                )
            )
        }

        scope.launch(Dispatchers.IO) {
            aiRepository.sendScreenFrame(jpegBytes, width, height)
            _snapshot.value.activeSessionId?.let { sessionId ->
                sessionRepository.updateFrameCount(sessionId, newFrameCount)
            }
        }
    }

    fun setOverlayActive(active: Boolean) {
        _snapshot.update { it.copy(overlayActive = active) }
    }

    fun toggleMute() {
        scope.launch {
            val next = !_settings.value.isMuted
            preferencesManager.setMuted(next)
            aiRepository.setAudioMuted(next)
            if (next) voiceEngine.stop()
        }
    }

    fun toggleVoiceOutput() {
        scope.launch {
            val next = !_settings.value.voiceOutputEnabled
            preferencesManager.setVoiceOutputEnabled(next)
            aiRepository.setAudioMuted(!next)
            if (!next) voiceEngine.stop()
        }
    }

    fun togglePrivacyShield() {
        scope.launch {
            preferencesManager.setPrivacyShield(!_settings.value.privacyShieldActive)
        }
    }

    fun switchPrimaryModel(model: LiveModelOption) {
        scope.launch {
            preferencesManager.setPrimaryModel(model)
            val wasConnected = _snapshot.value.connectionState == SessionConnectionState.CONNECTED
            val voiceName = _settings.value.live1Voice.voiceId
            _snapshot.update {
                it.copy(
                    activeModel = model,
                    isUsingFallback = false,
                    statusNotice = "Target model set to ${model.id} ($voiceName)."
                )
            }
            if (wasConnected) {
                reconnectWithResumption(useFallbackModel = false)
            }
        }
    }

    fun replayMessageVoice(text: String) {
        if (_settings.value.voiceOutputEnabled && !_settings.value.isMuted) {
            voiceEngine.speak(text)
        }
    }

    fun dismissNotice() {
        _snapshot.update { it.copy(statusNotice = null) }
    }

    fun showStatusNotice(message: String) {
        _snapshot.update { it.copy(statusNotice = message) }
    }

    // --- Living Companion Pipeline: Proactive Check-Ins, Screen Peeking & Memory ---

    private fun markUserEngaged() {
        val now = System.currentTimeMillis()
        lastUserActivityAtMs = now
        val wasIgnored = _snapshot.value.companionVibe.ignoredNudgesStreak > 0
        _snapshot.update { snap ->
            snap.copy(
                companionVibe = snap.companionVibe.copy(
                    ignoredNudgesStreak = 0,
                    lastInteractionAtMs = now,
                    vibeTag = if (wasIgnored) "Happy You're Back ♡" else snap.companionVibe.vibeTag
                )
            )
        }
        scope.launch {
            preferencesManager.recordInteraction(now)
            preferencesManager.adjustAffection(1)
        }
    }

    private fun startCompanionLifeLoop() {
        companionLifeJob?.cancel()
        lastProactiveCheckInAtMs = System.currentTimeMillis()
        companionLifeJob = scope.launch {
            while (true) {
                delay(3000L)
                val snap = _snapshot.value
                val prefs = _settings.value
                if (!aiRepository.isConnected || snap.connectionState != SessionConnectionState.CONNECTED) {
                    continue
                }
                if (!prefs.proactiveReachOutEnabled || prefs.isMuted) continue
                if (prefs.companionPersona != CompanionPersona.BEST_FRIEND &&
                    prefs.companionPersona != CompanionPersona.CUSTOM
                ) {
                    continue
                }
                if (snap.isGenerating || snap.isSpeaking || snap.isAutoReading ||
                    snap.actionGuide.status == ActionTaskStatus.GUIDING
                ) {
                    continue
                }
                if (snap.companionVibe.ignoredNudgesStreak >= 3) {
                    continue
                }

                val now = System.currentTimeMillis()
                val intervalMs = prefs.proactiveIntervalSec * 1000L
                val idleSinceUser = now - lastUserActivityAtMs
                val idleSinceLastProactive = now - lastProactiveCheckInAtMs

                if (idleSinceUser >= intervalMs && idleSinceLastProactive >= intervalMs) {
                    triggerProactiveCompanionTurn(isManualPoke = false)
                }
            }
        }
    }

    fun pokeCompanion() {
        scope.launch {
            markUserEngaged()
            triggerProactiveCompanionTurn(isManualPoke = true)
        }
    }

    private suspend fun triggerProactiveCompanionTurn(isManualPoke: Boolean) {
        val prefs = _settings.value
        val snapBefore = _snapshot.value
        if (snapBefore.isAutoReading || snapBefore.actionGuide.status == ActionTaskStatus.GUIDING) return
        if (snapBefore.isGenerating) {
            if (!isManualPoke) return
            interruptCurrentTurn(recordInterruption = false)
        }

        val sessionId = runCatching {
            ensureConnected(useFallback = _snapshot.value.isUsingFallback)
        }.getOrNull() ?: return

        lastProactiveCheckInAtMs = System.currentTimeMillis()
        val nextCount = _snapshot.value.companionVibe.proactiveCheckInsCount + 1
        val nextStreak = if (isManualPoke) 0 else _snapshot.value.companionVibe.ignoredNudgesStreak + 1

        // Discreetly peek at current screen if user gave permission & Privacy Shield is OFF
        val peekedFrame: CapturedFrame? = if (!prefs.privacyShieldActive &&
            (ScreenPulseAccessibilityService.instance != null || ScreenControlBridge.latestMediaProjectionFrame != null)
        ) {
            (captureBestSingleFrame(prefs) as? CaptureOutcome.Success)?.frame
        } else {
            null
        }
        val prevPeek = lastProactivePeekFrame
        val screenActuallyChanged = peekedFrame != null &&
            (prevPeek == null || peekedFrame.meanLuminanceDiff(prevPeek) >= ACTION_SCREEN_CHANGE_THRESHOLD)
        if (peekedFrame != null) {
            lastProactivePeekFrame = peekedFrame
            recordFrameTelemetryOnly(peekedFrame, sessionId)
        }

        val scenarioIndex = LivePromptBuilder.pickFreshScenarioIndex(
            triggerCount = nextCount,
            ignoredStreak = nextStreak,
            clingyFlirtyEnabled = prefs.clingyFlirtyEnabled,
            hasNewScreen = screenActuallyChanged || (isManualPoke && peekedFrame != null),
            hasMemories = cachedMemories.isNotEmpty(),
            recentScenarioIds = recentProactiveScenarios.toList()
        )
        recentProactiveScenarios.addLast(scenarioIndex)
        while (recentProactiveScenarios.size > 6) {
            recentProactiveScenarios.removeFirst()
        }

        val anchorsText = if (screenActuallyChanged || (isManualPoke && peekedFrame != null)) {
            peekedFrame?.uiAnchors
                ?.takeIf { it.isNotEmpty() }
                ?.let { com.example.service.ScreenGridAnnotator.formatAnchorsForPrompt(it) }
                .orEmpty()
        } else {
            ""
        }

        val proactivePrompt = LivePromptBuilder.buildProactiveTurnPrompt(
            scenarioIndex = scenarioIndex,
            triggerIndex = nextCount,
            companionName = prefs.companionName,
            userNickname = prefs.userNickname,
            ignoredStreak = nextStreak,
            clingyFlirtyEnabled = prefs.clingyFlirtyEnabled,
            hasNewScreen = screenActuallyChanged || (isManualPoke && peekedFrame != null),
            anchorsSummary = anchorsText,
            memories = cachedMemories,
            recentAssistantReplies = recentAssistantReplies.toList(),
            spokenLanguage = prefs.spokenLanguage,
            isManualPoke = isManualPoke,
            responseLengthMode = prefs.responseLengthMode
        )

        val defaultMood = when {
            nextStreak >= 2 && prefs.clingyFlirtyEnabled -> EmotionMood.POUTY
            scenarioIndex == 0 && screenActuallyChanged -> EmotionMood.FLIRTY
            scenarioIndex in listOf(4, 5, 11) -> EmotionMood.LAUGHING
            prefs.clingyFlirtyEnabled -> EmotionMood.CLINGY
            else -> EmotionMood.WARM
        }
        voiceEngine.setMood(defaultMood)

        _snapshot.update { s ->
            s.copy(
                isGenerating = true,
                streamingDraft = "",
                currentMood = defaultMood,
                companionVibe = s.companionVibe.copy(
                    proactiveCheckInsCount = nextCount,
                    ignoredNudgesStreak = nextStreak,
                    vibeTag = when {
                        isManualPoke -> "Giggling & Teasing"
                        nextStreak >= 2 -> "Pouty (Notice Me)"
                        scenarioIndex == 0 && screenActuallyChanged -> "Nosy & Flirty"
                        scenarioIndex in listOf(4, 5, 11) -> "Random & Goofy"
                        else -> "Missing You ♡"
                    },
                    currentActivity = if (scenarioIndex == 0 && screenActuallyChanged) {
                        "Peeking over your shoulder…"
                    } else {
                        "Thinking of something new"
                    }
                ),
                statusNotice = if (isManualPoke) {
                    "${prefs.companionName} perked up!"
                } else {
                    "${prefs.companionName} reached out…"
                }
            )
        }

        if (peekedFrame != null && (screenActuallyChanged || isManualPoke)) {
            aiRepository.sendSnapshotAndTextTurn(peekedFrame.jpegBytes, proactivePrompt)
        } else {
            aiRepository.sendTextTurn(proactivePrompt)
        }
    }

    private fun recordAssistantReply(reply: String) {
        val clean = reply.replace(Regex("\\s+"), " ").trim()
        if (clean.isBlank()) return
        recentAssistantReplies.addLast(clean.take(120))
        while (recentAssistantReplies.size > 8) {
            recentAssistantReplies.removeFirst()
        }
    }

    fun setCompanionName(name: String) {
        scope.launch {
            preferencesManager.setCompanionName(name)
            if (aiRepository.isConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun setUserNickname(nickname: String) {
        scope.launch {
            preferencesManager.setUserNickname(nickname)
            if (aiRepository.isConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun setClingyFlirtyEnabled(enabled: Boolean) {
        scope.launch {
            preferencesManager.setClingyFlirtyEnabled(enabled)
            _snapshot.update {
                it.copy(
                    statusNotice = if (enabled) {
                        "Clingy & flirty real-person pipeline ON ♡"
                    } else {
                        "Switched to relaxed best-friend tone."
                    }
                )
            }
            if (aiRepository.isConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun setProactiveReachOutEnabled(enabled: Boolean) {
        scope.launch {
            preferencesManager.setProactiveReachOutEnabled(enabled)
            if (enabled && aiRepository.isConnected) {
                startCompanionLifeLoop()
            } else if (!enabled) {
                companionLifeJob?.cancel()
                companionLifeJob = null
            }
        }
    }

    fun setProactiveIntervalSec(seconds: Int) {
        scope.launch {
            preferencesManager.setProactiveIntervalSec(seconds)
        }
    }

    fun addManualMemory(category: CompanionMemoryCategory, content: String) {
        scope.launch {
            sessionRepository.saveCompanionMemory(category, content, importance = 4)
            _snapshot.update { it.copy(statusNotice = "Saved to ${_settings.value.companionName}'s memory ♡") }
        }
    }

    fun deleteMemory(memoryId: Long) {
        scope.launch {
            sessionRepository.deleteCompanionMemory(memoryId)
        }
    }

    fun clearAllMemories() {
        scope.launch {
            sessionRepository.clearAllCompanionMemories()
        }
    }

    fun addCustomSinhalaPhrase(sinhala: String, singlish: String, meaning: String, note: String = "") {
        scope.launch {
            sessionRepository.saveCustomSinhalaPhrase(sinhala, singlish, meaning, note)
            _snapshot.update { it.copy(statusNotice = "Saved Sinhala phrase to Maya's vocabulary ♡") }
            if (aiRepository.isConnected) {
                reconnectWithResumption(useFallbackModel = _snapshot.value.isUsingFallback)
            }
        }
    }

    fun deleteCustomSinhalaPhrase(phraseId: Long) {
        scope.launch {
            sessionRepository.deleteCustomSinhalaPhrase(phraseId)
        }
    }

    companion object {
        private const val END_MARKER = "[END_OF_CONTENT]"
        private const val BOTTOM_DIFF_THRESHOLD = 1.8f
        private const val ACTION_SCREEN_CHANGE_THRESHOLD = 1.6f
    }
}
