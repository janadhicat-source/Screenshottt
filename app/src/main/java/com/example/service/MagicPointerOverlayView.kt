package com.example.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.animation.LinearInterpolator
import com.example.data.model.PointerShape
import com.example.data.model.ScreenPointerTarget
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Full-screen touch-through overlay View (`FLAG_NOT_TOUCHABLE`) that renders magical glowing
 * particles, multi-ring energy pulses, directional beacons, and a crisp callout pill right over
 * any Android screen to guide the user step-by-step.
 */
class MagicPointerOverlayView(context: Context) : View(context) {

    private data class MagicParticle(
        val angleOffset: Float,
        val orbitFactor: Float,
        val speed: Float,
        val baseRadiusDp: Float,
        val phase: Float,
        val driftAmplitudeDp: Float,
        val color: Int,
        val isSparkle: Boolean
    )

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density
    private fun sp(v: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        v,
        resources.displayMetrics
    )

    private val particles = Array(28) { i ->
        val palette = intArrayOf(
            Color.parseColor("#22D3EE"), // Cyan
            Color.parseColor("#A78BFA"), // Violet
            Color.parseColor("#67E8F9"), // Ice Cyan
            Color.parseColor("#34D399"), // Emerald
            Color.parseColor("#F0ABFC"), // Orchid
            Color.WHITE
        )
        MagicParticle(
            angleOffset = (i.toFloat() / 28f) * (2f * PI.toFloat()),
            orbitFactor = 0.72f + (i % 5) * 0.22f,
            speed = (0.75f + (i % 4) * 0.35f) * if (i % 2 == 0) 1f else -0.8f,
            baseRadiusDp = 1.6f + (i % 4) * 0.85f,
            phase = i * 0.73f,
            driftAmplitudeDp = 4f + (i % 3) * 4f,
            color = palette[i % palette.size],
            isSparkle = i % 3 == 0
        )
    }

    private var currentTarget: ScreenPointerTarget? = null
    private var isGuidingActive: Boolean = false

    // Smoothly interpolated normalized screen coordinates
    private var animNormX: Float = 0.5f
    private var animNormY: Float = 0.5f
    private var targetNormX: Float = 0.5f
    private var targetNormY: Float = 0.5f
    private var hasInitializedPos: Boolean = false
    private var lastUpdateAtMs: Long = 0L

    private var timeSec: Float = 0f
    private val sweepMatrix = Matrix()
    private val boxRect = RectF()
    private val pillRect = RectF()
    private val arrowPath = Path()
    private val edgeRect = RectF()

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val sweepArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(3.5f)
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#EC0B1222")
        maskFilter = null
    }
    private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textSize = sp(13f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val edgeAuraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(6f)
        maskFilter = BlurMaskFilter(dp(8f), BlurMaskFilter.Blur.NORMAL)
    }

    private var animator: ValueAnimator? = null

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun updateState(target: ScreenPointerTarget?, guidingActive: Boolean) {
        isGuidingActive = guidingActive
        if (target != null) {
            val nextX = (target.xPercent / 100f).coerceIn(0.03f, 0.97f)
            val nextY = (target.yPercent / 100f).coerceIn(0.03f, 0.97f)
            if (!hasInitializedPos) {
                animNormX = nextX
                animNormY = nextY
                hasInitializedPos = true
            }
            targetNormX = nextX
            targetNormY = nextY
            if (currentTarget?.updatedAtMs != target.updatedAtMs) {
                lastUpdateAtMs = System.currentTimeMillis()
            }
        } else {
            hasInitializedPos = false
        }
        currentTarget = target
        ensureAnimating(target != null || guidingActive)
        invalidate()
    }

    private fun ensureAnimating(shouldRun: Boolean) {
        if (shouldRun && animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1000L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                var lastTick = System.nanoTime()
                addUpdateListener {
                    val now = System.nanoTime()
                    val dt = ((now - lastTick) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    lastTick = now
                    timeSec += dt
                    if (hasInitializedPos) {
                        val lerp = (dt * 9.5f).coerceIn(0.08f, 0.5f)
                        animNormX += (targetNormX - animNormX) * lerp
                        animNormY += (targetNormY - animNormY) * lerp
                    }
                    invalidate()
                }
                start()
            }
        } else if (!shouldRun && animator != null) {
            animator?.cancel()
            animator = null
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 1. Subtle breathing edge aura while Action Guide is actively watching
        if (isGuidingActive) {
            val edgePulse = (sin(timeSec * 2.4f) * 0.5f + 0.5f)
            val edgeAlpha = (45 + (edgePulse * 75)).toInt()
            edgeAuraPaint.shader = LinearGradient(
                0f,
                0f,
                w,
                h,
                intArrayOf(
                    Color.argb(edgeAlpha, 34, 211, 238),
                    Color.argb(edgeAlpha, 167, 139, 250),
                    Color.argb(edgeAlpha, 52, 211, 153)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            edgeRect.set(dp(3f), dp(3f), w - dp(3f), h - dp(3f))
            canvas.drawRoundRect(edgeRect, dp(22f), dp(22f), edgeAuraPaint)
        }

        val target = currentTarget ?: return
        val cx = animNormX * w
        val cy = animNormY * h
        val baseRadius = (min(w, h) * (target.radiusPercent / 100f)).coerceIn(dp(26f), dp(78f))

        // 2. Arrival burst ripple when pointer lands on a new element
        val sinceLandMs = (System.currentTimeMillis() - lastUpdateAtMs).coerceAtLeast(0L)
        if (sinceLandMs in 0L..850L) {
            val t = sinceLandMs / 850f
            val burstRadius = baseRadius * (0.9f + t * 2.2f)
            val burstAlpha = ((1f - t) * 190).toInt().coerceIn(0, 255)
            ringPaint.shader = null
            ringPaint.color = Color.argb(burstAlpha, 103, 232, 249)
            ringPaint.strokeWidth = dp(3f) * (1f - t * 0.6f)
            canvas.drawCircle(cx, cy, burstRadius, ringPaint)
        }

        // 3. Soft radial magical aura
        val auraRadius = baseRadius * (1.85f + 0.15f * sin(timeSec * 3.2f))
        glowPaint.shader = RadialGradient(
            cx,
            cy,
            auraRadius,
            intArrayOf(
                Color.argb(120, 34, 211, 238),
                Color.argb(65, 167, 139, 250),
                Color.argb(0, 34, 211, 238)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, auraRadius, glowPaint)

        // 4. Expanding concentric pulse rings (3 staggered waves)
        for (wave in 0 until 3) {
            val phase = ((timeSec * 0.85f + wave * 0.333f) % 1f)
            val r = baseRadius * (0.52f + phase * 1.15f)
            val alpha = ((1f - phase) * (1f - phase) * 215).toInt().coerceIn(0, 255)
            ringPaint.shader = null
            ringPaint.strokeWidth = dp(2.6f - phase * 1.4f)
            ringPaint.color = if (wave % 2 == 0) {
                Color.argb(alpha, 34, 211, 238)
            } else {
                Color.argb(alpha, 167, 139, 250)
            }
            canvas.drawCircle(cx, cy, r, ringPaint)
        }

        // 5. Shape-specific focal guide (Ring / Arrow / Box)
        when (target.shape) {
            PointerShape.RING -> {
                val sweepShader = SweepGradient(
                    cx,
                    cy,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.parseColor("#22D3EE"),
                        Color.parseColor("#A78BFA"),
                        Color.parseColor("#34D399"),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.25f, 0.55f, 0.85f, 1f)
                )
                sweepMatrix.setRotate(timeSec * 150f, cx, cy)
                sweepShader.setLocalMatrix(sweepMatrix)
                sweepArcPaint.shader = sweepShader
                val orbitR = baseRadius * 0.84f
                boxRect.set(cx - orbitR, cy - orbitR, cx + orbitR, cy + orbitR)
                canvas.drawArc(boxRect, 0f, 360f, false, sweepArcPaint)

                // Crisp glowing center dot
                val dotPulse = 1f + 0.22f * sin(timeSec * 5.2f)
                glowPaint.shader = null
                glowPaint.color = Color.argb(230, 255, 255, 255)
                canvas.drawCircle(cx, cy, dp(5.5f) * dotPulse, glowPaint)
            }

            PointerShape.BOX -> {
                val halfW = baseRadius * 1.35f
                val halfH = baseRadius * 0.85f
                boxRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                ringPaint.strokeWidth = dp(2.8f)
                ringPaint.shader = LinearGradient(
                    boxRect.left,
                    boxRect.top,
                    boxRect.right,
                    boxRect.bottom,
                    Color.parseColor("#22D3EE"),
                    Color.parseColor("#A78BFA"),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(boxRect, dp(16f), dp(16f), ringPaint)
                ringPaint.shader = null
            }

            PointerShape.ARROW -> {
                val bounce = sin(timeSec * 5.5f) * dp(7f)
                val tipY = cy - dp(8f) + bounce
                val tailY = tipY - dp(34f)
                arrowPath.reset()
                arrowPath.moveTo(cx, tipY)
                arrowPath.lineTo(cx - dp(15f), tipY - dp(17f))
                arrowPath.lineTo(cx - dp(5f), tipY - dp(17f))
                arrowPath.lineTo(cx - dp(5f), tailY)
                arrowPath.lineTo(cx + dp(5f), tailY)
                arrowPath.lineTo(cx + dp(5f), tipY - dp(17f))
                arrowPath.lineTo(cx + dp(15f), tipY - dp(17f))
                arrowPath.close()

                glowPaint.shader = LinearGradient(
                    cx,
                    tailY,
                    cx,
                    tipY,
                    Color.parseColor("#A78BFA"),
                    Color.parseColor("#22D3EE"),
                    Shader.TileMode.CLAMP
                )
                canvas.drawPath(arrowPath, glowPaint)

                ringPaint.shader = null
                ringPaint.color = Color.WHITE
                ringPaint.strokeWidth = dp(1.5f)
                canvas.drawPath(arrowPath, ringPaint)
            }
        }

        // 6. Swirling magical stardust particles & twinkling sparkles
        for (p in particles) {
            val angle = p.angleOffset + timeSec * p.speed
            val wobble = sin(timeSec * 2.8f + p.phase) * dp(p.driftAmplitudeDp)
            val rx = baseRadius * p.orbitFactor + wobble
            val ry = baseRadius * (p.orbitFactor * 0.78f) + wobble * 0.7f
            val px = cx + cos(angle) * rx
            val py = cy + sin(angle) * ry - (sin(timeSec * 1.9f + p.phase) * dp(3f))

            val twinkle = (sin(timeSec * 4.5f + p.phase) * 0.5f + 0.5f)
            val alpha = (110 + twinkle * 145).toInt().coerceIn(0, 255)
            val r = dp(p.baseRadiusDp) * (0.7f + 0.55f * twinkle)

            particlePaint.color = Color.argb(
                alpha,
                Color.red(p.color),
                Color.green(p.color),
                Color.blue(p.color)
            )
            canvas.drawCircle(px, py, r, particlePaint)

            if (p.isSparkle && twinkle > 0.45f) {
                sparklePaint.color = Color.argb(alpha, 255, 255, 255)
                sparklePaint.strokeWidth = dp(1.2f)
                val arm = r * 2.2f
                canvas.drawLine(px - arm, py, px + arm, py, sparklePaint)
                canvas.drawLine(px, py - arm, px, py + arm, sparklePaint)
            }
        }

        // 7. Floating Glassmorphic Callout Pill ("Step 2 · Tap Notifications")
        val rawLabel = target.label.trim()
        if (rawLabel.isNotEmpty()) {
            val badgeText = if (target.stepNumber > 0) {
                "✦ Step ${target.stepNumber} · $rawLabel"
            } else {
                "✦ $rawLabel"
            }
            val textWidth = pillTextPaint.measureText(badgeText)
            val padH = dp(14f)
            val pillW = (textWidth + padH * 2f).coerceAtMost(w - dp(24f))
            val pillH = dp(34f)

            val placeBelow = cy < h * 0.20f
            val pillLeft = (cx - pillW / 2f).coerceIn(dp(12f), (w - pillW - dp(12f)).coerceAtLeast(dp(12f)))
            val pillTop = if (placeBelow) {
                (cy + baseRadius + dp(18f)).coerceAtMost(h - pillH - dp(24f))
            } else {
                (cy - baseRadius - pillH - dp(18f)).coerceAtLeast(dp(36f))
            }

            pillRect.set(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)
            canvas.drawRoundRect(pillRect, dp(17f), dp(17f), pillBgPaint)

            pillBorderPaint.shader = LinearGradient(
                pillRect.left,
                pillRect.top,
                pillRect.right,
                pillRect.bottom,
                Color.parseColor("#22D3EE"),
                Color.parseColor("#A78BFA"),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(pillRect, dp(17f), dp(17f), pillBorderPaint)

            val fm = pillTextPaint.fontMetrics
            val textY = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(badgeText, pillRect.left + padH, textY, pillTextPaint)
        }
    }
}
