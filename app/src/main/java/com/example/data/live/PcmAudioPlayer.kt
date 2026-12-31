package com.example.data.live

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Low-latency streaming PCM player for Gemini Live native audio output (24kHz, 16-bit mono PCM).
 * Tracks flush generations so barge-in interruptions cancel pending tail states instantaneously
 * without cutting off expressive emotional speech endings.
 */
class PcmAudioPlayer(
    private val sampleRateHz: Int = 24_000
) {
    private val writerExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ScreenPulsePcmOut").apply { priority = Thread.MAX_PRIORITY }
    }

    private val trackLock = Any()
    private var audioTrack: AudioTrack? = null
    private val isMutedFlag = AtomicBoolean(false)
    private val needsPreRoll = AtomicBoolean(true)
    private val flushGeneration = AtomicLong(0L)
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    @Volatile
    private var lastWriteTimestampMs = 0L

    @Volatile
    private var framesWrittenSinceStart = 0L

    private val preRollSilence: ByteArray = ByteArray((sampleRateHz * 2 * 12) / 1000)

    private fun ensureTrack(): AudioTrack? {
        synchronized(trackLock) {
            val existing = audioTrack
            if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
                return existing
            }
            return try {
                val minBuffer = AudioTrack.getMinBufferSize(
                    sampleRateHz,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(sampleRateHz / 4)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRateHz)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuffer * 4)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                        }
                    }
                    .build()
                track.play()
                framesWrittenSinceStart = 0L
                needsPreRoll.set(true)
                audioTrack = track
                track
            } catch (e: Exception) {
                Log.e(TAG, "Failed creating AudioTrack", e)
                null
            }
        }
    }

    fun setMuted(muted: Boolean) {
        isMutedFlag.set(muted)
        if (muted) {
            flush()
        }
    }

    fun enqueue(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty() || isMutedFlag.get()) return
        val scheduledGen = flushGeneration.get()
        writerExecutor.execute {
            if (isMutedFlag.get() || flushGeneration.get() != scheduledGen) return@execute
            val track = ensureTrack() ?: return@execute
            try {
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
                _isPlaying.value = true
                if (needsPreRoll.compareAndSet(true, false)) {
                    track.write(preRollSilence, 0, preRollSilence.size, AudioTrack.WRITE_BLOCKING)
                    framesWrittenSinceStart += preRollSilence.size / 2
                }
                lastWriteTimestampMs = System.currentTimeMillis()
                val writtenBytes = track.write(pcmBytes, 0, pcmBytes.size, AudioTrack.WRITE_BLOCKING)
                if (writtenBytes > 0) {
                    framesWrittenSinceStart += writtenBytes / 2
                }
            } catch (e: Exception) {
                Log.w(TAG, "PCM write error", e)
                _isPlaying.value = false
            }
        }
    }

    fun markTurnComplete() {
        val scheduledGen = flushGeneration.get()
        writerExecutor.execute {
            if (flushGeneration.get() != scheduledGen || isMutedFlag.get()) {
                _isPlaying.value = false
                return@execute
            }
            val track = synchronized(trackLock) { audioTrack }
            val startWait = System.currentTimeMillis()
            while (flushGeneration.get() == scheduledGen && !isMutedFlag.get()) {
                val headPos = runCatching {
                    if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                        track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                    } else {
                        framesWrittenSinceStart
                    }
                }.getOrDefault(framesWrittenSinceStart)

                val remainingFrames = framesWrittenSinceStart - headPos
                val elapsedSinceWrite = System.currentTimeMillis() - lastWriteTimestampMs
                val waitedTotal = System.currentTimeMillis() - startWait
                if ((remainingFrames <= 120L && elapsedSinceWrite >= 140L) || waitedTotal >= 1400L) {
                    break
                }
                runCatching { Thread.sleep(35L) }
            }
            if (flushGeneration.get() == scheduledGen) {
                needsPreRoll.set(true)
                _isPlaying.value = false
            }
        }
    }

    fun flush() {
        flushGeneration.incrementAndGet()
        needsPreRoll.set(true)
        _isPlaying.value = false
        synchronized(trackLock) {
            try {
                audioTrack?.let { track ->
                    if (track.state == AudioTrack.STATE_INITIALIZED) {
                        track.pause()
                        track.flush()
                        track.play()
                        framesWrittenSinceStart = runCatching {
                            track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                        }.getOrDefault(0L)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack flush failed", e)
            }
        }
    }

    fun release() {
        flushGeneration.incrementAndGet()
        _isPlaying.value = false
        synchronized(trackLock) {
            try {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.release()
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack release failed", e)
            } finally {
                audioTrack = null
                writerExecutor.shutdownNow()
            }
        }
    }

    companion object {
        private const val TAG = "PcmAudioPlayer"
    }
}
