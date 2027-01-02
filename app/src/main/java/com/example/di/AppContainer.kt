package com.example.di

import android.content.Context
import com.example.data.live.AiRepository
import com.example.data.live.DirectGeminiLiveRepository
import com.example.data.live.FirebaseLiveSessionRepository
import com.example.data.live.LiveMicStreamer
import com.example.data.live.LiveSessionManager
import com.example.data.live.PcmAudioPlayer
import com.example.data.live.RoutedAiRepository
import com.example.data.live.VoiceOutputEngine
import com.example.data.local.PreferencesManager
import com.example.data.local.ScreenPulseDatabase
import com.example.data.local.SessionRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: ScreenPulseDatabase by lazy {
        ScreenPulseDatabase.getInstance(appContext)
    }

    val sessionRepository: SessionRepository by lazy {
        SessionRepository(database.sessionDao())
    }

    val preferencesManager: PreferencesManager by lazy {
        PreferencesManager(appContext)
    }

    val pcmAudioPlayer: PcmAudioPlayer by lazy {
        PcmAudioPlayer(appContext)
    }

    val liveMicStreamer: LiveMicStreamer by lazy {
        LiveMicStreamer()
    }

    val voiceOutputEngine: VoiceOutputEngine by lazy {
        VoiceOutputEngine(appContext)
    }

    private val firebaseLiveRepo: FirebaseLiveSessionRepository by lazy {
        FirebaseLiveSessionRepository(pcmAudioPlayer)
    }

    private val directGeminiLiveRepo: DirectGeminiLiveRepository by lazy {
        DirectGeminiLiveRepository(pcmAudioPlayer)
    }

    val aiRepository: AiRepository by lazy {
        RoutedAiRepository(
            firebaseRepo = firebaseLiveRepo,
            directLiveRepo = directGeminiLiveRepo,
            pcmPlayer = pcmAudioPlayer
        )
    }

    val liveSessionManager: LiveSessionManager by lazy {
        LiveSessionManager(
            aiRepository = aiRepository,
            voiceEngine = voiceOutputEngine,
            micStreamer = liveMicStreamer,
            pcmPlayer = pcmAudioPlayer,
            sessionRepository = sessionRepository,
            preferencesManager = preferencesManager
        )
    }
}
