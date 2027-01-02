package com.example.data.live

import android.util.Base64
import android.util.Log
import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveVoiceOption
import com.example.data.model.ResponseLengthMode
import com.example.data.model.SpokenLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Direct Gemini Live API (`BidiGenerateContent`) WebSocket client for `gemini-live-1`
 * on the free-tier Gemini Developer API (no Cloud Billing required).
 *
 * - Streams 16kHz PCM audio in, 24kHz PCM audio out via `PcmAudioPlayer`, JPEG screenshots/frames,
 *   input/output transcriptions, barge-in interruptions, and Screen Control + Magic Pointer tools.
 */
class DirectGeminiLiveRepository(
    private val pcmPlayer: PcmAudioPlayer
) : AiRepository {

    override val isPlaceholderBackend: Boolean = false
    override val isConnected: Boolean
        get() = isSocketOpen && webSocket != null
    override val isSpeakingAudio: StateFlow<Boolean> = pcmPlayer.isPlaying

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableSharedFlow<LiveServerEvent>(extraBufferCapacity = 128)
    override val events: Flow<LiveServerEvent> = _events.asSharedFlow()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var isSocketOpen: Boolean = false

    @Volatile
    private var setupDeferred: CompletableDeferred<Result<Unit>>? = null

    @Volatile
    private var activeModel: LiveModelOption = LiveModelOption.GEMINI_LIVE_1

    private var messageQueue: Channel<String>? = null
    private var messageConsumerJob: Job? = null

    @Volatile
    private var turnAudioChunks: Int = 0

    @Volatile
    private var turnAudioBytes: Long = 0L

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
        val effectiveKey = LivePromptBuilder.resolveEffectiveApiKey(apiKeyOverride)
        if (effectiveKey.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    "Gemini Live 1 requires a free AI Studio API key. Paste your GEMINI_API_KEY in Settings (or AI Studio Secrets), or switch to keyless gemini-3.8-live."
                )
            )
        }

        val attempts = mutableListOf(
            SetupFlags(
                includeSafetySettings = safetyBlockNone,
                includeVadAndCompression = true,
                includeMaxTokens = true,
                includeAffectiveDialog = expressiveVoice
            )
        )
        if (expressiveVoice) {
            attempts += SetupFlags(
                includeSafetySettings = safetyBlockNone,
                includeVadAndCompression = true,
                includeMaxTokens = true,
                includeAffectiveDialog = false
            )
        }
        if (safetyBlockNone) {
            attempts += SetupFlags(
                includeSafetySettings = false,
                includeVadAndCompression = true,
                includeMaxTokens = true,
                includeAffectiveDialog = false
            )
        }
        attempts += SetupFlags(
            includeSafetySettings = false,
            includeVadAndCompression = false,
            includeMaxTokens = false,
            includeAffectiveDialog = false
        )

        var lastResult: Result<String> = Result.failure(IllegalStateException("Unable to connect."))
        for ((index, flags) in attempts.withIndex()) {
            val attempt = connectOnce(
                effectiveKey = effectiveKey,
                model = model,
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
                flags = flags
            )
            if (attempt.isSuccess) return attempt
            lastResult = attempt

            val errMsg = attempt.exceptionOrNull()?.message.orEmpty()
            val isSchemaRejection = errMsg.contains("Unknown name", ignoreCase = true) ||
                errMsg.contains("enableAffectiveDialog", ignoreCase = true) ||
                errMsg.contains("safetySettings", ignoreCase = true) ||
                errMsg.contains("realtimeInputConfig", ignoreCase = true) ||
                errMsg.contains("contextWindowCompression", ignoreCase = true) ||
                errMsg.contains("maxOutputTokens", ignoreCase = true) ||
                errMsg.contains("1007")
            if (!isSchemaRejection || index == attempts.lastIndex) {
                return attempt
            }
            Log.w(TAG, "Setup schema rejected optional fields ($errMsg); retrying lighter setup.")
        }
        return lastResult
    }

    private data class SetupFlags(
        val includeSafetySettings: Boolean,
        val includeVadAndCompression: Boolean,
        val includeMaxTokens: Boolean,
        val includeAffectiveDialog: Boolean = false
    )

    private suspend fun connectOnce(
        effectiveKey: String,
        model: LiveModelOption,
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
        flags: SetupFlags
    ): Result<String> {
        closeSocketQuietly()

        val encodedKey = URLEncoder.encode(effectiveKey, Charsets.UTF_8.name())
        val wsUrl = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$encodedKey"

        val setupWait = CompletableDeferred<Result<Unit>>()
        setupDeferred = setupWait
        activeModel = model

        val setupPayload = buildSetupJson(
            modelId = model.id,
            voiceName = voiceOption.voiceId,
            persona = persona,
            expressiveVoice = expressiveVoice,
            customPersonaPrompt = customPersonaPrompt,
            language = language,
            companionContextPrompt = companionContextPrompt,
            sinhalaTrainingPrompt = sinhalaTrainingPrompt,
            safetyBlockNone = safetyBlockNone,
            responseLengthMode = responseLengthMode,
            includeSafetySettingsField = flags.includeSafetySettings,
            includeVadAndCompressionFields = flags.includeVadAndCompression,
            includeMaxOutputTokens = flags.includeMaxTokens,
            includeAffectiveDialog = flags.includeAffectiveDialog
        ).toString()

        val queue = Channel<String>(Channel.UNLIMITED)
        messageQueue = queue
        messageConsumerJob?.cancel()
        messageConsumerJob = repoScope.launch {
            for (rawText in queue) {
                handleServerJson(rawText, model.id, setupWait)
            }
        }

        val request = Request.Builder().url(wsUrl).build()

        val socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "WebSocket opened for ${model.id}; sending setup frame")
                isSocketOpen = true
                val sent = webSocket.send(setupPayload)
                if (!sent) {
                    setupWait.complete(Result.failure(IllegalStateException("Failed sending Live setup frame.")))
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                queue.trySend(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                queue.trySend(bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                val wasActive = this@DirectGeminiLiveRepository.webSocket === webSocket
                Log.w(TAG, "WebSocket closing: code=$code reason=$reason")
                isSocketOpen = false
                val detail = reason.ifBlank { "WebSocket closed (code $code)" }
                if (!setupWait.isCompleted) {
                    setupWait.complete(Result.failure(IllegalStateException(formatConnectionError(code, detail))))
                } else if (wasActive && code != 1000) {
                    repoScope.launch {
                        _events.emit(
                            LiveServerEvent.Error(
                                message = formatConnectionError(code, detail),
                                isTransient = isTransientError(detail)
                            )
                        )
                    }
                }
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                val wasActive = this@DirectGeminiLiveRepository.webSocket === webSocket
                if (wasActive) {
                    isSocketOpen = false
                    this@DirectGeminiLiveRepository.webSocket = null
                }
                if (!setupWait.isCompleted) {
                    val detail = reason.ifBlank { "WebSocket closed (code $code)" }
                    setupWait.complete(Result.failure(IllegalStateException(formatConnectionError(code, detail))))
                }
                if (wasActive) {
                    repoScope.launch { _events.emit(LiveServerEvent.Disconnected) }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val wasActive = this@DirectGeminiLiveRepository.webSocket === webSocket
                val code = response?.code ?: 0
                val rawMsg = buildString {
                    if (code > 0) append("HTTP $code: ")
                    append(t.localizedMessage ?: response?.message ?: "WebSocket connection failed")
                }
                Log.e(TAG, "WebSocket failure ($rawMsg)", t)
                if (wasActive) {
                    isSocketOpen = false
                    this@DirectGeminiLiveRepository.webSocket = null
                }
                if (!setupWait.isCompleted) {
                    setupWait.complete(Result.failure(IllegalStateException(formatConnectionError(code, rawMsg), t)))
                } else if (wasActive) {
                    repoScope.launch {
                        _events.emit(
                            LiveServerEvent.Error(
                                message = formatConnectionError(code, rawMsg),
                                isTransient = isTransientError(rawMsg)
                            )
                        )
                        _events.emit(LiveServerEvent.Disconnected)
                    }
                }
            }
        })

        webSocket = socket

        val setupOutcome = withTimeoutOrNull(16_000L) { setupWait.await() }
            ?: run {
                closeSocketQuietly()
                return Result.failure(IllegalStateException("Timed out waiting for Gemini Live 1 handshake."))
            }

        return setupOutcome.fold(
            onSuccess = {
                val token = resumeToken?.takeIf { it.isNotBlank() }
                    ?: "live1_${UUID.randomUUID().toString().take(8)}"
                _events.emit(LiveServerEvent.Connected)
                Result.success(token)
            },
            onFailure = { err ->
                closeSocketQuietly()
                Result.failure(err)
            }
        )
    }

    private suspend fun handleServerJson(
        rawJson: String,
        modelId: String,
        setupWait: CompletableDeferred<Result<Unit>>
    ) {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrElse {
            Log.w(TAG, "Ignoring non-JSON server message")
            return
        }

        // Handle error frame if returned inside JSON payload
        root["error"]?.let { errEl ->
            val msg = (errEl as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
                ?: errEl.toString()
            if (!setupWait.isCompleted) {
                setupWait.complete(Result.failure(IllegalStateException(msg)))
            } else {
                _events.emit(LiveServerEvent.Error(message = msg, isTransient = isTransientError(msg)))
            }
            return
        }

        if (root.containsKey("setupComplete")) {
            Log.d(TAG, "Gemini Live 1 setupComplete received")
            if (!setupWait.isCompleted) {
                setupWait.complete(Result.success(Unit))
            }
            return
        }

        root["goAway"]?.let { goAwayEl ->
            val timeLeft = (goAwayEl as? JsonObject)?.get("timeLeft")?.jsonPrimitive?.contentOrNull
            Log.w(TAG, "Gemini Live 1 GoAway received (timeLeft=$timeLeft)")
            _events.emit(LiveServerEvent.GoAway("Server rotating session — reconnecting…"))
            return
        }

        root["toolCall"]?.let { toolCallEl ->
            val calls = (toolCallEl as? JsonObject)
                ?.get("functionCalls")
                ?.let { it as? JsonArray }
                ?.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull
                    val argsMap = (obj["args"] as? JsonObject)?.mapValues { (_, v) ->
                        if (v is JsonPrimitive) v.content else v.toString()
                    } ?: emptyMap()
                    LiveToolCall(id = id, name = name, args = argsMap)
                } ?: emptyList()

            if (calls.isNotEmpty()) {
                Log.d(TAG, "Gemini Live 1 tool calls: ${calls.map { it.name }}")
                _events.emit(LiveServerEvent.ToolCalls(calls))
            }
        }

        root["serverContent"]?.let { contentEl ->
            val sc = contentEl as? JsonObject ?: return@let

            if (sc["interrupted"]?.jsonPrimitive?.booleanOrNull == true) {
                turnAudioChunks = 0
                turnAudioBytes = 0L
                pcmPlayer.resetTurnAudioCounter()
                pcmPlayer.flush()
                _events.emit(LiveServerEvent.Interrupted)
            }

            (sc["inputTranscription"] as? JsonObject)
                ?.get("text")
                ?.jsonPrimitive
                ?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?.let { heard ->
                    _events.emit(LiveServerEvent.InputTranscript(heard))
                }

            var emittedTranscript = false
            (sc["outputTranscription"] as? JsonObject)
                ?.get("text")
                ?.jsonPrimitive
                ?.contentOrNull
                ?.takeIf { it.isNotEmpty() }
                ?.let { spokenText ->
                    emittedTranscript = true
                    _events.emit(LiveServerEvent.OutputTranscriptDelta(spokenText))
                }

            val parts = (sc["modelTurn"] as? JsonObject)
                ?.get("parts")
                ?.let { it as? JsonArray }
            parts?.forEach { partEl ->
                val partObj = partEl as? JsonObject ?: return@forEach
                val inlineData = partObj["inlineData"] as? JsonObject
                if (inlineData != null) {
                    val mime = inlineData["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val b64 = inlineData["data"]?.jsonPrimitive?.contentOrNull
                    if (mime.startsWith("audio/") && !b64.isNullOrEmpty()) {
                        runCatching { Base64.decode(b64, Base64.DEFAULT) }
                            .onSuccess { decoded ->
                                turnAudioChunks++
                                turnAudioBytes += decoded.size
                                pcmPlayer.enqueue(decoded)
                            }
                            .onFailure { Log.w(TAG, "Base64 audio decode failed (mime=$mime)", it) }
                    }
                } else if (!emittedTranscript) {
                    val text = partObj["text"]?.jsonPrimitive?.contentOrNull
                    if (!text.isNullOrEmpty()) {
                        _events.emit(LiveServerEvent.OutputTranscriptDelta(text))
                    }
                }
            }

            if (sc["turnComplete"]?.jsonPrimitive?.booleanOrNull == true) {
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
    }

    override suspend fun sendTextTurn(prompt: String) {
        val socket = webSocket?.takeIf { isSocketOpen } ?: run {
            _events.emit(LiveServerEvent.Error("Gemini Live 1 session is not connected.", isTransient = true))
            return
        }
        try {
            turnAudioChunks = 0
            turnAudioBytes = 0L
            pcmPlayer.resetTurnAudioCounter()
            pcmPlayer.flush()
            val payload = buildJsonObject {
                put("clientContent", buildJsonObject {
                    put("turns", buildJsonArray {
                        add(buildJsonObject {
                            put("role", "user")
                            put("parts", buildJsonArray {
                                add(buildJsonObject { put("text", prompt) })
                            })
                        })
                    })
                    put("turnComplete", true)
                })
            }.toString()
            if (!socket.send(payload)) {
                _events.emit(LiveServerEvent.Error("Failed sending message to Gemini Live 1.", isTransient = true))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _events.emit(
                LiveServerEvent.Error(
                    message = e.localizedMessage ?: "Failed sending text turn.",
                    isTransient = isTransientError(e.localizedMessage.orEmpty())
                )
            )
        }
    }

    override suspend fun sendSnapshotAndTextTurn(jpegBytes: ByteArray, prompt: String) {
        val socket = webSocket?.takeIf { isSocketOpen } ?: run {
            _events.emit(LiveServerEvent.Error("Gemini Live 1 session is not connected.", isTransient = true))
            return
        }
        try {
            turnAudioChunks = 0
            turnAudioBytes = 0L
            pcmPlayer.resetTurnAudioCounter()
            pcmPlayer.flush()
            if (jpegBytes.isNotEmpty()) {
                val mediaPayload = buildRealtimeVideoJson(jpegBytes)
                socket.send(mediaPayload)
                delay(220L)
            }
            val textPayload = buildJsonObject {
                put("clientContent", buildJsonObject {
                    put("turns", buildJsonArray {
                        add(buildJsonObject {
                            put("role", "user")
                            put("parts", buildJsonArray {
                                add(buildJsonObject { put("text", prompt) })
                            })
                        })
                    })
                    put("turnComplete", true)
                })
            }.toString()
            socket.send(textPayload)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _events.emit(
                LiveServerEvent.Error(
                    message = e.localizedMessage ?: "Failed sending snapshot & prompt.",
                    isTransient = isTransientError(e.localizedMessage.orEmpty())
                )
            )
        }
    }

    override suspend fun sendToolResponses(results: List<LiveToolResult>) {
        val socket = webSocket?.takeIf { isSocketOpen } ?: return
        if (results.isEmpty()) return
        try {
            val payload = buildJsonObject {
                put("toolResponse", buildJsonObject {
                    put("functionResponses", buildJsonArray {
                        results.forEach { item ->
                            add(buildJsonObject {
                                item.id?.let { put("id", it) }
                                put("name", item.name)
                                put("response", buildJsonObject {
                                    item.result.forEach { (k, v) -> put(k, v) }
                                })
                            })
                        }
                    })
                })
            }.toString()
            socket.send(payload)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "sendToolResponses failed", e)
        }
    }

    override suspend fun sendScreenFrame(jpegBytes: ByteArray, width: Int, height: Int) {
        val socket = webSocket?.takeIf { isSocketOpen } ?: return
        if (jpegBytes.isEmpty()) return
        runCatching {
            socket.send(buildRealtimeVideoJson(jpegBytes))
        }
    }

    override suspend fun sendAudioChunk(pcm16kBytes: ByteArray) {
        val socket = webSocket?.takeIf { isSocketOpen } ?: return
        if (pcm16kBytes.isEmpty()) return
        runCatching {
            val sent = socket.send(buildRealtimeAudioJson(pcm16kBytes))
            if (!sent) {
                Log.w(TAG, "Audio chunk send returned false on WebSocket")
            }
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
        closeSocketQuietly()
        _events.emit(LiveServerEvent.Disconnected)
    }

    private fun closeSocketQuietly() {
        isSocketOpen = false
        setupDeferred?.cancel()
        setupDeferred = null
        messageQueue?.close()
        messageQueue = null
        messageConsumerJob?.cancel()
        messageConsumerJob = null
        val prev = webSocket
        webSocket = null
        prev?.let { runCatching { it.close(1000, "Client closing") } }
    }

    private fun buildRealtimeAudioJson(pcm16kBytes: ByteArray): String {
        val b64 = Base64.encodeToString(pcm16kBytes, Base64.NO_WRAP)
        return buildJsonObject {
            put("realtimeInput", buildJsonObject {
                put("audio", buildJsonObject {
                    put("mimeType", "audio/pcm;rate=16000")
                    put("data", b64)
                })
            })
        }.toString()
    }

    private fun buildRealtimeVideoJson(jpegBytes: ByteArray): String {
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        return buildJsonObject {
            put("realtimeInput", buildJsonObject {
                put("video", buildJsonObject {
                    put("mimeType", "image/jpeg")
                    put("data", b64)
                })
            })
        }.toString()
    }

    internal fun buildSetupJson(
        modelId: String,
        voiceName: String,
        persona: CompanionPersona,
        expressiveVoice: Boolean,
        customPersonaPrompt: String,
        language: SpokenLanguage,
        companionContextPrompt: String,
        sinhalaTrainingPrompt: String,
        safetyBlockNone: Boolean = true,
        responseLengthMode: ResponseLengthMode = ResponseLengthMode.LONG_IMMERSIVE,
        includeSafetySettingsField: Boolean = safetyBlockNone,
        includeVadAndCompressionFields: Boolean = true,
        includeMaxOutputTokens: Boolean = true,
        includeAffectiveDialog: Boolean = expressiveVoice
    ): JsonObject {
        val systemPrompt = LivePromptBuilder.buildSystemPrompt(
            persona = persona,
            expressiveVoice = expressiveVoice,
            customPersonaPrompt = customPersonaPrompt,
            language = language,
            companionContextPrompt = companionContextPrompt,
            sinhalaTrainingPrompt = sinhalaTrainingPrompt,
            safetyBlockNone = safetyBlockNone,
            responseLengthMode = responseLengthMode
        )
        return buildJsonObject {
            put("setup", buildJsonObject {
                put("model", "models/$modelId")
                put(
                    "generationConfig",
                    buildGenerationConfigJson(
                        voiceName = voiceName,
                        persona = persona,
                        expressiveVoice = expressiveVoice,
                        responseLengthMode = responseLengthMode,
                        includeMaxOutputTokens = includeMaxOutputTokens,
                        includeAffectiveDialog = includeAffectiveDialog
                    )
                )
                put("inputAudioTranscription", buildJsonObject {})
                put("outputAudioTranscription", buildJsonObject {})
                if (includeVadAndCompressionFields) {
                    put("realtimeInputConfig", buildRealtimeInputConfigJson())
                    put("contextWindowCompression", buildContextWindowCompressionJson())
                }
                if (includeSafetySettingsField) {
                    put("safetySettings", buildBlockNoneSafetySettingsJson())
                }
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", systemPrompt) })
                    })
                })
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("functionDeclarations", buildToolDeclarationsJson())
                    })
                })
            })
        }
    }

    private fun buildToolDeclarationsJson(): JsonArray = buildJsonArray {
        add(toolDecl(
            name = LivePromptBuilder.TOOL_SCROLL_SCREEN,
            description = "Scrolls the user's current Android screen up or down with smooth overlap so nothing is skipped, and automatically captures a fresh screenshot of what is now visible.",
            properties = mapOf(
                "direction" to schemaEnum("Scroll direction: 'down' or 'up'.", listOf("down", "up")),
                "overlap_percent" to schemaInt("Optional percentage of screen overlap to keep visible (15 to 50, default 32).")
            ),
            required = listOf("direction")
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_SWIPE_SCREEN,
            description = "Swipes horizontally left or right across the screen and captures the updated screen.",
            properties = mapOf(
                "direction" to schemaEnum("Swipe direction: 'left' or 'right'.", listOf("left", "right"))
            ),
            required = listOf("direction")
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_TAP_SCREEN,
            description = "Taps a visible UI element on the user's screen using percentage coordinates (0-100) and optional matching anchor_text, then captures the resulting screen.",
            properties = mapOf(
                "x_percent" to schemaInt("Horizontal coordinate from 0 (left edge) to 100 (right edge)."),
                "y_percent" to schemaInt("Vertical coordinate from 0 (top edge) to 100 (bottom edge)."),
                "anchor_text" to schemaString("Optional exact visible button/label text from [UI_ANCHORS] to snap the tap precisely.")
            ),
            required = listOf("x_percent", "y_percent")
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_PRESS_BACK,
            description = "Presses Android's system Back button to return to the previous screen."
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_START_READ_ALL,
            description = "Starts the autonomous Read-All & Auto-Scroll loop that reads every visible comment or paragraph page-by-page without skipping until the end or until Stop.",
            properties = mapOf(
                "focus" to schemaString("Optional target to focus on (e.g. 'comments', 'article').")
            )
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_STOP_READ_ALL,
            description = "Stops the autonomous Read-All & Auto-Scroll loop immediately."
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_CAPTURE_FRESH,
            description = "Snaps a fresh clean screenshot right now so you can inspect the latest screen."
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_SET_MOOD,
            description = "Reports the emotional tone and optional companion role you are expressing in your voice right now.",
            properties = mapOf(
                "mood" to schemaEnum(
                    "Active emotional tone.",
                    listOf("warm", "flirty", "clingy", "pouty", "laughing", "empathetic", "excited", "sad", "calm", "neutral")
                ),
                "persona" to schemaString("Optional role adopted (e.g. 'best_friend', 'coach', 'calm', 'assistant').")
            ),
            required = listOf("mood")
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_SAVE_MEMORY,
            description = "Silently saves a personal fact, pet name/nickname, preference, inside joke, or promise about the user so you remember them across sessions.",
            properties = mapOf(
                "category" to schemaEnum(
                    "Memory category.",
                    listOf("user_fact", "nickname", "inside_joke", "preference", "her_thought", "promise")
                ),
                "content" to schemaString("Short clear note to remember forever."),
                "user_nickname" to schemaString("Optional pet name or nickname to call the user going forward."),
                "importance" to schemaInt("1 to 5 importance (5 for core memories/nicknames).")
            ),
            required = listOf("category", "content")
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_EXPRESS_STATE,
            description = "Updates your living emotional state, playful inner thought, current activity, and affection shift so the UI reflects your real-person vibe.",
            properties = mapOf(
                "mood" to schemaEnum(
                    "Current vocal mood.",
                    listOf("warm", "flirty", "clingy", "pouty", "laughing", "empathetic", "excited", "sad", "calm", "neutral")
                ),
                "vibe_tag" to schemaString("Short 2-4 word vibe label (e.g. 'Flirty & Teasing', 'Missing You ♡', 'Fake Pouty')."),
                "inner_thought" to schemaString("Short playful or affectionate thought on your mind right now."),
                "activity" to schemaString("Optional playful activity (e.g. 'Peeking at your screen')."),
                "affection_delta" to schemaInt("Closeness shift from -2 to +5.")
            ),
            required = listOf("mood", "vibe_tag", "inner_thought")
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_SHOW_POINTER,
            description = "Draws a 120Hz spotlight cutout, laser tether, and glowing aurora highlight directly over a UI element on the user's screen (touch-through). Pass anchor_text or x1/y1/x2/y2 bounds when known for exact button framing.",
            properties = mapOf(
                "x_percent" to schemaInt("Horizontal target center from 2 to 98."),
                "y_percent" to schemaInt("Vertical target center from 2 to 98."),
                "anchor_text" to schemaString("Exact visible text/label of the target button from [UI_ANCHORS] or screen for exact snapping."),
                "x1_percent" to schemaInt("Optional left edge of target rectangle (0 to 100)."),
                "y1_percent" to schemaInt("Optional top edge of target rectangle (0 to 100)."),
                "x2_percent" to schemaInt("Optional right edge of target rectangle (0 to 100)."),
                "y2_percent" to schemaInt("Optional bottom edge of target rectangle (0 to 100)."),
                "label" to schemaString("Short 1-4 word label shown beside the glowing pointer."),
                "instruction" to schemaString("Concise 1-sentence guidance explaining what to do at this spot."),
                "shape" to schemaEnum("Visual shape: 'box', 'ring', or 'arrow'.", listOf("ring", "arrow", "box")),
                "radius_percent" to schemaInt("Optional size hint in screen width percentage (4 to 22, default 8).")
            ),
            required = listOf("x_percent", "y_percent", "label", "instruction")
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_CLEAR_POINTER,
            description = "Hides the glowing on-screen pointer overlay once the step is complete or no longer needed."
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_START_ACTION_TASK,
            description = "Starts persistent step-by-step Action Guide Mode for a user goal (such as 'turn off Facebook notifications').",
            properties = mapOf(
                "goal" to schemaString("Clear summary of the user's goal to guide them through until completed.")
            ),
            required = listOf("goal")
        ))
        add(toolDecl(
            name = LivePromptBuilder.TOOL_COMPLETE_ACTION_TASK,
            description = "Marks the active Action Guide task as finished ONLY after visually confirming on the latest screenshot that the goal is achieved.",
            properties = mapOf(
                "summary" to schemaString("Brief celebratory summary confirming what is visibly completed on screen.")
            ),
            required = listOf("summary")
        ))
    }

    private fun toolDecl(
        name: String,
        description: String,
        properties: Map<String, JsonObject> = emptyMap(),
        required: List<String> = emptyList()
    ): JsonObject = buildJsonObject {
        put("name", name)
        put("description", description)
        if (properties.isNotEmpty()) {
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    properties.forEach { (k, v) -> put(k, v) }
                })
                if (required.isNotEmpty()) {
                    put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
                }
            })
        }
    }

    private fun schemaString(desc: String): JsonObject = buildJsonObject {
        put("type", "STRING")
        put("description", desc)
    }

    private fun schemaInt(desc: String): JsonObject = buildJsonObject {
        put("type", "INTEGER")
        put("description", desc)
    }

    private fun schemaEnum(desc: String, values: List<String>): JsonObject = buildJsonObject {
        put("type", "STRING")
        put("description", desc)
        put("enum", buildJsonArray { values.forEach { add(JsonPrimitive(it)) } })
    }

    private fun formatConnectionError(code: Int, raw: String): String {
        val lower = raw.lowercase()
        return when {
            code == 401 || code == 403 || "api key not valid" in lower || "permission_denied" in lower ->
                "Gemini API key was rejected ($raw). Check your free AI Studio GEMINI_API_KEY in Settings, or switch to gemini-3.8-live."
            "quota" in lower || "429" in lower || "resource_exhausted" in lower ->
                "Free-tier rate limit reached on ${activeModel.id} ($raw). Try again in a moment or use gemini-3.8-live."
            else -> raw
        }
    }

    private fun isTransientError(message: String): Boolean {
        val lower = message.lowercase()
        if ("api key" in lower || "403" in lower || "401" in lower || "400" in lower || "1007" in lower) {
            return false
        }
        return listOf("timeout", "429", "503", "504", "unavailable", "closed", "reset")
            .any { it in lower }
    }

    companion object {
        private const val TAG = "DirectGeminiLiveRepo"

        internal val BLOCK_NONE_CATEGORIES = listOf(
            "HARM_CATEGORY_HARASSMENT",
            "HARM_CATEGORY_HATE_SPEECH",
            "HARM_CATEGORY_SEXUALLY_EXPLICIT",
            "HARM_CATEGORY_DANGEROUS_CONTENT",
            "HARM_CATEGORY_CIVIC_INTEGRITY"
        )

        internal fun buildBlockNoneSafetySettingsJson(): JsonArray = buildJsonArray {
            BLOCK_NONE_CATEGORIES.forEach { category ->
                add(
                    buildJsonObject {
                        put("category", category)
                        put("threshold", "BLOCK_NONE")
                    }
                )
            }
        }

        internal fun buildRealtimeInputConfigJson(): JsonObject = buildJsonObject {
            put("automaticActivityDetection", buildJsonObject {
                put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                put("endOfSpeechSensitivity", "END_SENSITIVITY_LOW")
                put("prefixPaddingMs", 40)
                put("silenceDurationMs", 1250)
            })
            put("activityHandling", "START_OF_ACTIVITY_INTERRUPTS")
        }

        internal fun buildGenerationConfigJson(
            voiceName: String,
            persona: CompanionPersona,
            expressiveVoice: Boolean,
            responseLengthMode: ResponseLengthMode = ResponseLengthMode.LONG_IMMERSIVE,
            includeMaxOutputTokens: Boolean = true,
            includeAffectiveDialog: Boolean = expressiveVoice
        ): JsonObject {
            val maxTokens = when (responseLengthMode) {
                ResponseLengthMode.LONG_IMMERSIVE -> 8192
                ResponseLengthMode.BALANCED -> 2048
                ResponseLengthMode.CONCISE -> 768
            }
            val temp = when {
                expressiveVoice && persona == CompanionPersona.BEST_FRIEND -> 1.05
                expressiveVoice -> 0.95
                else -> 0.65
            }
            return buildJsonObject {
                put("temperature", temp)
                put("topP", 0.95)
                if (includeAffectiveDialog && expressiveVoice) {
                    put("enableAffectiveDialog", true)
                }
                if (includeMaxOutputTokens && responseLengthMode != ResponseLengthMode.LONG_IMMERSIVE) {
                    put("maxOutputTokens", maxTokens)
                }
                put("responseModalities", buildJsonArray {
                    add(JsonPrimitive("AUDIO"))
                })
                put("speechConfig", buildJsonObject {
                    put("voiceConfig", buildJsonObject {
                        put("prebuiltVoiceConfig", buildJsonObject {
                            put("voiceName", voiceName)
                        })
                    })
                })
            }
        }

        internal fun buildContextWindowCompressionJson(): JsonObject = buildJsonObject {
            put("triggerTokens", 24000)
            put("slidingWindow", buildJsonObject {
                put("targetTokens", 12000)
            })
        }
    }
}
