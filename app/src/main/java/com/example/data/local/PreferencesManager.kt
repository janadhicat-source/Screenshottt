package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.model.AppSettings
import com.example.data.model.CaptureMode
import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveVoiceOption
import com.example.data.model.ResponseLengthMode
import com.example.data.model.SpokenLanguage
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "screenpulse_prefs")

class PreferencesManager(private val context: Context) {

    private object Keys {
        val PRIMARY_MODEL = stringPreferencesKey("primary_model")
        val FALLBACK_MODEL = stringPreferencesKey("fallback_model")
        val CAPTURE_MODE = stringPreferencesKey("capture_mode")
        val SCROLL_OVERLAP_PCT = intPreferencesKey("scroll_overlap_pct")
        val HIDE_OVERLAY_CAPTURE = booleanPreferencesKey("hide_overlay_capture")
        val FRAME_RATE_FPS = floatPreferencesKey("frame_rate_fps")
        val JPEG_QUALITY = intPreferencesKey("jpeg_quality")
        val MAX_FRAME_WIDTH = intPreferencesKey("max_frame_width")
        val VOICE_OUTPUT = booleanPreferencesKey("voice_output")
        val IS_MUTED = booleanPreferencesKey("is_muted")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val PRIVACY_SHIELD = booleanPreferencesKey("privacy_shield")
        val AUTO_BUBBLE = booleanPreferencesKey("auto_bubble_on_leave")
        val INCLUDE_TRANSCRIPTS = booleanPreferencesKey("include_transcripts")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COMPANION_PERSONA = stringPreferencesKey("companion_persona")
        val EXPRESSIVE_VOICE = booleanPreferencesKey("expressive_voice")
        val SAFETY_BLOCK_NONE = booleanPreferencesKey("safety_block_none")
        val CUSTOM_PERSONA_PROMPT = stringPreferencesKey("custom_persona_prompt")
        val SPOKEN_LANGUAGE = stringPreferencesKey("spoken_language")
        val LIVE1_VOICE = stringPreferencesKey("live1_voice")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val ACTION_MODE_ENABLED = booleanPreferencesKey("action_mode_enabled")
        val ACTION_CHECK_INTERVAL_SEC = intPreferencesKey("action_check_interval_sec")
        val ACTION_NUDGE_INTERVAL_SEC = intPreferencesKey("action_nudge_interval_sec")
        val SPOTLIGHT_OVERLAY_ENABLED = booleanPreferencesKey("spotlight_overlay_enabled")
        val VISUAL_GRID_ENABLED = booleanPreferencesKey("visual_grid_enabled")
        val COMPANION_NAME = stringPreferencesKey("companion_name")
        val USER_NICKNAME = stringPreferencesKey("user_nickname")
        val CLINGY_FLIRTY_ENABLED = booleanPreferencesKey("clingy_flirty_enabled")
        val PROACTIVE_REACH_OUT_ENABLED = booleanPreferencesKey("proactive_reach_out_enabled")
        val PROACTIVE_INTERVAL_SEC = intPreferencesKey("proactive_interval_sec")
        val AFFECTION_LEVEL = intPreferencesKey("affection_level")
        val LAST_INTERACTION_MS = stringPreferencesKey("last_interaction_ms")
        val RESPONSE_LENGTH_MODE = stringPreferencesKey("response_length_mode")
        val ECHO_GUARD_ENABLED = booleanPreferencesKey("echo_guard_enabled")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val buildKey = BuildConfig.GEMINI_API_KEY.trim()
        val hasBuildKey = buildKey.isNotEmpty() && !buildKey.equals("YOUR_GEMINI_API_KEY", ignoreCase = true)
        val defaultPrimary = if (hasBuildKey) {
            LiveModelOption.GEMINI_LIVE_1.id
        } else {
            LiveModelOption.GEMINI_3_8_LIVE.id
        }
        AppSettings(
            primaryModel = LiveModelOption.fromId(
                prefs[Keys.PRIMARY_MODEL] ?: defaultPrimary
            ),
            fallbackModel = LiveModelOption.fromId(
                prefs[Keys.FALLBACK_MODEL] ?: LiveModelOption.GEMINI_3_8_LIVE.id
            ),
            captureMode = runCatching {
                CaptureMode.valueOf(prefs[Keys.CAPTURE_MODE] ?: CaptureMode.ON_DEMAND.name)
            }.getOrDefault(CaptureMode.ON_DEMAND),
            scrollOverlapPercent = (prefs[Keys.SCROLL_OVERLAP_PCT] ?: 32).coerceIn(15, 50),
            hideOverlayDuringCapture = prefs[Keys.HIDE_OVERLAY_CAPTURE] ?: true,
            frameRateFps = (prefs[Keys.FRAME_RATE_FPS] ?: 1.0f).coerceIn(0.5f, 3.0f),
            jpegQuality = (prefs[Keys.JPEG_QUALITY] ?: 80).coerceIn(30, 90),
            maxFrameWidth = (prefs[Keys.MAX_FRAME_WIDTH] ?: 1080).coerceIn(360, 1080),
            voiceOutputEnabled = prefs[Keys.VOICE_OUTPUT] ?: true,
            isMuted = prefs[Keys.IS_MUTED] ?: false,
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 0.97f).coerceIn(0.75f, 1.5f),
            privacyShieldActive = prefs[Keys.PRIVACY_SHIELD] ?: false,
            autoBubbleOnLeave = prefs[Keys.AUTO_BUBBLE] ?: true,
            includeTranscripts = prefs[Keys.INCLUDE_TRANSCRIPTS] ?: true,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            companionPersona = runCatching {
                CompanionPersona.valueOf(prefs[Keys.COMPANION_PERSONA] ?: CompanionPersona.BEST_FRIEND.name)
            }.getOrDefault(CompanionPersona.BEST_FRIEND),
            expressiveVoiceEnabled = prefs[Keys.EXPRESSIVE_VOICE] ?: true,
            safetyBlockNone = prefs[Keys.SAFETY_BLOCK_NONE] ?: true,
            customPersonaPrompt = prefs[Keys.CUSTOM_PERSONA_PROMPT] ?: "",
            spokenLanguage = runCatching {
                SpokenLanguage.valueOf(prefs[Keys.SPOKEN_LANGUAGE] ?: SpokenLanguage.BILINGUAL.name)
            }.getOrDefault(SpokenLanguage.BILINGUAL),
            live1Voice = LiveVoiceOption.fromId(prefs[Keys.LIVE1_VOICE]),
            geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
            actionModeEnabled = prefs[Keys.ACTION_MODE_ENABLED] ?: false,
            actionCheckIntervalSec = (prefs[Keys.ACTION_CHECK_INTERVAL_SEC] ?: 5).coerceIn(3, 15),
            actionNudgeIntervalSec = (prefs[Keys.ACTION_NUDGE_INTERVAL_SEC] ?: 10).coerceIn(6, 25),
            spotlightOverlayEnabled = prefs[Keys.SPOTLIGHT_OVERLAY_ENABLED] ?: true,
            visualGridEnabled = prefs[Keys.VISUAL_GRID_ENABLED] ?: true,
            companionName = prefs[Keys.COMPANION_NAME]?.takeIf { it.isNotBlank() } ?: "Maya",
            userNickname = prefs[Keys.USER_NICKNAME] ?: "",
            clingyFlirtyEnabled = prefs[Keys.CLINGY_FLIRTY_ENABLED] ?: true,
            proactiveReachOutEnabled = prefs[Keys.PROACTIVE_REACH_OUT_ENABLED] ?: true,
            proactiveIntervalSec = (prefs[Keys.PROACTIVE_INTERVAL_SEC] ?: 30).coerceIn(15, 90),
            responseLengthMode = runCatching {
                ResponseLengthMode.valueOf(prefs[Keys.RESPONSE_LENGTH_MODE] ?: ResponseLengthMode.LONG_IMMERSIVE.name)
            }.getOrDefault(ResponseLengthMode.LONG_IMMERSIVE),
            echoGuardEnabled = prefs[Keys.ECHO_GUARD_ENABLED] ?: true
        )
    }

    val affectionLevelFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[Keys.AFFECTION_LEVEL] ?: 64).coerceIn(10, 100)
    }

    val lastInteractionMsFlow: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_INTERACTION_MS]?.toLongOrNull() ?: System.currentTimeMillis()
    }

    suspend fun setPrimaryModel(model: LiveModelOption) {
        context.dataStore.edit { it[Keys.PRIMARY_MODEL] = model.id }
    }

    suspend fun setFallbackModel(model: LiveModelOption) {
        context.dataStore.edit { it[Keys.FALLBACK_MODEL] = model.id }
    }

    suspend fun setFrameRateFps(fps: Float) {
        context.dataStore.edit { it[Keys.FRAME_RATE_FPS] = fps.coerceIn(0.5f, 3.0f) }
    }

    suspend fun setJpegQuality(quality: Int) {
        context.dataStore.edit { it[Keys.JPEG_QUALITY] = quality.coerceIn(30, 90) }
    }

    suspend fun setMaxFrameWidth(width: Int) {
        context.dataStore.edit { it[Keys.MAX_FRAME_WIDTH] = width.coerceIn(360, 1080) }
    }

    suspend fun setVoiceOutputEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VOICE_OUTPUT] = enabled }
    }

    suspend fun setMuted(muted: Boolean) {
        context.dataStore.edit { it[Keys.IS_MUTED] = muted }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.dataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.75f, 1.5f) }
    }

    suspend fun setPrivacyShield(active: Boolean) {
        context.dataStore.edit { it[Keys.PRIVACY_SHIELD] = active }
    }

    suspend fun setAutoBubbleOnLeave(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_BUBBLE] = enabled }
    }

    suspend fun setIncludeTranscripts(enabled: Boolean) {
        context.dataStore.edit { it[Keys.INCLUDE_TRANSCRIPTS] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setCaptureMode(mode: CaptureMode) {
        context.dataStore.edit { it[Keys.CAPTURE_MODE] = mode.name }
    }

    suspend fun setScrollOverlapPercent(percent: Int) {
        context.dataStore.edit { it[Keys.SCROLL_OVERLAP_PCT] = percent.coerceIn(15, 50) }
    }

    suspend fun setHideOverlayDuringCapture(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_OVERLAY_CAPTURE] = enabled }
    }

    suspend fun setCompanionPersona(persona: CompanionPersona, customPrompt: String? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.COMPANION_PERSONA] = persona.name
            if (customPrompt != null) {
                prefs[Keys.CUSTOM_PERSONA_PROMPT] = customPrompt.trim()
            }
        }
    }

    suspend fun setExpressiveVoiceEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.EXPRESSIVE_VOICE] = enabled }
    }

    suspend fun setSafetyBlockNone(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SAFETY_BLOCK_NONE] = enabled }
    }

    suspend fun setSpokenLanguage(language: SpokenLanguage) {
        context.dataStore.edit { it[Keys.SPOKEN_LANGUAGE] = language.name }
    }

    suspend fun setLive1Voice(voice: LiveVoiceOption) {
        context.dataStore.edit { it[Keys.LIVE1_VOICE] = voice.voiceId }
    }

    suspend fun setGeminiApiKey(apiKey: String) {
        context.dataStore.edit { it[Keys.GEMINI_API_KEY] = apiKey.trim() }
    }

    suspend fun setActionModeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ACTION_MODE_ENABLED] = enabled }
    }

    suspend fun setActionCheckIntervalSec(seconds: Int) {
        context.dataStore.edit { it[Keys.ACTION_CHECK_INTERVAL_SEC] = seconds.coerceIn(3, 15) }
    }

    suspend fun setActionNudgeIntervalSec(seconds: Int) {
        context.dataStore.edit { it[Keys.ACTION_NUDGE_INTERVAL_SEC] = seconds.coerceIn(6, 25) }
    }

    suspend fun setSpotlightOverlayEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SPOTLIGHT_OVERLAY_ENABLED] = enabled }
    }

    suspend fun setVisualGridEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VISUAL_GRID_ENABLED] = enabled }
    }

    suspend fun setCompanionName(name: String) {
        val clean = name.trim().take(24).ifBlank { "Maya" }
        context.dataStore.edit { it[Keys.COMPANION_NAME] = clean }
    }

    suspend fun setUserNickname(nickname: String) {
        context.dataStore.edit { it[Keys.USER_NICKNAME] = nickname.trim().take(28) }
    }

    suspend fun setClingyFlirtyEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CLINGY_FLIRTY_ENABLED] = enabled }
    }

    suspend fun setProactiveReachOutEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PROACTIVE_REACH_OUT_ENABLED] = enabled }
    }

    suspend fun setProactiveIntervalSec(seconds: Int) {
        context.dataStore.edit { it[Keys.PROACTIVE_INTERVAL_SEC] = seconds.coerceIn(15, 90) }
    }

    suspend fun adjustAffection(delta: Int): Int {
        var result = 64
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.AFFECTION_LEVEL] ?: 64).coerceIn(10, 100)
            result = (current + delta).coerceIn(10, 100)
            prefs[Keys.AFFECTION_LEVEL] = result
        }
        return result
    }

    suspend fun recordInteraction(timestampMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[Keys.LAST_INTERACTION_MS] = timestampMs.toString() }
    }

    suspend fun setResponseLengthMode(mode: ResponseLengthMode) {
        context.dataStore.edit { it[Keys.RESPONSE_LENGTH_MODE] = mode.name }
    }

    suspend fun setEchoGuardEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ECHO_GUARD_ENABLED] = enabled }
    }
}
