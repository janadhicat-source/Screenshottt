package com.example.data.live

import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveVoiceOption
import com.example.data.model.ResponseLengthMode
import com.example.data.model.SpokenLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class LiveToolCall(
    val id: String?,
    val name: String,
    val args: Map<String, String>
)

data class LiveToolResult(
    val id: String?,
    val name: String,
    val result: Map<String, String>
)

sealed interface LiveServerEvent {
    data object Connected : LiveServerEvent
    data class InputTranscript(val text: String) : LiveServerEvent
    data class OutputTranscriptDelta(val delta: String) : LiveServerEvent
    data class ToolCalls(val calls: List<LiveToolCall>) : LiveServerEvent
    data class TurnComplete(val modelId: String) : LiveServerEvent
    data object Interrupted : LiveServerEvent
    data class GoAway(val reason: String) : LiveServerEvent
    data class Error(val message: String, val isTransient: Boolean) : LiveServerEvent
    data object Disconnected : LiveServerEvent
}

/**
 * Single real-time bidirectional interface for Gemini Live API WebSocket sessions
 * (supports both Firebase AI Logic Live models and direct free-tier Gemini Live 1).
 */
interface AiRepository {
    val isPlaceholderBackend: Boolean
    val isConnected: Boolean
    val isSpeakingAudio: StateFlow<Boolean>
    val events: Flow<LiveServerEvent>

    suspend fun connect(
        model: LiveModelOption,
        resumeToken: String?,
        persona: CompanionPersona = CompanionPersona.ASSISTANT,
        expressiveVoice: Boolean = true,
        customPersonaPrompt: String = "",
        language: SpokenLanguage = SpokenLanguage.BILINGUAL,
        voiceOption: LiveVoiceOption = LiveVoiceOption.LEDA,
        apiKeyOverride: String = "",
        companionContextPrompt: String = "",
        sinhalaTrainingPrompt: String = "",
        safetyBlockNone: Boolean = true,
        responseLengthMode: ResponseLengthMode = ResponseLengthMode.LONG_IMMERSIVE
    ): Result<String>

    suspend fun sendTextTurn(prompt: String)

    suspend fun sendSnapshotAndTextTurn(
        jpegBytes: ByteArray,
        prompt: String
    )

    suspend fun sendToolResponses(results: List<LiveToolResult>)

    suspend fun sendScreenFrame(
        jpegBytes: ByteArray,
        width: Int,
        height: Int
    )

    suspend fun sendAudioChunk(pcm16kBytes: ByteArray)

    fun setAudioMuted(muted: Boolean)

    suspend fun interrupt()

    suspend fun disconnect()
}
