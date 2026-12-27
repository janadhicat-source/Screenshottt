package com.example.data.live

import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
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
 * Single real-time bidirectional interface for Gemini Live API WebSocket sessions.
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
        customPersonaPrompt: String = ""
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
