package com.example.service

import android.content.Context
import com.example.data.model.UiElementAnchor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Lightweight frame payload returned by one-shot clean screenshots or MediaProjection.
 * Includes a compact 16×16 luminance grid to detect when a scroll hits the bottom of a page,
 * plus optional on-demand Accessibility UI element anchors for pixel-accurate button snapping.
 */
data class CapturedFrame(
    val jpegBytes: ByteArray,
    val width: Int,
    val height: Int,
    val luminanceGrid: IntArray,
    val uiAnchors: List<UiElementAnchor> = emptyList()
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
 * Shared runtime bridge linking OverlayBubbleService (auto-hide & bubble tether origin) and
 * ScreenPulseAccessibilityService (on-demand screenshots, button bounds & gestures) cleanly.
 */
object ScreenControlBridge {
    private val _accessibilityConnected = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = _accessibilityConnected.asStateFlow()

    private val _bubbleNormCenter = MutableStateFlow(0.90f to 0.30f)
    val bubbleNormCenter: StateFlow<Pair<Float, Float>> = _bubbleNormCenter.asStateFlow()

    @Volatile
    var overlayVisibilitySetter: ((visible: Boolean) -> Unit)? = null

    @Volatile
    var latestMediaProjectionFrame: CapturedFrame? = null

    @Volatile
    var latestUiAnchors: List<UiElementAnchor> = emptyList()

    @Volatile
    var visualGridEnabled: Boolean = true

    internal fun setAccessibilityConnected(connected: Boolean) {
        _accessibilityConnected.value = connected
    }

    fun updateBubbleNormCenter(normX: Float, normY: Float) {
        _bubbleNormCenter.value = normX.coerceIn(0.02f, 0.98f) to normY.coerceIn(0.02f, 0.98f)
    }

    fun refreshAccessibilityState(context: Context) {
        val active = ScreenPulseAccessibilityService.instance != null &&
            ScreenPulseAccessibilityService.isEnabledInSystem(context)
        _accessibilityConnected.value = active
    }
}
