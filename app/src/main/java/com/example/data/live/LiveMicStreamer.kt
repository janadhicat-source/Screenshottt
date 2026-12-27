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
 * Enables AcousticEchoCanceler & NoiseSuppressor when supported by the device.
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
    fun start(
        scope: CoroutineScope,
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
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, chunkBytes * 2)
            )
        } catch (e: Exception) {
            Log.e(TAG, "AudioRecord creation failed", e)
            onError(e.message ?: "Unable to open microphone.")
            return false
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            onError("Microphone failed to initialize.")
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
        record.startRecording()

        captureJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(chunkBytes)
            try {
                while (isActive && record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val payload = if (read == buffer.size) buffer.copyOf() else buffer.copyOf(read)
                        onChunk(payload)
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
    }
}
