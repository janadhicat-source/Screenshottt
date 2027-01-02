package com.example.data.live

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Streaming PCM player for Gemini Live native audio output (24kHz, 16-bit mono PCM).
 * Uses `USAGE_MEDIA` + `CONTENT_TYPE_SPEECH` with proper Android AudioFocus management so
 * Samsung One UI / Android 15 devices (including Galaxy S25 Ultra) route speaker and
 * Bluetooth output reliably alongside concurrent microphone capture.
 *
 * Thread-safety design:
 * - Writes are sliced into small 50ms sub-chunks using `AudioTrack.WRITE_NON_BLOCKING` under
 *   `trackLock` so `flush()` can NEVER deadlock or race against a blocked `track.write()`.
 * - `flush()` uses `stop()` + `flush()` (not `pause()` alone) so `playbackHeadPosition` and
 *   internal HAL ring buffers reset cleanly on Samsung One UI.
 * - Wall-clock + head-position drain ensures `_isPlaying` NEVER gets stuck `true` (which would
 *   otherwise keep Echo-Guard active and mute the microphone).
 */
class PcmAudioPlayer(
    context: Context,
    private val sampleRateHz: Int = 24_000,
    private val onPlaybackWarning: ((String) -> Unit)? = null
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)

    private val writerExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ScreenPulsePcmOut").apply { priority = Thread.MAX_PRIORITY }
    }

    private val trackLock = Any()
    private var audioTrack: AudioTrack? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val hasAudioFocus = AtomicBoolean(false)
    private val isMutedFlag = AtomicBoolean(false)
    private val isReleased = AtomicBoolean(false)
    private val needsPreRoll = AtomicBoolean(true)
    private val flushGeneration = AtomicLong(0L)
    private val turnAudioBytesCounter = AtomicLong(0L)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _warnings = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val warnings: SharedFlow<String> = _warnings.asSharedFlow()

    @Volatile
    private var lastWriteTimestampMs = 0L

    @Volatile
    private var framesWrittenSinceStart = 0L

    @Volatile
    private var lastZeroVolumeWarningMs = 0L

    private val preRollSilence: ByteArray = ByteArray((sampleRateHz * 2 * 12) / 1000)

    // 50ms sub-chunk size at 24kHz mono 16-bit PCM (always even bytes).
    private val writeSliceBytes: Int = ((sampleRateHz * 2 * 50) / 1000).let {
        if (it % 2 == 0) it else it - 1
    }.coerceAtLeast(1024)

    private val playbackAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    private fun emitWarning(message: String) {
        onPlaybackWarning?.invoke(message)
        _warnings.tryEmit(message)
    }

    fun isMediaVolumeZero(): Boolean {
        val manager = audioManager ?: return false
        return runCatching {
            manager.getStreamVolume(AudioManager.STREAM_MUSIC) <= 0
        }.getOrDefault(false)
    }

    /** Call when a new assistant turn starts (or after a flush) to track whether PCM arrived. */
    fun resetTurnAudioCounter() {
        turnAudioBytesCounter.set(0L)
    }

    /** Number of PCM bytes enqueued in the current/most recent assistant turn. */
    fun currentTurnAudioBytes(): Long = turnAudioBytesCounter.get()

    private fun ensureAudioFocus() {
        val manager = audioManager ?: return
        if (hasAudioFocus.get()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(playbackAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener { focusChange ->
                        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                        ) {
                            hasAudioFocus.set(false)
                        }
                    }
                    .build()
                val res = manager.requestAudioFocus(request)
                if (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    audioFocusRequest = request
                    hasAudioFocus.set(true)
                }
            } else {
                @Suppress("DEPRECATION")
                val res = manager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
                if (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    hasAudioFocus.set(true)
                }
            }
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (!hasAudioFocus.getAndSet(false)) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(null)
            }
        }
    }

    private fun createAudioTrack(): AudioTrack? {
        val rawMinBuffer = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (rawMinBuffer <= 0) {
            Log.e(TAG, "AudioTrack.getMinBufferSize failed: $rawMinBuffer")
            return null
        }

        val candidates = listOf(
            (rawMinBuffer * 4).coerceAtLeast(sampleRateHz * 2),
            (rawMinBuffer * 2).coerceAtLeast(rawMinBuffer)
        ).distinct()

        for (bufferBytes in candidates) {
            val candidate = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(playbackAttributes)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRateHz)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setPerformanceMode(AudioTrack.PERFORMANCE_MODE_NONE)
                        }
                    }
                    .build()
            }.getOrNull() ?: continue

            if (candidate.state == AudioTrack.STATE_INITIALIZED) {
                runCatching { candidate.setVolume(AudioTrack.getMaxVolume()) }
                runCatching { candidate.play() }
                framesWrittenSinceStart = 0L
                needsPreRoll.set(true)
                Log.d(TAG, "AudioTrack initialized (rate=$sampleRateHz, buffer=$bufferBytes bytes)")
                return candidate
            }
            Log.w(TAG, "AudioTrack init failed (state=${candidate.state}, buffer=$bufferBytes)")
            runCatching { candidate.release() }
        }
        return null
    }

    private fun ensureTrackLocked(): AudioTrack? {
        if (isReleased.get()) return null
        val existing = audioTrack
        if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
            return existing
        }
        runCatching { existing?.release() }
        audioTrack = null
        return try {
            val created = createAudioTrack()
            if (created == null) {
                emitWarning("Unable to initialize speaker audio output.")
                null
            } else {
                audioTrack = created
                created
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed creating AudioTrack", e)
            emitWarning("Audio playback unavailable: ${e.message ?: "init error"}")
            null
        }
    }

    private fun resetTrackAfterErrorLocked() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
        framesWrittenSinceStart = 0L
        needsPreRoll.set(true)
    }

    fun setMuted(muted: Boolean) {
        isMutedFlag.set(muted)
        if (muted) {
            flush()
        }
    }

    fun enqueue(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty() || isMutedFlag.get() || isReleased.get() || writerExecutor.isShutdown) return
        val evenLen = pcmBytes.size and 1.inv()
        if (evenLen <= 0) return

        turnAudioBytesCounter.addAndGet(evenLen.toLong())
        val payload = if (evenLen == pcmBytes.size) pcmBytes else pcmBytes.copyOf(evenLen)
        val scheduledGen = flushGeneration.get()

        runCatching {
            writerExecutor.execute {
                if (isMutedFlag.get() || isReleased.get() || flushGeneration.get() != scheduledGen) {
                    return@execute
                }

                val nowCheck = System.currentTimeMillis()
                if (isMediaVolumeZero() && (nowCheck - lastZeroVolumeWarningMs) >= 8_000L) {
                    lastZeroVolumeWarningMs = nowCheck
                    emitWarning("Media volume is at 0 — turn up Media volume to hear her voice.")
                }

                ensureAudioFocus()
                try {
                    if (needsPreRoll.compareAndSet(true, false)) {
                        writeChunkResponsive(preRollSilence, scheduledGen)
                    }
                    if (!writeChunkResponsive(payload, scheduledGen)) {
                        return@execute
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "PCM write error", e)
                    _isPlaying.value = false
                }
            }
        }
    }

    /**
     * Writes [data] in non-blocking 50ms slices while acquiring `trackLock` briefly per slice.
     * Immediately aborts if `flush()`, `setMuted(true)`, or `release()` bumps `flushGeneration`.
     */
    private fun writeChunkResponsive(data: ByteArray, scheduledGen: Long): Boolean {
        var offset = 0
        var zeroProgressRetries = 0
        while (offset < data.size) {
            if (isMutedFlag.get() || isReleased.get() || flushGeneration.get() != scheduledGen) {
                return false
            }
            val sliceLen = minOf(writeSliceBytes, data.size - offset) and 1.inv()
            if (sliceLen <= 0) break

            val written = synchronized(trackLock) {
                if (isMutedFlag.get() || isReleased.get() || flushGeneration.get() != scheduledGen) {
                    return false
                }
                var track = ensureTrackLocked() ?: return false
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { track.play() }
                }
                _isPlaying.value = true
                lastWriteTimestampMs = System.currentTimeMillis()
                var res = track.write(data, offset, sliceLen, AudioTrack.WRITE_NON_BLOCKING)
                if (res < 0) {
                    Log.w(TAG, "AudioTrack write returned $res; recreating track")
                    resetTrackAfterErrorLocked()
                    track = ensureTrackLocked() ?: run {
                        _isPlaying.value = false
                        return false
                    }
                    runCatching { track.play() }
                    res = track.write(data, offset, sliceLen, AudioTrack.WRITE_NON_BLOCKING)
                    if (res < 0) {
                        Log.e(TAG, "AudioTrack retry write failed with $res")
                        emitWarning("Speaker playback interrupted (code $res).")
                        _isPlaying.value = false
                        return false
                    }
                }
                if (res > 0) {
                    framesWrittenSinceStart += res / 2
                }
                res
            }

            if (written > 0) {
                offset += written
                zeroProgressRetries = 0
            } else {
                zeroProgressRetries++
                if (zeroProgressRetries > 250) { // ~2.5s stalled buffer safety exit
                    Log.w(TAG, "AudioTrack buffer stalled while writing; recreating track")
                    synchronized(trackLock) { resetTrackAfterErrorLocked() }
                    _isPlaying.value = false
                    return false
                }
                runCatching { Thread.sleep(10L) }
            }
        }
        return true
    }

    fun markTurnComplete() {
        if (isReleased.get() || writerExecutor.isShutdown) {
            _isPlaying.value = false
            return
        }
        val scheduledGen = flushGeneration.get()
        runCatching {
            writerExecutor.execute {
                if (flushGeneration.get() != scheduledGen || isMutedFlag.get() || isReleased.get()) {
                    _isPlaying.value = false
                    return@execute
                }
                val startWait = System.currentTimeMillis()
                var lastObservedHeadPos = -1L
                var lastHeadAdvanceMs = startWait
                while (flushGeneration.get() == scheduledGen && !isMutedFlag.get() && !isReleased.get()) {
                    val now = System.currentTimeMillis()
                    val (headPos, writtenSnap) = synchronized(trackLock) {
                        val track = audioTrack
                        val head = runCatching {
                            if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                                track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                            } else {
                                framesWrittenSinceStart
                            }
                        }.getOrDefault(framesWrittenSinceStart)
                        head to framesWrittenSinceStart
                    }

                    if (headPos != lastObservedHeadPos) {
                        lastObservedHeadPos = headPos
                        lastHeadAdvanceMs = now
                    }

                    val remainingFrames = (writtenSnap - headPos).coerceAtLeast(0L)
                    val remainingDurationMs = (remainingFrames * 1000L) / sampleRateHz.coerceAtLeast(8000)
                    val dynamicCeilingMs = (remainingDurationMs + 1600L).coerceIn(1500L, 45_000L)
                    val elapsedSinceWrite = now - lastWriteTimestampMs
                    val waitedTotal = now - startWait
                    val headStalled = (now - lastHeadAdvanceMs) >= 1200L && elapsedSinceWrite >= 350L

                    if ((remainingFrames <= 96L && elapsedSinceWrite >= 140L) ||
                        headStalled ||
                        waitedTotal >= dynamicCeilingMs
                    ) {
                        break
                    }
                    runCatching { Thread.sleep(25L) }
                }
                if (flushGeneration.get() == scheduledGen) {
                    needsPreRoll.set(true)
                    _isPlaying.value = false
                    abandonAudioFocus()
                }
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
                        if (track.playState == AudioTrack.PLAYSTATE_PLAYING ||
                            track.playState == AudioTrack.PLAYSTATE_PAUSED
                        ) {
                            track.stop()
                        }
                        track.flush()
                        framesWrittenSinceStart = 0L
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack flush failed; will recreate on next chunk", e)
                resetTrackAfterErrorLocked()
            }
        }
        abandonAudioFocus()
    }

    fun release() {
        isReleased.set(true)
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
        abandonAudioFocus()
    }

    companion object {
        private const val TAG = "PcmAudioPlayer"
    }
}
