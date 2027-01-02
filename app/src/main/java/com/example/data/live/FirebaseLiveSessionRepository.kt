package com.example.data.live

import android.util.Log
import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveVoiceOption
import com.example.data.model.ResponseLengthMode
import com.example.data.model.SpokenLanguage
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ActivityDetectionConfig
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ContextWindowCompressionConfig
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveServerMessage
import com.google.firebase.ai.type.LiveServerSetupComplete
import com.google.firebase.ai.type.LiveServerToolCall
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.RealtimeInputConfig
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SlidingWindow
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.realtimeInputConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.UUID

/**
 * Real-time bidirectional Gemini Live API repository powered by Firebase AI Logic (`liveModel`).
 *
 * - Persistent WebSocket session targeting `gemini-3.8-live` via Firebase AI Logic.
 * - Declares native Android Screen Control tools (`scroll_screen`, `swipe_screen`, `tap_screen`,
 *   `press_back`, `start_read_all`, `stop_read_all`, `capture_fresh_screenshot`, `set_companion_mood`)
 *   so Gemini always understands natural gesture & auto-read commands.
 * - Dynamically tunes temperature & system instructions for rich vocal emotion (laughter, sadness,
 *   warmth, excitement, empathy) played natively at 24kHz PCM via `PcmAudioPlayer`.
 */
@OptIn(PublicPreviewAPI::class)
class FirebaseLiveSessionRepository(
    private val pcmPlayer: PcmAudioPlayer
) : AiRepository {

    override val isPlaceholderBackend: Boolean = false
    override val isConnected: Boolean
        get() = activeSession?.let { !it.isClosed() } == true
    override val isSpeakingAudio: StateFlow<Boolean> = pcmPlayer.isPlaying

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<LiveServerEvent>(extraBufferCapacity = 128)
    override val events: Flow<LiveServerEvent> = _events.asSharedFlow()

    @Volatile
    private var activeSession: LiveSession? = null

    @Volatile
    private var activeModel: LiveModelOption = LiveModelOption.GEMINI_3_8_LIVE

    private var receiveJob: Job? = null

    @Volatile
    private var turnAudioChunks: Int = 0

    @Volatile
    private var turnAudioBytes: Long = 0L

    private val screenControlTools: List<Tool> by lazy {
        listOf(
            Tool.functionDeclarations(
                listOf(
                    FunctionDeclaration(
                        name = TOOL_SCROLL_SCREEN,
                        description = "Scrolls the user's current Android screen up or down with smooth overlap so nothing is skipped, and automatically captures a fresh screenshot of what is now visible.",
                        parameters = mapOf(
                            "direction" to Schema.enumeration(
                                values = listOf("down", "up"),
                                description = "Scroll direction: 'down' reveals lower content/comments; 'up' moves back toward the top."
                            ),
                            "overlap_percent" to Schema.integer(
                                description = "Optional percentage of screen overlap to keep visible (15 to 50, default 32)."
                            )
                        ),
                        optionalParameters = listOf("overlap_percent")
                    ),
                    FunctionDeclaration(
                        name = TOOL_SWIPE_SCREEN,
                        description = "Swipes horizontally left or right across the screen (e.g. next photo, carousel, or tab) and captures the updated screen.",
                        parameters = mapOf(
                            "direction" to Schema.enumeration(
                                values = listOf("left", "right"),
                                description = "Swipe direction: 'left' advances to next card/tab; 'right' returns to previous."
                            )
                        ),
                        optionalParameters = emptyList()
                    ),
                    FunctionDeclaration(
                        name = TOOL_TAP_SCREEN,
                        description = "Taps a visible UI element on the user's screen using percentage coordinates (0-100) and optional matching anchor_text, then captures the resulting screen.",
                        parameters = mapOf(
                            "x_percent" to Schema.integer(
                                description = "Horizontal coordinate from 0 (left edge) to 100 (right edge)."
                            ),
                            "y_percent" to Schema.integer(
                                description = "Vertical coordinate from 0 (top edge) to 100 (bottom edge)."
                            ),
                            "anchor_text" to Schema.string(
                                description = "Optional exact visible button/label text from [UI_ANCHORS] to snap the tap precisely."
                            )
                        ),
                        optionalParameters = listOf("anchor_text")
                    ),
                    FunctionDeclaration(
                        name = TOOL_PRESS_BACK,
                        description = "Presses Android's system Back button to return to the previous screen.",
                        parameters = emptyMap(),
                        optionalParameters = emptyList()
                    ),
                    FunctionDeclaration(
                        name = TOOL_START_READ_ALL,
                        description = "Starts the autonomous Read-All & Auto-Scroll loop that reads every visible comment or paragraph page-by-page without skipping until the end or until the user says Stop.",
                        parameters = mapOf(
                            "focus" to Schema.string(
                                description = "Optional target to focus on (e.g. 'comments', 'post replies', 'article')."
                            )
                        ),
                        optionalParameters = listOf("focus")
                    ),
                    FunctionDeclaration(
                        name = TOOL_STOP_READ_ALL,
                        description = "Stops the autonomous Read-All & Auto-Scroll loop immediately.",
                        parameters = emptyMap(),
                        optionalParameters = emptyList()
                    ),
                    FunctionDeclaration(
                        name = TOOL_CAPTURE_FRESH,
                        description = "Snaps a fresh clean screenshot right now (automatically hiding our bubble) so you can inspect the latest screen.",
                        parameters = emptyMap(),
                        optionalParameters = emptyList()
                    ),
                    FunctionDeclaration(
                        name = TOOL_SET_MOOD,
                        description = "Reports the emotional tone and optional companion role you are expressing in your voice right now.",
                        parameters = mapOf(
                            "mood" to Schema.enumeration(
                                values = listOf("warm", "flirty", "clingy", "pouty", "laughing", "empathetic", "excited", "sad", "calm", "neutral"),
                                description = "Your active emotional tone matching the user's situation."
                            ),
                            "persona" to Schema.string(
                                description = "Optional role adopted if the user asked you to act as someone (e.g. 'best_friend', 'coach', 'calm', 'assistant')."
                            )
                        ),
                        optionalParameters = listOf("persona")
                    ),
                    FunctionDeclaration(
                        name = LivePromptBuilder.TOOL_SAVE_MEMORY,
                        description = "Silently saves a personal fact, pet name/nickname, preference, inside joke, or promise about the user so you truly remember them across sessions.",
                        parameters = mapOf(
                            "category" to Schema.enumeration(
                                values = listOf("user_fact", "nickname", "inside_joke", "preference", "her_thought", "promise"),
                                description = "Memory category."
                            ),
                            "content" to Schema.string(
                                description = "Short clear note to remember forever (e.g. 'Loves iced coffee late at night', 'Hates Monday meetings')."
                            ),
                            "user_nickname" to Schema.string(
                                description = "Optional pet name or nickname to call the user going forward."
                            ),
                            "importance" to Schema.integer(
                                description = "1 to 5 importance (5 for name, core feelings, inside jokes)."
                            )
                        ),
                        optionalParameters = listOf("user_nickname", "importance")
                    ),
                    FunctionDeclaration(
                        name = LivePromptBuilder.TOOL_EXPRESS_STATE,
                        description = "Updates your living emotional state, playful inner thought, what you are currently doing/feeling, and closeness shift so the UI reflects your real-person vibe.",
                        parameters = mapOf(
                            "mood" to Schema.enumeration(
                                values = listOf("warm", "flirty", "clingy", "pouty", "laughing", "empathetic", "excited", "sad", "calm", "neutral"),
                                description = "Current vocal mood."
                            ),
                            "vibe_tag" to Schema.string(
                                description = "Short 2-4 word vibe label (e.g. 'Flirty & Teasing', 'Missing You ♡', 'Fake Pouty', 'Giggling')."
                            ),
                            "inner_thought" to Schema.string(
                                description = "Short playful or affectionate thought on your mind right now (shown on your live vibe ticker)."
                            ),
                            "activity" to Schema.string(
                                description = "Optional playful activity (e.g. 'Daydreaming beside you', 'Peeking at your screen')."
                            ),
                            "affection_delta" to Schema.integer(
                                description = "Closeness shift from -2 to +5 based on how sweet, fun, or distant the moment is."
                            )
                        ),
                        optionalParameters = listOf("activity", "affection_delta")
                    ),
                    FunctionDeclaration(
                        name = TOOL_SHOW_POINTER,
                        description = "Draws a 120Hz spotlight cutout, laser tether, and glowing aurora highlight directly over a UI element on the user's screen (touch-through). Pass anchor_text or x1/y1/x2/y2 bounds when known for exact button framing.",
                        parameters = mapOf(
                            "x_percent" to Schema.integer(
                                description = "Horizontal target center from 2 (left edge) to 98 (right edge)."
                            ),
                            "y_percent" to Schema.integer(
                                description = "Vertical target center from 2 (top edge) to 98 (bottom edge)."
                            ),
                            "anchor_text" to Schema.string(
                                description = "Exact visible text/label of the target button from [UI_ANCHORS] or screen so the highlight box snaps onto real bounds."
                            ),
                            "x1_percent" to Schema.integer(
                                description = "Optional left edge of target rectangle (0-100)."
                            ),
                            "y1_percent" to Schema.integer(
                                description = "Optional top edge of target rectangle (0-100)."
                            ),
                            "x2_percent" to Schema.integer(
                                description = "Optional right edge of target rectangle (0-100)."
                            ),
                            "y2_percent" to Schema.integer(
                                description = "Optional bottom edge of target rectangle (0-100)."
                            ),
                            "label" to Schema.string(
                                description = "Short 1-4 word label shown beside the glowing pointer (e.g. 'Tap Notifications', 'Toggle Off')."
                            ),
                            "instruction" to Schema.string(
                                description = "Concise 1-sentence guidance explaining what the user should do at this spot."
                            ),
                            "shape" to Schema.enumeration(
                                values = listOf("ring", "arrow", "box"),
                                description = "Visual shape: 'box' for buttons/rows/toggles, 'ring' for icons, 'arrow' for directional/scroll cues."
                            ),
                            "radius_percent" to Schema.integer(
                                description = "Optional size hint in screen width percentage (4 to 22, default 8)."
                            )
                        ),
                        optionalParameters = listOf("anchor_text", "x1_percent", "y1_percent", "x2_percent", "y2_percent", "shape", "radius_percent")
                    ),
                    FunctionDeclaration(
                        name = TOOL_CLEAR_POINTER,
                        description = "Hides the glowing on-screen pointer overlay once the step is complete or no longer needed.",
                        parameters = emptyMap(),
                        optionalParameters = emptyList()
                    ),
                    FunctionDeclaration(
                        name = TOOL_START_ACTION_TASK,
                        description = "Starts persistent step-by-step Action Guide Mode for a user goal (such as 'turn off Facebook notifications'). The app will watch the screen every 5 seconds and nudge every 10 seconds until finished.",
                        parameters = mapOf(
                            "goal" to Schema.string(
                                description = "Clear summary of the user's goal to guide them through until completed."
                            )
                        ),
                        optionalParameters = emptyList()
                    ),
                    FunctionDeclaration(
                        name = TOOL_COMPLETE_ACTION_TASK,
                        description = "Marks the active Action Guide task as finished ONLY after visually confirming on the latest screenshot that the user's goal is completely achieved.",
                        parameters = mapOf(
                            "summary" to Schema.string(
                                description = "Brief celebratory summary confirming what is visibly completed on screen."
                            )
                        ),
                        optionalParameters = emptyList()
                    )
                )
            )
        )
    }

    private fun buildSystemInstruction(
        persona: CompanionPersona,
        expressiveVoice: Boolean,
        customPersonaPrompt: String,
        language: SpokenLanguage,
        companionContextPrompt: String,
        sinhalaTrainingPrompt: String,
        safetyBlockNone: Boolean,
        responseLengthMode: ResponseLengthMode
    ): Content = content {
        text(
            LivePromptBuilder.buildSystemPrompt(
                persona = persona,
                expressiveVoice = expressiveVoice,
                customPersonaPrompt = customPersonaPrompt,
                language = language,
                companionContextPrompt = companionContextPrompt,
                sinhalaTrainingPrompt = sinhalaTrainingPrompt,
                safetyBlockNone = safetyBlockNone,
                responseLengthMode = responseLengthMode
            )
        )
    }

    private fun buildLiveModel(
        option: LiveModelOption,
        voiceOption: LiveVoiceOption,
        persona: CompanionPersona,
        expressiveVoice: Boolean,
        customPersonaPrompt: String,
        language: SpokenLanguage,
        companionContextPrompt: String,
        sinhalaTrainingPrompt: String,
        safetyBlockNone: Boolean,
        responseLengthMode: ResponseLengthMode,
        includeAdvancedSessionConfig: Boolean = true
    ): LiveGenerativeModel {
        val resolvedVoice = voiceOption.voiceId.ifBlank { option.defaultVoice }
        val targetModelId = if (option.requiresDirectApiKey) {
            LiveModelOption.GEMINI_3_8_LIVE.id
        } else {
            option.id
        }
        return Firebase.ai.liveModel(
            modelName = targetModelId,
            generationConfig = liveGenerationConfig {
                temperature = when {
                    expressiveVoice && persona == CompanionPersona.BEST_FRIEND -> 1.05f
                    expressiveVoice -> 0.95f
                    else -> 0.65f
                }
                topP = 0.95f
                if (includeAdvancedSessionConfig && responseLengthMode != ResponseLengthMode.LONG_IMMERSIVE) {
                    maxOutputTokens = when (responseLengthMode) {
                        ResponseLengthMode.BALANCED -> 2048
                        ResponseLengthMode.CONCISE -> 768
                        ResponseLengthMode.LONG_IMMERSIVE -> 8192
                    }
                }
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice(resolvedVoice))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
                if (includeAdvancedSessionConfig) {
                    contextWindowCompression = ContextWindowCompressionConfig(
                        triggerTokens = 24_000,
                        slidingWindow = SlidingWindow(12_000)
                    )
                    realtimeInputConfig = realtimeInputConfig {
                        automaticActivityDetection = ActivityDetectionConfig.builder()
                            .setStartSensitivity(ActivityDetectionConfig.Sensitivity.HIGH)
                            .setEndSensitivity(ActivityDetectionConfig.Sensitivity.LOW)
                            .setPrefixPaddingMs(40)
                            .setSilenceDurationMs(1250)
                            .build()
                        activityHandling = RealtimeInputConfig.ActivityHandling.INTERRUPT
                    }
                }
            },
            tools = screenControlTools,
            systemInstruction = buildSystemInstruction(
                persona = persona,
                expressiveVoice = expressiveVoice,
                customPersonaPrompt = customPersonaPrompt,
                language = language,
                companionContextPrompt = companionContextPrompt,
                sinhalaTrainingPrompt = sinhalaTrainingPrompt,
                safetyBlockNone = safetyBlockNone,
                responseLengthMode = responseLengthMode
            )
        )
    }

    override suspend fun connect(
        model: LiveModelOption,
        resumeToken: String?,
        persona: CompanionPersona,
        expressiveVoice: Boolean,
        customPersonaPrompt: String,
        language: SpokenLanguage,
        voiceOption: LiveVoiceOption,
        apiKeyOverride: String,
        companionContextPrompt: String,
        sinhalaTrainingPrompt: String,
        safetyBlockNone: Boolean,
        responseLengthMode: ResponseLengthMode
    ): Result<String> {
        val isFirebaseReady = runCatching { FirebaseApp.getInstance() }.isSuccess
        if (!isFirebaseReady) {
            return Result.failure(
                IllegalStateException(
                    "Firebase is not initialized in this APK. Ensure app/google-services.json is included when building."
                )
            )
        }

        // Cleanly tear down any existing socket before opening a new one.
        closeSessionQuietly()

        val resolvedOption = if (model.requiresDirectApiKey) LiveModelOption.GEMINI_3_8_LIVE else model
        val firstTry = connectWithModelConfig(
            resolvedOption = resolvedOption,
            resumeToken = resumeToken,
            persona = persona,
            expressiveVoice = expressiveVoice,
            customPersonaPrompt = customPersonaPrompt,
            language = language,
            voiceOption = voiceOption,
            companionContextPrompt = companionContextPrompt,
            sinhalaTrainingPrompt = sinhalaTrainingPrompt,
            safetyBlockNone = safetyBlockNone,
            responseLengthMode = responseLengthMode,
            includeAdvancedSessionConfig = true
        )
        if (firstTry.isSuccess) return firstTry

        val errMsg = firstTry.exceptionOrNull()?.message.orEmpty()
        val isSchemaRejection = errMsg.contains("Unknown", ignoreCase = true) ||
            errMsg.contains("realtimeInputConfig", ignoreCase = true) ||
            errMsg.contains("contextWindowCompression", ignoreCase = true) ||
            errMsg.contains("1007")
        if (!isSchemaRejection) return firstTry

        Log.w(TAG, "Firebase Live rejected advanced VAD/compression fields; retrying core config.")
        closeSessionQuietly()
        return connectWithModelConfig(
            resolvedOption = resolvedOption,
            resumeToken = resumeToken,
            persona = persona,
            expressiveVoice = expressiveVoice,
            customPersonaPrompt = customPersonaPrompt,
            language = language,
            voiceOption = voiceOption,
            companionContextPrompt = companionContextPrompt,
            sinhalaTrainingPrompt = sinhalaTrainingPrompt,
            safetyBlockNone = safetyBlockNone,
            responseLengthMode = responseLengthMode,
            includeAdvancedSessionConfig = false
        )
    }

    private suspend fun connectWithModelConfig(
        resolvedOption: LiveModelOption,
        resumeToken: String?,
        persona: CompanionPersona,
        expressiveVoice: Boolean,
        customPersonaPrompt: String,
        language: SpokenLanguage,
        voiceOption: LiveVoiceOption,
        companionContextPrompt: String,
        sinhalaTrainingPrompt: String,
        safetyBlockNone: Boolean,
        responseLengthMode: ResponseLengthMode,
        includeAdvancedSessionConfig: Boolean
    ): Result<String> {
        return try {
            val liveModel = buildLiveModel(
                option = resolvedOption,
                voiceOption = voiceOption,
                persona = persona,
                expressiveVoice = expressiveVoice,
                customPersonaPrompt = customPersonaPrompt,
                language = language,
                companionContextPrompt = companionContextPrompt,
                sinhalaTrainingPrompt = sinhalaTrainingPrompt,
                safetyBlockNone = safetyBlockNone,
                responseLengthMode = responseLengthMode,
                includeAdvancedSessionConfig = includeAdvancedSessionConfig
            )
            val session = liveModel.connect()
            activeSession = session
            activeModel = resolvedOption
            startReceiving(session, resolvedOption.id)
            val token = resumeToken?.takeIf { it.isNotBlank() }
                ?: "live_${UUID.randomUUID().toString().take(8)}"
            _events.emit(LiveServerEvent.Connected)
            Result.success(token)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed connecting Live API session for ${resolvedOption.id}", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Unable to connect to ${resolvedOption.id}."
            Result.failure(Exception(msg, e))
        }
    }

    private fun startReceiving(session: LiveSession, modelId: String) {
        receiveJob?.cancel()
        receiveJob = repoScope.launch {
            try {
                session.receive().collect { message ->
                    handleServerMessage(message, modelId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live WebSocket receive stream ended with error", e)
                val raw = e.localizedMessage.orEmpty()
                val transient = isTransientError(raw)
                _events.emit(
                    LiveServerEvent.Error(
                        message = raw.ifBlank { "Live connection interrupted." },
                        isTransient = transient
                    )
                )
            } finally {
                if (activeSession === session) {
                    activeSession = null
                    _events.emit(LiveServerEvent.Disconnected)
                }
            }
        }
    }

    private suspend fun handleServerMessage(message: LiveServerMessage, modelId: String) {
        when (message) {
            is LiveServerSetupComplete -> {
                Log.d(TAG, "Gemini Live setup complete for $modelId")
            }

            is LiveServerToolCall -> {
                val calls = message.functionCalls.map { part ->
                    val stringArgs = part.args.mapValues { (_, element) ->
                        if (element is JsonPrimitive) element.content else element.toString()
                    }
                    LiveToolCall(
                        id = part.id,
                        name = part.name,
                        args = stringArgs
                    )
                }
                if (calls.isNotEmpty()) {
                    Log.d(TAG, "LiveServerToolCall received: ${calls.map { it.name }}")
                    _events.emit(LiveServerEvent.ToolCalls(calls))
                }
            }

            is LiveServerContent -> {
                if (message.interrupted) {
                    turnAudioChunks = 0
                    turnAudioBytes = 0L
                    pcmPlayer.resetTurnAudioCounter()
                    pcmPlayer.flush()
                    _events.emit(LiveServerEvent.Interrupted)
                }

                message.inputTranscription?.text?.takeIf { it.isNotBlank() }?.let { heard ->
                    _events.emit(LiveServerEvent.InputTranscript(heard))
                }

                var emittedTranscript = false
                message.outputTranscription?.text?.takeIf { it.isNotEmpty() }?.let { spokenText ->
                    emittedTranscript = true
                    _events.emit(LiveServerEvent.OutputTranscriptDelta(spokenText))
                }

                message.content?.parts?.forEach { part ->
                    when (part) {
                        is InlineDataPart -> {
                            if (part.mimeType.startsWith("audio/")) {
                                turnAudioChunks++
                                turnAudioBytes += part.inlineData.size
                                pcmPlayer.enqueue(part.inlineData)
                            }
                        }

                        is TextPart -> {
                            if (!emittedTranscript && part.text.isNotEmpty()) {
                                _events.emit(LiveServerEvent.OutputTranscriptDelta(part.text))
                            }
                        }

                        else -> Unit
                    }
                }

                if (message.turnComplete) {
                    if (turnAudioBytes == 0L) {
                        Log.w(TAG, "TurnComplete with 0 PCM audio bytes from $modelId")
                    } else {
                        Log.d(TAG, "TurnComplete from $modelId: chunks=$turnAudioChunks, bytes=$turnAudioBytes")
                    }
                    turnAudioChunks = 0
                    turnAudioBytes = 0L
                    pcmPlayer.markTurnComplete()
                    _events.emit(LiveServerEvent.TurnComplete(modelId))
                }
            }

            is LiveServerGoAway -> {
                Log.w(TAG, "Gemini Live GoAway received (timeLeft=${message.timeLeft})")
                _events.emit(LiveServerEvent.GoAway("Server rotating session — reconnecting…"))
            }

            else -> Unit
        }
    }

    override suspend fun sendTextTurn(prompt: String) {
        val session = activeSession?.takeIf { !it.isClosed() } ?: run {
            _events.emit(
                LiveServerEvent.Error(
                    message = "Live session is not connected.",
                    isTransient = true
                )
            )
            return
        }
        try {
            turnAudioChunks = 0
            turnAudioBytes = 0L
            pcmPlayer.resetTurnAudioCounter()
            pcmPlayer.flush()
            session.send(prompt, turnComplete = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "sendTextTurn failed", e)
            _events.emit(
                LiveServerEvent.Error(
                    message = e.localizedMessage ?: "Failed sending message to live session.",
                    isTransient = isTransientError(e.localizedMessage.orEmpty())
                )
            )
        }
    }

    override suspend fun sendSnapshotAndTextTurn(
        jpegBytes: ByteArray,
        prompt: String
    ) {
        val session = activeSession?.takeIf { !it.isClosed() } ?: run {
            _events.emit(
                LiveServerEvent.Error(
                    message = "Live session is not connected.",
                    isTransient = true
                )
            )
            return
        }
        try {
            turnAudioChunks = 0
            turnAudioBytes = 0L
            pcmPlayer.resetTurnAudioCounter()
            pcmPlayer.flush()
            if (jpegBytes.isNotEmpty()) {
                session.sendVideoRealtime(InlineData(jpegBytes, "image/jpeg"))
                delay(240L)
            }
            session.send(prompt, turnComplete = true)
            Log.d(TAG, "Sent snapshot (${jpegBytes.size} bytes) + prompt turn to ${activeModel.id}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "sendSnapshotAndTextTurn failed", e)
            _events.emit(
                LiveServerEvent.Error(
                    message = e.localizedMessage ?: "Failed sending screenshot & message to live session.",
                    isTransient = isTransientError(e.localizedMessage.orEmpty())
                )
            )
        }
    }

    override suspend fun sendToolResponses(results: List<LiveToolResult>) {
        val session = activeSession?.takeIf { !it.isClosed() } ?: return
        if (results.isEmpty()) return
        try {
            val parts = results.map { item ->
                val jsonMap = item.result.mapValues { (_, v) -> JsonPrimitive(v) }
                FunctionResponsePart(
                    name = item.name,
                    response = JsonObject(jsonMap),
                    id = item.id
                )
            }
            session.sendFunctionResponse(parts)
            Log.d(TAG, "Sent ${parts.size} tool response(s): ${results.map { it.name }}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "sendFunctionResponse failed", e)
            _events.emit(
                LiveServerEvent.Error(
                    message = e.localizedMessage ?: "Failed returning screen-control result to live session.",
                    isTransient = isTransientError(e.localizedMessage.orEmpty())
                )
            )
        }
    }

    override suspend fun sendScreenFrame(
        jpegBytes: ByteArray,
        width: Int,
        height: Int
    ) {
        val session = activeSession ?: return
        if (session.isClosed() || jpegBytes.isEmpty()) return
        try {
            session.sendVideoRealtime(InlineData(jpegBytes, "image/jpeg"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "sendVideoRealtime frame dropped", e)
        }
    }

    override suspend fun sendAudioChunk(pcm16kBytes: ByteArray) {
        val session = activeSession ?: return
        if (session.isClosed() || pcm16kBytes.isEmpty()) return
        try {
            session.sendAudioRealtime(InlineData(pcm16kBytes, "audio/pcm;rate=16000"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "sendAudioRealtime chunk dropped", e)
        }
    }

    override fun setAudioMuted(muted: Boolean) {
        pcmPlayer.setMuted(muted)
    }

    override suspend fun interrupt() {
        turnAudioChunks = 0
        turnAudioBytes = 0L
        pcmPlayer.resetTurnAudioCounter()
        pcmPlayer.flush()
    }

    override suspend fun disconnect() {
        turnAudioChunks = 0
        turnAudioBytes = 0L
        pcmPlayer.resetTurnAudioCounter()
        pcmPlayer.flush()
        closeSessionQuietly()
        _events.emit(LiveServerEvent.Disconnected)
    }

    private suspend fun closeSessionQuietly() {
        receiveJob?.cancel()
        receiveJob = null
        val previous = activeSession
        activeSession = null
        if (previous != null) {
            runCatching {
                previous.stopReceiving()
                previous.close()
            }.onFailure {
                Log.w(TAG, "Error closing previous LiveSession", it)
            }
        }
    }

    private fun isTransientError(message: String): Boolean {
        val lower = message.lowercase()
        if ("app check" in lower || "403" in lower || "401" in lower || "400" in lower) {
            return false
        }
        return listOf("timeout", "429", "503", "504", "unavailable", "closed", "reset", "quota")
            .any { it in lower }
    }

    companion object {
        private const val TAG = "FirebaseLiveSessionRepo"

        const val TOOL_SCROLL_SCREEN = "scroll_screen"
        const val TOOL_SWIPE_SCREEN = "swipe_screen"
        const val TOOL_TAP_SCREEN = "tap_screen"
        const val TOOL_PRESS_BACK = "press_back"
        const val TOOL_START_READ_ALL = "start_read_all"
        const val TOOL_STOP_READ_ALL = "stop_read_all"
        const val TOOL_CAPTURE_FRESH = "capture_fresh_screenshot"
        const val TOOL_SET_MOOD = "set_companion_mood"
        const val TOOL_SHOW_POINTER = "show_screen_pointer"
        const val TOOL_CLEAR_POINTER = "clear_screen_pointer"
        const val TOOL_START_ACTION_TASK = "start_action_task"
        const val TOOL_COMPLETE_ACTION_TASK = "complete_action_task"
    }
}
