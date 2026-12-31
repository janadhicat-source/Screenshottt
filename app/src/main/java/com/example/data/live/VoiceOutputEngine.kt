package com.example.data.live

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.EmotionMood
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * On-device TextToSpeech voice output engine used for transcript replay with
 * instant barge-in interruption, speech rate, and mood-aware vocal shaping.
 */
class VoiceOutputEngine(context: Context) {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var currentSpeechRate = 1.05f
    private var currentMood = EmotionMood.NEUTRAL

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(Locale.getDefault())
                    if (result == TextToSpeech.LANG_MISSING_DATA ||
                        result == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        tts?.setLanguage(Locale.US)
                    }
                    applyVocalTone()
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            _isSpeaking.value = false
                        }
                    })
                    isInitialized = true
                    _isReady.value = true
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status=$status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to initialize TextToSpeech", e)
        }
    }

    fun setSpeechRate(rate: Float) {
        currentSpeechRate = rate.coerceIn(0.75f, 1.5f)
        if (isInitialized) {
            applyVocalTone()
        }
    }

    fun setMood(mood: EmotionMood) {
        currentMood = mood
        if (isInitialized) {
            applyVocalTone()
        }
    }

    private fun applyVocalTone() {
        val effectiveRate = (currentSpeechRate * currentMood.ttsRateMultiplier).coerceIn(0.65f, 1.65f)
        tts?.setSpeechRate(effectiveRate)
        tts?.setPitch(currentMood.ttsPitch)
    }

    fun speak(text: String) {
        val cleanText = text
            .replace("[Voice-only mode]", "")
            .replace("[END_OF_CONTENT]", "")
            .replace(Regex("[*_`#]+"), "")
            .replace(Regex("\\[(.*?)\\]\\((.*?)\\)"), "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (!isInitialized || cleanText.isBlank()) return
        try {
            val hasSinhala = cleanText.any { it in '\u0D80'..'\u0DFF' }
            val targetLocale = if (hasSinhala) Locale.forLanguageTag("si-LK") else Locale.US
            val langRes = tts?.setLanguage(targetLocale)
            if (hasSinhala && (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED)) {
                tts?.setLanguage(Locale.US)
            }
            applyVocalTone()
            val utteranceId = "sp_${UUID.randomUUID()}"
            tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            _isSpeaking.value = true
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
            _isSpeaking.value = false
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "TTS stop failed", e)
        } finally {
            _isSpeaking.value = false
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "TTS shutdown failed", e)
        } finally {
            isInitialized = false
            _isReady.value = false
            _isSpeaking.value = false
            tts = null
        }
    }

    companion object {
        private const val TAG = "VoiceOutputEngine"
    }
}
