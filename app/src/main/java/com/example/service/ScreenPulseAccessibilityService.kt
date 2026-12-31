package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import com.example.data.model.UiElementAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Optional, strictly user-initiated AccessibilityService that provides:
 * 1. Battery-smart one-shot screenshots (API 30+) only when the user submits a prompt or step check.
 * 2. On-demand UI element bounding boxes (explicitly skipping password fields) for pixel-true snapping.
 * 3. Smooth overlapping scroll, swipe, tap, and back gestures via dispatchGesture().
 *
 * Privacy guard: onAccessibilityEvent() is intentionally empty — zero background scraping.
 */
class ScreenPulseAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ScreenControlBridge.setAccessibilityConnected(true)
        Log.d(TAG, "ScreenPulseAccessibilityService connected.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: zero background event scraping to preserve battery and privacy.
    }

    override fun onInterrupt() {
        Log.d(TAG, "ScreenPulseAccessibilityService interrupted.")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        ScreenControlBridge.setAccessibilityConnected(false)
        Log.d(TAG, "ScreenPulseAccessibilityService unbound.")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        ScreenControlBridge.setAccessibilityConnected(false)
        super.onDestroy()
    }

    @Volatile
    private var lastScreenshotTimestampMs: Long = 0L

    /**
     * Captures a single compressed screenshot on demand (Android 11 / API 30+).
     * Proactively waits out Android's screenshot interval BEFORE hiding the overlay,
     * and hides our overlay bubble/sheet so it never blocks the screen.
     */
    suspend fun captureCleanScreenshot(
        maxWidth: Int,
        jpegQuality: Int,
        hideOverlay: Boolean,
        retryOnThrottle: Boolean = true
    ): Result<CapturedFrame> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(
                UnsupportedOperationException(
                    "One-shot Accessibility screenshots require Android 11 (API 30) or higher. Switch to Live Video mode for MediaProjection."
                )
            )
        }

        // Wait out Android's ~1s minimum screenshot interval while bubble is still visible.
        val sinceLast = System.currentTimeMillis() - lastScreenshotTimestampMs
        if (lastScreenshotTimestampMs > 0L && sinceLast in 0L until MIN_SCREENSHOT_INTERVAL_MS) {
            delay(MIN_SCREENSHOT_INTERVAL_MS - sinceLast)
        }

        val overlaySetter = if (hideOverlay) ScreenControlBridge.overlayVisibilitySetter else null
        return try {
            if (overlaySetter != null) {
                withContext(Dispatchers.Main.immediate) {
                    overlaySetter(false)
                }
                // Let WindowManager/SurfaceFlinger commit clean frames without our overlay.
                delay(220L)
            }

            val anchors = collectVisibleUiAnchors()
            ScreenControlBridge.latestUiAnchors = anchors

            val firstResult = takeScreenshotApi30()
            val rawBitmap = if (firstResult.isFailure && retryOnThrottle) {
                val msg = firstResult.exceptionOrNull()?.message.orEmpty()
                if (msg.contains("interval", ignoreCase = true) || msg.contains("code=3")) {
                    delay(650L)
                    takeScreenshotApi30().getOrThrow()
                } else {
                    firstResult.getOrThrow()
                }
            } else {
                firstResult.getOrThrow()
            }
            lastScreenshotTimestampMs = System.currentTimeMillis()

            // Restore our overlay right away before JPEG compression so the UI feels instant.
            if (overlaySetter != null) {
                withContext(Dispatchers.Main.immediate) {
                    overlaySetter(true)
                }
            }

            withContext(Dispatchers.Default) {
                val frame = ScreenGridAnnotator.processAndEncodeFrame(
                    source = rawBitmap,
                    maxWidth = maxWidth,
                    jpegQuality = jpegQuality,
                    drawGrid = ScreenControlBridge.visualGridEnabled,
                    uiAnchors = anchors
                )
                Result.success(frame)
            }
        } catch (e: Exception) {
            Log.e(TAG, "captureCleanScreenshot failed", e)
            Result.failure(e)
        } finally {
            if (overlaySetter != null) {
                withContext(Dispatchers.Main.immediate) {
                    overlaySetter(true)
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun takeScreenshotApi30(): Result<Bitmap> =
        withTimeoutOrNull(4500L) {
            suspendCancellableCoroutine { cont ->
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val hardwareBuffer = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            try {
                                val hwBitmap = Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)
                                if (hwBitmap == null) {
                                    if (cont.isActive) {
                                        cont.resume(Result.failure(IllegalStateException("Screenshot bitmap wrap returned null.")))
                                    }
                                    return
                                }
                                val softwareBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                hwBitmap.recycle()
                                if (softwareBitmap == null) {
                                    if (cont.isActive) {
                                        cont.resume(Result.failure(IllegalStateException("Failed copying screenshot to software bitmap.")))
                                    }
                                    return
                                }
                                if (cont.isActive) {
                                    cont.resume(Result.success(softwareBitmap))
                                } else {
                                    softwareBitmap.recycle()
                                }
                            } catch (e: Exception) {
                                if (cont.isActive) {
                                    cont.resume(Result.failure(e))
                                }
                            } finally {
                                hardwareBuffer.close()
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            val reason = when (errorCode) {
                                ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ->
                                    "Screenshot interval too short (code=$errorCode)."
                                ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ->
                                    "Accessibility screenshot access denied (code=$errorCode)."
                                ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY ->
                                    "Invalid display for screenshot (code=$errorCode)."
                                ERROR_TAKE_SCREENSHOT_INVALID_WINDOW ->
                                    "Secure or invalid window blocked screenshot (code=$errorCode)."
                                else -> "Screenshot failed (code=$errorCode)."
                            }
                            if (cont.isActive) {
                                cont.resume(Result.failure(IllegalStateException(reason)))
                            }
                        }
                    }
                )
            }
        } ?: Result.failure(IllegalStateException("Timed out waiting for system screenshot."))

    /**
     * Collects visible, non-password interactive UI element bounding boxes on demand at the moment
     * of a screenshot so the Magic Pointer & tap actions snap precisely onto real Android buttons.
     */
    private fun collectVisibleUiAnchors(): List<UiElementAnchor> = runCatching {
        val (dispW, dispH) = displaySize()
        val roots = mutableListOf<AccessibilityNodeInfo>()
        val myPackage = packageName
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            windows?.forEach { win ->
                val root = runCatching { win.root }.getOrNull() ?: return@forEach
                val pkg = root.packageName?.toString().orEmpty()
                if (pkg != myPackage && win.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) {
                    roots += root
                } else {
                    root.recycle()
                }
            }
        }
        if (roots.isEmpty()) {
            rootInActiveWindow?.let { root ->
                if (root.packageName?.toString() != myPackage) {
                    roots += root
                } else {
                    root.recycle()
                }
            }
        }

        val candidates = mutableListOf<UiElementAnchor>()
        val tempRect = Rect()
        val seenKeys = HashSet<String>()

        fun extractNodeText(node: AccessibilityNodeInfo, depth: Int = 0): String {
            if (node.isPassword || depth > 4) return ""
            val direct = node.text?.toString()?.trim().orEmpty()
                .ifBlank { node.contentDescription?.toString()?.trim().orEmpty() }
            if (direct.isNotBlank()) return direct
            val childParts = mutableListOf<String>()
            val count = node.childCount.coerceAtMost(8)
            for (i in 0 until count) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                val t = extractNodeText(child, depth + 1)
                child.recycle()
                if (t.isNotBlank()) {
                    childParts += t
                    if (childParts.size >= 2) break
                }
            }
            return childParts.joinToString(" · ")
        }

        fun traverse(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 20 || candidates.size >= MAX_UI_ANCHORS * 2) return
            if (node.isPassword || !node.isVisibleToUser) return

            node.getBoundsInScreen(tempRect)
            val validBounds = tempRect.width() > 14 && tempRect.height() > 14 &&
                tempRect.right > 0 && tempRect.bottom > 0 &&
                tempRect.left < dispW && tempRect.top < dispH

            if (validBounds) {
                val isInteractive = node.isClickable || node.isCheckable || node.isEditable ||
                    node.isFocusable || node.isLongClickable
                val isSwitchOrButton = node.className?.toString()?.let { cls ->
                    "Button" in cls || "Switch" in cls || "CheckBox" in cls ||
                        "Toggle" in cls || "Tab" in cls || "ImageButton" in cls
                } == true

                if (isInteractive || isSwitchOrButton) {
                    val label = extractNodeText(node).take(48)
                    val lPct = (tempRect.left / dispW * 100f).coerceIn(0f, 100f)
                    val tPct = (tempRect.top / dispH * 100f).coerceIn(0f, 100f)
                    val rPct = (tempRect.right / dispW * 100f).coerceIn(0f, 100f)
                    val bPct = (tempRect.bottom / dispH * 100f).coerceIn(0f, 100f)
                    val wPct = rPct - lPct
                    val hPct = bPct - tPct

                    // Skip giant full-screen containers and empty non-labeled chrome
                    val isReasonableSize = !(wPct > 95f && hPct > 45f) && wPct >= 2f && hPct >= 1.4f
                    if (label.isNotBlank() && isReasonableSize) {
                        val key = "${label.lowercase()}_${lPct.toInt() / 3}_${tPct.toInt() / 3}"
                        if (seenKeys.add(key)) {
                            candidates += UiElementAnchor(
                                index = candidates.size + 1,
                                label = label,
                                leftPercent = lPct,
                                topPercent = tPct,
                                rightPercent = rPct,
                                bottomPercent = bPct,
                                centerXPercent = ((lPct + rPct) / 2f).coerceIn(2f, 98f),
                                centerYPercent = ((tPct + bPct) / 2f).coerceIn(2f, 98f),
                                clickable = node.isClickable || isSwitchOrButton,
                                scrollable = node.isScrollable
                            )
                        }
                    }
                }
            }

            val count = node.childCount
            for (i in 0 until count) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                traverse(child, depth + 1)
                child.recycle()
            }
        }

        roots.forEach { root ->
            traverse(root, 0)
            root.recycle()
        }

        candidates
            .sortedWith(compareBy({ (it.topPercent / 4f).toInt() }, { it.leftPercent }))
            .take(MAX_UI_ANCHORS)
            .mapIndexed { idx, anchor -> anchor.copy(index = idx + 1) }
    }.getOrDefault(emptyList())

    /**
     * Scrolls down with deliberate overlap so content like Reddit comments is never skipped.
     * Avoids bottom navigation/gesture-bar zones so scrolls work cleanly across apps.
     */
    suspend fun scrollDown(overlapPercent: Int = 32, durationMs: Long = 520L): Boolean {
        val (w, h) = displaySize()
        val usableFraction = 0.68f
        val scrollFraction = usableFraction * (1f - overlapPercent.coerceIn(15, 55) / 100f)
        val startX = w * 0.50f
        val startY = h * 0.78f
        val endY = (startY - h * scrollFraction).coerceAtLeast(h * 0.16f)
        return performSwipe(startX, startY, startX, endY, durationMs)
    }

    suspend fun scrollUp(overlapPercent: Int = 32, durationMs: Long = 520L): Boolean {
        val (w, h) = displaySize()
        val usableFraction = 0.68f
        val scrollFraction = usableFraction * (1f - overlapPercent.coerceIn(15, 55) / 100f)
        val startX = w * 0.50f
        val startY = h * 0.22f
        val endY = (startY + h * scrollFraction).coerceAtMost(h * 0.84f)
        return performSwipe(startX, startY, startX, endY, durationMs)
    }

    suspend fun swipeLeft(durationMs: Long = 360L): Boolean {
        val (w, h) = displaySize()
        val y = h * 0.50f
        return performSwipe(w * 0.82f, y, w * 0.18f, y, durationMs)
    }

    suspend fun swipeRight(durationMs: Long = 360L): Boolean {
        val (w, h) = displaySize()
        val y = h * 0.50f
        return performSwipe(w * 0.18f, y, w * 0.82f, y, durationMs)
    }

    suspend fun tapNormalized(normX: Float, normY: Float): Boolean {
        val (w, h) = displaySize()
        val x = (normX.coerceIn(0.02f, 0.98f) * w)
        val y = (normY.coerceIn(0.02f, 0.98f) * h)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    fun performBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun performHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    private suspend fun performSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long
    ): Boolean {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(180L, 1200L))
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean {
        val overlaySetter = ScreenControlBridge.overlayVisibilitySetter
        return try {
            val completed = withTimeoutOrNull(2500L) {
                suspendCancellableCoroutine { cont ->
                    val accepted = dispatchGesture(
                        gesture,
                        object : GestureResultCallback() {
                            override fun onCompleted(gestureDescription: GestureDescription?) {
                                if (cont.isActive) cont.resume(true)
                            }

                            override fun onCancelled(gestureDescription: GestureDescription?) {
                                if (cont.isActive) cont.resume(false)
                            }
                        },
                        null
                    )
                    if (!accepted && cont.isActive) {
                        cont.resume(false)
                    }
                }
            } ?: false
            if (!completed && overlaySetter != null) {
                Log.w(TAG, "Gesture did not complete cleanly.")
            }
            completed
        } catch (e: Exception) {
            Log.e(TAG, "dispatchGesture failed", e)
            false
        }
    }

    private fun displaySize(): Pair<Float, Float> {
        val wm = getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.maximumWindowMetrics.bounds
            bounds.width().toFloat().coerceAtLeast(360f) to bounds.height().toFloat().coerceAtLeast(640f)
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.toFloat().coerceAtLeast(360f) to dm.heightPixels.toFloat().coerceAtLeast(640f)
        }
    }

    companion object {
        private const val TAG = "ScreenPulseA11y"
        private const val MAX_UI_ANCHORS = 42
        private const val MIN_SCREENSHOT_INTERVAL_MS = 950L

        @Volatile
        var instance: ScreenPulseAccessibilityService? = null
            private set

        fun isEnabledInSystem(context: Context): Boolean {
            return runCatching {
                val am = context.getSystemService(AccessibilityManager::class.java) ?: return false
                val target = ComponentName(context, ScreenPulseAccessibilityService::class.java)
                am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                    .any { info ->
                        val si = info.resolveInfo?.serviceInfo ?: return@any false
                        si.packageName == target.packageName && si.name == target.className
                    }
            }.getOrDefault(false)
        }
    }
}
