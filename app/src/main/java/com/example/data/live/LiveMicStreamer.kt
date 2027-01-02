package com.example.data.live

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Streams 16kHz 16-bit mono PCM microphone audio for Gemini Live hands-free voice chat.
 * Prefers `VOICE_COMMUNICATION` (hardware AEC + noise suppression) and falls back cleanly
 * to `MIC` if the device rejects communication audio routing.
 */
class LiveMicStreamer(
    private val sampleRateHz: Int = 16_000
) {
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var captureJob: Job? = null

    val isRecording: Boolean
        get() = captureJob?.isActive == true

    @SuppressLint("MissingPermission")
    private fun openRecordWithSource(source: Int, bufferBytes: Int): AudioRecord? {
        val candidate = try {
            AudioRecord(
                source,
                sampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes
            )
        } catch (e: Exception) {
            Log.w(TAG, "AudioRecord creation failed for source=$source", e)
            return null
        }

        if (candidate.state != AudioRecord.STATE_INITIALIZED) {
            Log.w(TAG, "AudioRecord not initialized for source=$source (state=${candidate.state})")
            runCatching { candidate.release() }
            return null
        }

        val started = runCatching {
            candidate.startRecording()
            candidate.recordingState == AudioRecord.RECORDSTATE_RECORDING
        }.getOrElse { e ->
            Log.w(TAG, "AudioRecord startRecording failed for source=$source", e)
            false
        }

        if (!started) {
            runCatching { candidate.release() }
            return null
        }
        return candidate
    }

    @Volatile
    private var lastPlaybackActiveAtMs: Long = 0L

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        isPlaybackActive: () -> Boolean = { false },
        isEchoGuardEnabled: () -> Boolean = { true },
        onChunk: suspend (ByteArray) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        stop()

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            onError("Microphone AudioRecord buffer unavailable on this device.")
            return false
        }

        val chunkBytes = 3200 // 100ms at 16kHz, 16-bit mono PCM
        val bufferBytes = maxOf(minBuf * 2, chunkBytes * 2)

        val record = openRecordWithSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION, bufferBytes)
            ?: openRecordWithSource(MediaRecorder.AudioSource.MIC, bufferBytes)
            ?: run {
                onError("Unable to open microphone. Check if another app is using the mic.")
                return false
            }

        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply {
                    enabled = true
                }
            }
        }

        audioRecord = record

        captureJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(chunkBytes)
            var loudBargeInStreak = 0
            try {
                while (isActive && record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val read = record.read(buffer, 0, buffer.size)
                    when {
                        read > 0 -> {
                            val now = System.currentTimeMillis()
                            val speakingNow = isPlaybackActive()
                            if (speakingNow) {
                                lastPlaybackActiveAtMs = now
                            }
                            val inEchoWindow = speakingNow || (now - lastPlaybackActiveAtMs) < ECHO_TAIL_HOLDOVER_MS
                            val rawPayload = if (read == buffer.size) buffer.copyOf() else buffer.copyOf(read)

                            val outbound = if (isEchoGuardEnabled() && inEchoWindow) {
                                val rms = computePcm16Rms(rawPayload, rawPayload.size)
                                if (rms >= BARGE_IN_RMS_THRESHOLD) {
                                    loudBargeInStreak++
                                } else {
                                    loudBargeInStreak = 0
                                }
                                if (loudBargeInStreak >= 2) {
                                    rawPayload
                                } else {
                                    ByteArray(rawPayload.size)
                                }
                            } else {
                                loudBargeInStreak = 0
                                rawPayload
                            }
                            onChunk(outbound)
                        }
                        read < 0 -> {
                            Log.e(TAG, "AudioRecord read error: $read")
                            onError("Microphone stream interrupted (code $read). Tap Mic to resume.")
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Mic stream stopped", e)
            } finally {
                stop()
            }
        }
        return true
    }

    fun stop() {
        captureJob?.cancel()
        captureJob = null
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        audioRecord?.let { rec ->
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
                rec.release()
            }
        }
        audioRecord = null
    }

    companion object {
        private const val TAG = "LiveMicStreamer"
        private const val ECHO_TAIL_HOLDOVER_MS = 180L
        private const val BARGE_IN_RMS_THRESHOLD = 1600.0

        internal fun computePcm16Rms(bytes: ByteArray, length: Int = bytes.size): Double {
            var sumSq = 0.0
            var samples = 0
            var i = 0
            val safeLen = length.coerceAtMost(bytes.size)
            while (i + 1 < safeLen) {
                val lo = bytes[i].toInt() and 0xFF
                val hi = bytes[i + 1].toInt()
                val sample = (hi shl 8) or lo
                val d = sample.toDouble()
                sumSq += d * d
                samples++
                i += 2
            }
            return if (samples == 0) 0.0 else kotlin.math.sqrt(sumSq / samples)
        }
    }
}
