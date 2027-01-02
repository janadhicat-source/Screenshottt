package com.example.data.live

import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveVoiceOption
import com.example.data.model.ResponseLengthMode
import com.example.data.model.SpokenLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.merge

/**
 * Routes Live WebSocket sessions cleanly between:
 * - Direct Gemini Developer API WebSocket (`gemini-live-1` free-tier key mode)
 * - Firebase AI Logic Live API (`gemini-3.8-live` keyless App Check mode)
 */
class RoutedAiRepository(
    private val firebaseRepo: FirebaseLiveSessionRepository,
    private val directLiveRepo: DirectGeminiLiveRepository,
    pcmPlayer: PcmAudioPlayer
) : AiRepository {

    @Volatile
    private var activeDelegate: AiRepository = firebaseRepo

    override val isPlaceholderBackend: Boolean = false
    override val isConnected: Boolean
        get() = activeDelegate.isConnected
    override val isSpeakingAudio: StateFlow<Boolean> = pcmPlayer.isPlaying
    override val events: Flow<LiveServerEvent> = merge(firebaseRepo.events, directLiveRepo.events)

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
        val target: AiRepository = if (model.requiresDirectApiKey) {
            directLiveRepo
        } else {
            firebaseRepo
        }
        val other: AiRepository = if (target === directLiveRepo) firebaseRepo else directLiveRepo
        if (other.isConnected) {
            runCatching { other.disconnect() }
        }
        activeDelegate = target
        return target.connect(
            model = model,
            resumeToken = resumeToken,
            persona = persona,
            expressiveVoice = expressiveVoice,
            customPersonaPrompt = customPersonaPrompt,
            language = language,
            voiceOption = voiceOption,
            apiKeyOverride = apiKeyOverride,
            companionContextPrompt = companionContextPrompt,
            sinhalaTrainingPrompt = sinhalaTrainingPrompt,
            safetyBlockNone = safetyBlockNone,
            responseLengthMode = responseLengthMode
        )
    }

    override suspend fun sendTextTurn(prompt: String) = activeDelegate.sendTextTurn(prompt)

    override suspend fun sendSnapshotAndTextTurn(jpegBytes: ByteArray, prompt: String) =
        activeDelegate.sendSnapshotAndTextTurn(jpegBytes, prompt)

    override suspend fun sendToolResponses(results: List<LiveToolResult>) =
        activeDelegate.sendToolResponses(results)

    override suspend fun sendScreenFrame(jpegBytes: ByteArray, width: Int, height: Int) =
        activeDelegate.sendScreenFrame(jpegBytes, width, height)

    override suspend fun sendAudioChunk(pcm16kBytes: ByteArray) =
        activeDelegate.sendAudioChunk(pcm16kBytes)

    override fun setAudioMuted(muted: Boolean) {
        firebaseRepo.setAudioMuted(muted)
        directLiveRepo.setAudioMuted(muted)
    }

    override suspend fun interrupt() = activeDelegate.interrupt()

    override suspend fun disconnect() {
        if (firebaseRepo.isConnected) runCatching { firebaseRepo.disconnect() }
        if (directLiveRepo.isConnected) runCatching { directLiveRepo.disconnect() }
    }
}
