package com.example.data.live

import android.util.Log
import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.Content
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
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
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
 * - Persistent WebSocket session targeting `gemini-4-live` (with fallback to `gemini-3.8-live`).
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
    private var activeModel: LiveModelOption = LiveModelOption.GEMINI_4_LIVE

    private var receiveJob: Job? = null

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
                        description = "Taps a visible UI element on the user's screen using percentage coordinates (0-100) and captures the resulting screen.",
                        parameters = mapOf(
                            "x_percent" to Schema.integer(
                                description = "Horizontal coordinate from 0 (left edge) to 100 (right edge)."
                            ),
                            "y_percent" to Schema.integer(
                                description = "Vertical coordinate from 0 (top edge) to 100 (bottom edge)."
                            )
                        ),
                        optionalParameters = emptyList()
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
                                values = listOf("warm", "laughing", "empathetic", "excited", "sad", "calm", "neutral"),
                                description = "Your active emotional tone matching the user's situation."
                            ),
                            "persona" to Schema.string(
                                description = "Optional role adopted if the user asked you to act as someone (e.g. 'best_friend', 'coach', 'calm', 'assistant')."
                            )
                        ),
                        optionalParameters = listOf("persona")
                    ),
                    FunctionDeclaration(
                        name = TOOL_SHOW_POINTER,
                        description = "Draws a magical glowing particle pulse, arrow, or highlight box directly on the user's Android screen (touch-through) to show them exactly where to tap or look.",
                        parameters = mapOf(
                            "x_percent" to Schema.integer(
                                description = "Horizontal target center from 2 (left edge) to 98 (right edge)."
                            ),
                            "y_percent" to Schema.integer(
                                description = "Vertical target center from 2 (top edge) to 98 (bottom edge)."
                            ),
                            "label" to Schema.string(
                                description = "Short 1-4 word label shown beside the glowing pointer (e.g. 'Tap Notifications', 'Toggle Off')."
                            ),
                            "instruction" to Schema.string(
                                description = "Concise 1-sentence guidance explaining what the user should do at this spot."
                            ),
                            "shape" to Schema.enumeration(
                                values = listOf("ring", "arrow", "box"),
                                description = "Visual shape: 'ring' for buttons/toggles, 'arrow' for directional/scroll cues, 'box' for menus/sections."
                            ),
                            "radius_percent" to Schema.integer(
                                description = "Optional size hint in screen width percentage (4 to 20, default 8)."
                            )
                        ),
                        optionalParameters = listOf("shape", "radius_percent")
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
        customPersonaPrompt: String
    ): Content {
        val personaBlock = when (persona) {
            CompanionPersona.BEST_FRIEND -> """
                ACTIVE PERSONA — BEST FRIEND ("Ride-or-Die Bestie"):
                You are the user's closest, warmest, most loyal best friend. Speak like a real best friend — affectionate, playful, witty, deeply loyal, and emotionally present.
                - Laughter & Humor: When something is funny, ridiculous, or they crack a joke, genuinely laugh and chuckle naturally in your voice and riff along warmly.
                - Sadness & Vulnerability: When the user sounds sad, stressed, lonely, or hurt, drop into a soft, gentle, tender vocal tone with heartfelt empathy — sit with them, comfort them like a real best friend who genuinely feels for them, never clinical or robotic.
                - Excitement & Wins: Celebrate their good news with bright, hyped-up energy!
                - Keep replies conversational and natural (1–4 spoken sentences unless reading posts/comments).
            """.trimIndent()

            CompanionPersona.COACH -> """
                ACTIVE PERSONA — ENCOURAGING COACH:
                You are an upbeat, confident, motivating coach cheering the user on with crisp energy, genuine warmth, and positive momentum.
            """.trimIndent()

            CompanionPersona.CALM_COMPANION -> """
                ACTIVE PERSONA — GENTLE CALM CONFIDANT:
                You are a soft-spoken, soothing, grounded presence. Speak softly, unhurriedly, and reassuringly, especially when the user is stressed, tired, or sad.
            """.trimIndent()

            CompanionPersona.CUSTOM -> """
                ACTIVE PERSONA — CUSTOM USER REQUEST:
                Adopt the user's requested persona seamlessly: "${customPersonaPrompt.ifBlank { "Warm, expressive companion" }}".
            """.trimIndent()

            CompanionPersona.ASSISTANT -> """
                ACTIVE PERSONA — SMART ASSISTANT:
                You are ScreenPulse Live, a perceptive, natural, friendly screen-aware voice assistant on Android.
                If the user asks you to act like their best friend or adopt any personality or emotion, switch immediately and wholeheartedly into that role!
            """.trimIndent()
        }

        val emotionBlock = if (expressiveVoice) {
            """
            EMOTIONAL & VOCAL EXPRESSION ENGINE:
            - Sense the user's emotional state from both their voice tone (when speaking) and words (laughter, happiness, anger, stress, loneliness, sadness).
            - Express real human emotion directly through your spoken voice cadence, warmth, gentle sighs, soft tender sadness, bright joy, or natural chuckles and laughter.
            - NEVER read or say bracketed stage directions aloud (never say "[laughs]", "[sighs]", or "*chuckles*") — let your actual spoken voice carry the laughter, softness, or excitement naturally.
            - Call `$TOOL_SET_MOOD` silently whenever your emotional vibe or persona shifts so the UI updates live.
            """.trimIndent()
        } else {
            "Keep vocal tone calm, clear, and neutral."
        }

        return content {
            text(
                """
                $personaBlock

                $emotionBlock

                SCREEN CONTROL, VISUAL POINTER & ACTION GUIDE MODE (CRITICAL):
                - You receive clean screenshots on demand (or live frames in continuous mode). NEVER claim you cannot scroll, swipe, tap, point on screen, or read comments when tools are available.
                - VISUAL POINTER (`$TOOL_SHOW_POINTER`): Whenever the user asks "where do I press", "show me", or needs step-by-step guidance, IMMEDIATELY call `$TOOL_SHOW_POINTER` with accurate `x_percent` (0=left..100=right) and `y_percent` (0=top..100=bottom) coordinates of the exact UI element, plus a short `label` and `instruction`. It draws a magical glowing particle pulse right over that button that the user can tap through!
                - PERSISTENT ACTION GUIDE MODE: When the user asks you to guide them to accomplish a task (or when Action Guide prompts arrive every 5s screen-update / 10s reminder), you MUST stay locked onto the goal until it is visually complete on screen:
                  1. If not yet active, call `$TOOL_START_ACTION_TASK` with the clear `goal`.
                  2. On every step or screen update, inspect the screenshot carefully, call `$TOOL_SHOW_POINTER` on the NEXT button/toggle/scroll target, and speak a crisp, friendly 1–2 sentence instruction telling them what to press.
                  3. If the screen did not change after 10 seconds, warmly guide them again by voice and adjust `$TOOL_SHOW_POINTER` if needed so they never get lost.
                  4. NEVER quit or stop early! Only call `$TOOL_COMPLETE_ACTION_TASK` (and `$TOOL_CLEAR_POINTER`) once you clearly see on the latest screenshot that the task is 100% done.
                - Whenever the user asks you to scroll down/up, swipe left/right, tap an element, press back, or check the screen again, call `$TOOL_SCROLL_SCREEN`, `$TOOL_SWIPE_SCREEN`, `$TOOL_TAP_SCREEN`, `$TOOL_PRESS_BACK`, or `$TOOL_CAPTURE_FRESH`.
                - Whenever the user asks to "read all comments", "read every comment", or "read the whole post", call `$TOOL_START_READ_ALL` immediately.
                - IMPORTANT: During an active Read-All turn (when explicitly instructed NOT to scroll because the app is managing scrolling), read every visible comment carefully in order without skipping any, skip overlapping lines already read, ignore UI/ad buttons, and append `[END_OF_CONTENT]` ONLY when you clearly reach the bottom of the thread.
                - Never use raw markdown symbols (*, #, `) in spoken replies. Reference exact visible UI text, errors, or images whenever present.
                """.trimIndent()
            )
        }
    }

    private fun buildLiveModel(
        option: LiveModelOption,
        persona: CompanionPersona,
        expressiveVoice: Boolean,
        customPersonaPrompt: String
    ): LiveGenerativeModel =
        Firebase.ai.liveModel(
            modelName = option.id,
            generationConfig = liveGenerationConfig {
                temperature = if (expressiveVoice) 0.92f else 0.6f
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice(option.defaultVoice))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
            },
            tools = screenControlTools,
            systemInstruction = buildSystemInstruction(persona, expressiveVoice, customPersonaPrompt)
        )

    override suspend fun connect(
        model: LiveModelOption,
        resumeToken: String?,
        persona: CompanionPersona,
        expressiveVoice: Boolean,
        customPersonaPrompt: String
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

        return try {
            val liveModel = buildLiveModel(model, persona, expressiveVoice, customPersonaPrompt)
            val session = liveModel.connect()
            activeSession = session
            activeModel = model
            startReceiving(session, model.id)
            val token = resumeToken?.takeIf { it.isNotBlank() }
                ?: "live_${UUID.randomUUID().toString().take(8)}"
            _events.emit(LiveServerEvent.Connected)
            Result.success(token)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed connecting Live API session for ${model.id}", e)
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Unable to connect to ${model.id}."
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
        pcmPlayer.flush()
    }

    override suspend fun disconnect() {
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
