package com.example.service

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Lightweight frame payload returned by one-shot clean screenshots.
 * Includes a compact 16×16 luminance grid to detect when a scroll hits the bottom of a page.
 */
data class CapturedFrame(
    val jpegBytes: ByteArray,
    val width: Int,
    val height: Int,
    val luminanceGrid: IntArray
) {
    /**
     * Mean absolute luminance delta (0..255). Values under ~1.8 indicate virtually identical frames.
     */
    fun meanLuminanceDiff(other: CapturedFrame): Float {
        if (luminanceGrid.size != other.luminanceGrid.size || luminanceGrid.isEmpty()) {
            return 255f
        }
        var sum = 0L
        for (i in luminanceGrid.indices) {
            sum += abs(luminanceGrid[i] - other.luminanceGrid[i])
        }
        return sum.toFloat() / luminanceGrid.size.toFloat()
    }
}

/**
 * Shared runtime bridge linking OverlayBubbleService (auto-hide during capture) and
 * ScreenPulseAccessibilityService (on-demand screenshots & gestures) cleanly.
 */
object ScreenControlBridge {
    private val _accessibilityConnected = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = _accessibilityConnected.asStateFlow()

    @Volatile
    var overlayVisibilitySetter: ((visible: Boolean) -> Unit)? = null

    @Volatile
    var latestMediaProjectionFrame: CapturedFrame? = null

    internal fun setAccessibilityConnected(connected: Boolean) {
        _accessibilityConnected.value = connected
    }

    fun refreshAccessibilityState(context: Context) {
        val active = ScreenPulseAccessibilityService.instance != null &&
            ScreenPulseAccessibilityService.isEnabledInSystem(context)
        _accessibilityConnected.value = active
    }
}
