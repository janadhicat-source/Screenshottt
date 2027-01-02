package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.live.LiveSessionManager
import com.example.data.local.PreferencesManager
import com.example.data.local.SessionRepository
import com.example.data.model.AppSettings
import com.example.data.model.CaptureMode
import com.example.data.model.ChatMessage
import com.example.data.model.CompanionMemory
import com.example.data.model.CompanionMemoryCategory
import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveSessionSnapshot
import com.example.data.model.LiveVoiceOption
import com.example.data.model.ResponseLengthMode
import com.example.data.model.SessionSummary
import com.example.data.model.SinhalaPhraseEntry
import com.example.data.model.SpokenLanguage
import com.example.data.model.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val sessionManager: LiveSessionManager,
    private val sessionRepository: SessionRepository,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    val liveSnapshot: StateFlow<LiveSessionSnapshot> = sessionManager.snapshot
    val settings: StateFlow<AppSettings> = sessionManager.settings

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    val sessions: StateFlow<List<SessionSummary>> = combine(
        sessionRepository.observeSessions(),
        _historyQuery
    ) { allSessions, query ->
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) {
            allSessions
        } else {
            allSessions.filter {
                it.title.lowercase().contains(trimmed) ||
                    it.modelId.lowercase().contains(trimmed) ||
                    it.resumeToken.lowercase().contains(trimmed)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _selectedSessionId = MutableStateFlow<Long?>(null)
    val selectedSessionId: StateFlow<Long?> = _selectedSessionId.asStateFlow()

    val selectedSessionMessages: StateFlow<List<ChatMessage>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else sessionRepository.observeMessages(id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val memories: StateFlow<List<CompanionMemory>> = sessionRepository.observeMemories()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val customSinhalaPhrases: StateFlow<List<SinhalaPhraseEntry>> =
        sessionRepository.observeCustomSinhalaPhrases()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    fun sendPrompt(text: String) = sessionManager.sendPrompt(text)
    fun startAutoRead() = sessionManager.startAutoRead()
    fun stopAutoRead() = sessionManager.stopAutoRead()
    fun performManualGesture(command: String) = sessionManager.performManualGesture(command)
    fun startSession() = sessionManager.startSession()
    fun startNewSession() = sessionManager.startNewSession()
    fun startMic() = sessionManager.startMic()
    fun stopMic() = sessionManager.stopMic()
    fun interrupt() {
        if (liveSnapshot.value.isAutoReading) {
            sessionManager.stopAutoRead(announce = true)
        }
        sessionManager.interruptCurrentTurn(recordInterruption = true)
    }
    fun reconnect(useFallback: Boolean = false) = sessionManager.reconnectWithResumption(useFallback)
    fun disconnectAll() = sessionManager.disconnectAll()
    fun toggleMute() = sessionManager.toggleMute()
    fun toggleVoiceOutput() = sessionManager.toggleVoiceOutput()
    fun togglePrivacyShield() = sessionManager.togglePrivacyShield()
    fun replayVoice(text: String) = sessionManager.replayMessageVoice(text)
    fun dismissNotice() = sessionManager.dismissNotice()
    fun showStatusNotice(message: String) = sessionManager.showStatusNotice(message)
    fun switchPrimaryModel(model: LiveModelOption) = sessionManager.switchPrimaryModel(model)
    fun switchPersona(persona: CompanionPersona, customPrompt: String? = null) =
        sessionManager.switchPersona(persona, customPrompt)
    fun setExpressiveVoiceEnabled(enabled: Boolean) =
        sessionManager.setExpressiveVoiceEnabled(enabled)
    fun setSafetyBlockNone(enabled: Boolean) =
        sessionManager.setSafetyBlockNone(enabled)
    fun setResponseLengthMode(mode: ResponseLengthMode) =
        sessionManager.setResponseLengthMode(mode)
    fun setEchoGuardEnabled(enabled: Boolean) =
        sessionManager.setEchoGuardEnabled(enabled)
    fun switchLanguage(language: SpokenLanguage) =
        sessionManager.switchLanguage(language)
    fun switchLive1Voice(voice: LiveVoiceOption) =
        sessionManager.switchLive1Voice(voice)
    fun saveGeminiApiKey(apiKey: String) =
        sessionManager.saveGeminiApiKey(apiKey)
    fun onDebugTokenUpdated() = sessionManager.onDebugTokenUpdated()

    fun setActionModeEnabled(enabled: Boolean) = sessionManager.setActionModeEnabled(enabled)
    fun startActionTask(goal: String) = sessionManager.startActionTask(goal, sendKickoffTurn = true)
    fun stopActionTask() = sessionManager.stopActionTask(announce = true)
    fun toggleMagicPointerPreview() = sessionManager.toggleMagicPointerPreview()
    fun setActionCheckIntervalSec(seconds: Int) = sessionManager.setActionCheckIntervalSec(seconds)
    fun setActionNudgeIntervalSec(seconds: Int) = sessionManager.setActionNudgeIntervalSec(seconds)

    fun pokeCompanion() = sessionManager.pokeCompanion()
    fun setCompanionName(name: String) = sessionManager.setCompanionName(name)
    fun setUserNickname(nickname: String) = sessionManager.setUserNickname(nickname)
    fun setClingyFlirtyEnabled(enabled: Boolean) = sessionManager.setClingyFlirtyEnabled(enabled)
    fun setProactiveReachOutEnabled(enabled: Boolean) = sessionManager.setProactiveReachOutEnabled(enabled)
    fun setProactiveIntervalSec(seconds: Int) = sessionManager.setProactiveIntervalSec(seconds)
    fun addManualMemory(category: CompanionMemoryCategory, content: String) =
        sessionManager.addManualMemory(category, content)
    fun deleteMemory(memoryId: Long) = sessionManager.deleteMemory(memoryId)
    fun clearAllMemories() = sessionManager.clearAllMemories()
    fun addCustomSinhalaPhrase(sinhala: String, singlish: String, meaning: String, note: String = "") =
        sessionManager.addCustomSinhalaPhrase(sinhala, singlish, meaning, note)
    fun deleteCustomSinhalaPhrase(phraseId: Long) = sessionManager.deleteCustomSinhalaPhrase(phraseId)

    fun setFallbackModel(model: LiveModelOption) {
        viewModelScope.launch { preferencesManager.setFallbackModel(model) }
    }

    fun setFrameRate(fps: Float) {
        viewModelScope.launch { preferencesManager.setFrameRateFps(fps) }
    }

    fun setJpegQuality(quality: Int) {
        viewModelScope.launch { preferencesManager.setJpegQuality(quality) }
    }

    fun setMaxFrameWidth(width: Int) {
        viewModelScope.launch { preferencesManager.setMaxFrameWidth(width) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { preferencesManager.setSpeechRate(rate) }
    }

    fun setAutoBubbleOnLeave(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoBubbleOnLeave(enabled) }
    }

    fun setIncludeTranscripts(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setIncludeTranscripts(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesManager.setThemeMode(mode) }
    }

    fun setCaptureMode(mode: CaptureMode) {
        viewModelScope.launch { preferencesManager.setCaptureMode(mode) }
    }

    fun setScrollOverlapPercent(percent: Int) {
        viewModelScope.launch { preferencesManager.setScrollOverlapPercent(percent) }
    }

    fun setHideOverlayDuringCapture(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setHideOverlayDuringCapture(enabled) }
    }

    fun setSpotlightOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setSpotlightOverlayEnabled(enabled) }
    }

    fun setVisualGridEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setVisualGridEnabled(enabled) }
    }

    fun updateHistoryQuery(query: String) {
        _historyQuery.value = query
    }

    fun selectSessionForPreview(sessionId: Long?) {
        _selectedSessionId.value = sessionId
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            if (_selectedSessionId.value == sessionId) {
                _selectedSessionId.value = null
            }
            sessionRepository.deleteSession(sessionId)
        }
    }

    fun clearAllSessions() {
        viewModelScope.launch {
            _selectedSessionId.value = null
            sessionRepository.clearAllSessions()
        }
    }

    class Factory(
        private val sessionManager: LiveSessionManager,
        private val sessionRepository: SessionRepository,
        private val preferencesManager: PreferencesManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(sessionManager, sessionRepository, preferencesManager) as T
        }
    }
}
