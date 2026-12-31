package com.example.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.WindowInsets
import android.view.animation.LinearInterpolator
import androidx.annotation.RequiresApi
import com.example.data.model.PointerShape
import com.example.data.model.ScreenPointerTarget
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 120Hz GPU hardware-accelerated touch-through overlay (`FLAG_NOT_TOUCHABLE`) engineered for
 * edge-to-edge AMOLED displays (e.g., Galaxy S25 Ultra):
 * 1. Obsidian spotlight dimming vignette with a feathered rounded cutout framing exact target buttons.
 * 2. Android 13+ AGSL RuntimeShader iridescent aurora halo (with smooth Radial/Sweep fallback on API < 33).
 * 3. Plasma Bezier laser tether + animated light motes shooting from the floating bubble to the target.
 * 4. 42 swirling stardust particles, arrival shockwave bursts, corner reticle ticks & cutout-safe step pill.
 */
class MagicPointerOverlayView(context: Context) : View(context) {

    private data class MagicParticle(
        val phase: Float,
        val speed: Float,
        val baseRadiusDp: Float,
        val driftAmplitudeDp: Float,
        val color: Int,
        val isSparkle: Boolean,
        val ringScale: Float
    )

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density
    private fun sp(v: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        v,
        resources.displayMetrics
    )

    private val particles = Array(42) { i ->
        val palette = intArrayOf(
            Color.parseColor("#22D3EE"), // Electric Cyan
            Color.parseColor("#A78BFA"), // Aurora Violet
            Color.parseColor("#67E8F9"), // Ice Cyan
            Color.parseColor("#F0ABFC"), // Orchid Spark
            Color.parseColor("#34D399"), // Emerald Mist
            Color.WHITE
        )
        MagicParticle(
            phase = (i.toFloat() / 42f) * (2f * PI.toFloat()),
            speed = (0.55f + (i % 5) * 0.24f) * if (i % 2 == 0) 1f else -0.82f,
            baseRadiusDp = 1.4f + (i % 4) * 0.85f,
            driftAmplitudeDp = 5f + (i % 4) * 4.5f,
            color = palette[i % palette.size],
            isSparkle = i % 3 == 0,
            ringScale = 1.0f + (i % 4) * 0.14f
        )
    }

    private var currentTarget: ScreenPointerTarget? = null
    private var isGuidingActive: Boolean = false
    private var spotlightEnabled: Boolean = true

    // Smoothly interpolated target bounds (normalized 0..1)
    private var animNormX: Float = 0.5f
    private var animNormY: Float = 0.5f
    private var animLeftNorm: Float = 0.40f
    private var animTopNorm: Float = 0.45f
    private var animRightNorm: Float = 0.60f
    private var animBottomNorm: Float = 0.55f

    private var targetNormX: Float = 0.5f
    private var targetNormY: Float = 0.5f
    private var targetLeftNorm: Float = 0.40f
    private var targetTopNorm: Float = 0.45f
    private var targetRightNorm: Float = 0.60f
    private var targetBottomNorm: Float = 0.55f

    private var bubbleNormX: Float = 0.90f
    private var bubbleNormY: Float = 0.30f

    private var hasInitializedPos: Boolean = false
    private var lastUpdateAtMs: Long = 0L
    private var timeSec: Float = 0f

    private val sweepMatrix = Matrix()
    private val targetRect = RectF()
    private val expandedRect = RectF()
    private val cutoutRect = RectF()
    private val pillRect = RectF()
    private val edgeRect = RectF()
    private val spotlightPath = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val tetherPath = Path()
    private val arrowPath = Path()
    private val tetherMeasure = PathMeasure()
    private val motePos = FloatArray(2)

    private val spotlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(122, 5, 9, 20) // Obsidian #050914 spotlight veil
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val sweepArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(3.5f)
    }
    private val tetherGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(8f)
    }
    private val tetherCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(2.2f)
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
        color = Color.argb(238, 10, 15, 29)
    }
    private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.6f)
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textSize = sp(13f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val edgeAuraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(4.5f)
    }
    private val agslHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val agslHaloShader: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { createAgslAuroraShader() }.getOrNull()
    } else {
        null
    }

    private var animator: ValueAnimator? = null

    init {
        // Explicit hardware layer enables smooth 120Hz frame pacing and AGSL shaders on S25 Ultra.
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun updateBubbleCenter(normX: Float, normY: Float) {
        bubbleNormX = normX.coerceIn(0.02f, 0.98f)
        bubbleNormY = normY.coerceIn(0.02f, 0.98f)
        if (currentTarget != null) {
            invalidate()
        }
    }

    fun updateState(
        target: ScreenPointerTarget?,
        guidingActive: Boolean,
        spotlight: Boolean = true
    ) {
        isGuidingActive = guidingActive
        spotlightEnabled = spotlight
        if (target != null) {
            val nextX = (target.xPercent / 100f).coerceIn(0.02f, 0.98f)
            val nextY = (target.yPercent / 100f).coerceIn(0.02f, 0.98f)

            val (lNorm, tNorm, rNorm, bNorm) = if (target.hasExplicitBounds) {
                listOf(
                    (target.leftPercent!! / 100f).coerceIn(0.01f, 0.96f),
                    (target.topPercent!! / 100f).coerceIn(0.01f, 0.96f),
                    (target.rightPercent!! / 100f).coerceIn(0.04f, 0.99f),
                    (target.bottomPercent!! / 100f).coerceIn(0.04f, 0.99f)
                )
            } else {
                val r = (target.radiusPercent / 100f).coerceIn(0.04f, 0.20f)
                val halfW = if (target.shape == PointerShape.BOX) r * 1.45f else r * 0.95f
                val halfH = if (target.shape == PointerShape.BOX) r * 0.55f else r * 0.52f
                listOf(
                    (nextX - halfW).coerceIn(0.01f, 0.94f),
                    (nextY - halfH).coerceIn(0.01f, 0.94f),
                    (nextX + halfW).coerceIn(0.06f, 0.99f),
                    (nextY + halfH).coerceIn(0.06f, 0.99f)
                )
            }

            if (!hasInitializedPos) {
                animNormX = nextX
                animNormY = nextY
                animLeftNorm = lNorm
                animTopNorm = tNorm
                animRightNorm = rNorm
                animBottomNorm = bNorm
                hasInitializedPos = true
            }
            targetNormX = nextX
            targetNormY = nextY
            targetLeftNorm = lNorm
            targetTopNorm = tNorm
            targetRightNorm = max(rNorm, lNorm + 0.04f)
            targetBottomNorm = max(bNorm, tNorm + 0.025f)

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
                        val lerp = (dt * 11.5f).coerceIn(0.08f, 0.55f)
                        animNormX += (targetNormX - animNormX) * lerp
                        animNormY += (targetNormY - animNormY) * lerp
                        animLeftNorm += (targetLeftNorm - animLeftNorm) * lerp
                        animTopNorm += (targetTopNorm - animTopNorm) * lerp
                        animRightNorm += (targetRightNorm - animRightNorm) * lerp
                        animBottomNorm += (targetBottomNorm - animBottomNorm) * lerp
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

        // Safe-area insets (avoids Galaxy S25 Ultra center punch-hole and bottom gesture pill)
        val (safeTopPx, safeBottomPx) = readSafeVerticalInsets()

        // 1. Subtle aurora border breath while Action Guide is actively monitoring
        if (isGuidingActive) {
            val edgePulse = (sin(timeSec * 2.4f) * 0.5f + 0.5f)
            val edgeAlpha = (52 + (edgePulse * 82)).toInt().coerceIn(0, 255)
            edgeAuraPaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    Color.argb(edgeAlpha, 34, 211, 238),
                    Color.argb(edgeAlpha, 167, 139, 250),
                    Color.argb(edgeAlpha, 240, 171, 252),
                    Color.argb(edgeAlpha, 52, 211, 153)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            edgeRect.set(dp(2.5f), dp(2.5f), w - dp(2.5f), h - dp(2.5f))
            canvas.drawRoundRect(edgeRect, dp(24f), dp(24f), edgeAuraPaint)
        }

        val target = currentTarget ?: return

        targetRect.set(
            animLeftNorm * w,
            animTopNorm * h,
            animRightNorm * w,
            animBottomNorm * h
        )
        val cx = targetRect.centerX()
        val cy = targetRect.centerY()
        val cornerRadius = min(dp(18f), min(targetRect.width(), targetRect.height()) * 0.45f)

        // 2. Obsidian Spotlight Dimming Mask with rounded feathered cutout around the target button
        if (spotlightEnabled) {
            val pad = dp(6f)
            cutoutRect.set(
                (targetRect.left - pad).coerceAtLeast(0f),
                (targetRect.top - pad).coerceAtLeast(0f),
                (targetRect.right + pad).coerceAtMost(w),
                (targetRect.bottom + pad).coerceAtMost(h)
            )
            spotlightPath.reset()
            spotlightPath.addRect(0f, 0f, w, h, Path.Direction.CW)
            spotlightPath.addRoundRect(cutoutRect, cornerRadius + dp(4f), cornerRadius + dp(4f), Path.Direction.CW)
            canvas.drawPath(spotlightPath, spotlightPaint)
        }

        // 3. GPU AGSL RuntimeShader Iridescent Aurora Halo (Android 13+) or RadialGradient fallback
        val haloSpread = dp(56f)
        expandedRect.set(
            targetRect.left - haloSpread,
            targetRect.top - haloSpread,
            targetRect.right + haloSpread,
            targetRect.bottom + haloSpread
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslHaloShader is RuntimeShader) {
            drawAgslAuroraHalo(canvas, agslHaloShader, expandedRect, targetRect, cornerRadius)
        } else {
            val haloR = max(targetRect.width(), targetRect.height()) * 0.85f + dp(32f)
            glowPaint.shader = RadialGradient(
                cx, cy, haloR,
                intArrayOf(
                    Color.argb(135, 34, 211, 238),
                    Color.argb(72, 167, 139, 250),
                    Color.argb(0, 34, 211, 238)
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, haloR, glowPaint)
        }

        // 4. Arrival Shockwave Burst on new step transition
        val sinceLandMs = (System.currentTimeMillis() - lastUpdateAtMs).coerceAtLeast(0L)
        if (sinceLandMs in 0L..900L) {
            val t = sinceLandMs / 900f
            val expand = dp(6f) + t * dp(44f)
            val burstAlpha = ((1f - t) * (1f - t) * 235).toInt().coerceIn(0, 255)
            expandedRect.set(
                targetRect.left - expand,
                targetRect.top - expand,
                targetRect.right + expand,
                targetRect.bottom + expand
            )
            ringPaint.shader = null
            ringPaint.color = Color.argb(burstAlpha, 103, 232, 249)
            ringPaint.strokeWidth = dp(3.2f) * (1f - t * 0.55f)
            canvas.drawRoundRect(expandedRect, cornerRadius + expand * 0.35f, cornerRadius + expand * 0.35f, ringPaint)
        }

        // 5. Plasma Laser Tether connecting floating Bubble Center -> Target Button Edge
        drawPlasmaLaserTether(canvas, w, h, targetRect)

        // 6. Pulsing concentric energy outlines hugging the exact button rectangle
        for (wave in 0 until 2) {
            val phase = ((timeSec * 0.9f + wave * 0.5f) % 1f)
            val expand = phase * dp(22f)
            val alpha = ((1f - phase) * (1f - phase) * 205).toInt().coerceIn(0, 255)
            expandedRect.set(
                targetRect.left - expand,
                targetRect.top - expand,
                targetRect.right + expand,
                targetRect.bottom + expand
            )
            ringPaint.shader = null
            ringPaint.strokeWidth = dp(2.4f - phase * 1.2f)
            ringPaint.color = if (wave == 0) {
                Color.argb(alpha, 34, 211, 238)
            } else {
                Color.argb(alpha, 240, 171, 252)
            }
            canvas.drawRoundRect(expandedRect, cornerRadius + expand * 0.4f, cornerRadius + expand * 0.4f, ringPaint)
        }

        // 7. Primary Crisp Focal Framing (Box / Ring / Arrow)
        drawTargetFocalFrame(canvas, target, targetRect, cornerRadius, cx, cy)

        // 8. Swirling Stardust Particles & 4-point Starbursts around target perimeter
        drawStardustSwarm(canvas, targetRect)

        // 9. Cutout & Gesture-Bar Safe Glassmorphic Step Callout Pill
        drawCalloutPill(canvas, target, targetRect, w, h, safeTopPx, safeBottomPx)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawAgslAuroraHalo(
        canvas: Canvas,
        shader: RuntimeShader,
        bounds: RectF,
        innerBox: RectF,
        cornerRadius: Float
    ) {
        shader.setFloatUniform("uCenter", innerBox.centerX(), innerBox.centerY())
        shader.setFloatUniform("uHalfSize", innerBox.width() * 0.5f, innerBox.height() * 0.5f)
        shader.setFloatUniform("uCorner", cornerRadius)
        shader.setFloatUniform("uTime", timeSec)
        agslHaloPaint.shader = shader
        canvas.drawRect(bounds, agslHaloPaint)
    }

    private fun drawPlasmaLaserTether(
        canvas: Canvas,
        w: Float,
        h: Float,
        targetBox: RectF
    ) {
        val bx = bubbleNormX * w
        val by = bubbleNormY * h
        // Nearest point on target rectangle edge to the floating bubble
        val ex = bx.coerceIn(targetBox.left, targetBox.right)
        val ey = by.coerceIn(targetBox.top, targetBox.bottom)
        val dx = ex - bx
        val dy = ey - by
        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
        if (dist < dp(24f)) return

        // Smooth curved Bezier tether arched gently upward/inward
        val midX = (bx + ex) * 0.5f
        val midY = (by + ey) * 0.5f
        val perpX = -dy * 0.14f
        val perpY = dx * 0.14f

        tetherPath.reset()
        tetherPath.moveTo(bx, by)
        tetherPath.quadTo(midX + perpX, midY + perpY, ex, ey)

        tetherGlowPaint.shader = LinearGradient(
            bx, by, ex, ey,
            intArrayOf(
                Color.argb(35, 167, 139, 250),
                Color.argb(125, 34, 211, 238),
                Color.argb(190, 240, 171, 252)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(tetherPath, tetherGlowPaint)

        tetherCorePaint.shader = LinearGradient(
            bx, by, ex, ey,
            intArrayOf(
                Color.argb(90, 167, 139, 250),
                Color.argb(235, 103, 232, 249),
                Color.argb(255, 255, 255, 255)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(tetherPath, tetherCorePaint)

        // Traveling plasma light motes gliding from bubble -> target button
        tetherMeasure.setPath(tetherPath, false)
        val pathLen = tetherMeasure.length
        if (pathLen > 1f) {
            for (m in 0 until 4) {
                val frac = ((timeSec * 0.95f + m * 0.25f) % 1f)
                if (tetherMeasure.getPosTan(pathLen * frac, motePos, null)) {
                    val alpha = (sin(frac * PI).toFloat() * 255f).toInt().coerceIn(0, 255)
                    particlePaint.color = Color.argb(alpha, 165, 243, 252)
                    canvas.drawCircle(motePos[0], motePos[1], dp(3.6f), particlePaint)
                    particlePaint.color = Color.argb(alpha, 255, 255, 255)
                    canvas.drawCircle(motePos[0], motePos[1], dp(1.9f), particlePaint)
                }
            }
        }
    }

    private fun drawTargetFocalFrame(
        canvas: Canvas,
        target: ScreenPointerTarget,
        rect: RectF,
        cornerRadius: Float,
        cx: Float,
        cy: Float
    ) {
        if (target.hasExplicitBounds || target.shape == PointerShape.BOX) {
            // Sweeping prismatic border right around the real button bounds
            val sweepShader = SweepGradient(
                cx, cy,
                intArrayOf(
                    Color.parseColor("#22D3EE"),
                    Color.parseColor("#A78BFA"),
                    Color.parseColor("#F0ABFC"),
                    Color.parseColor("#34D399"),
                    Color.parseColor("#22D3EE")
                ),
                null
            )
            sweepMatrix.setRotate(timeSec * 120f, cx, cy)
            sweepShader.setLocalMatrix(sweepMatrix)
            sweepArcPaint.shader = sweepShader
            sweepArcPaint.strokeWidth = dp(2.8f)
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, sweepArcPaint)

            // Crisp glowing corner L-brackets
            val bracketLen = min(dp(14f), min(rect.width(), rect.height()) * 0.32f)
            ringPaint.shader = null
            ringPaint.color = Color.WHITE
            ringPaint.strokeWidth = dp(2.2f)
            // Top-Left
            canvas.drawLine(rect.left, rect.top + bracketLen, rect.left, rect.top, ringPaint)
            canvas.drawLine(rect.left, rect.top, rect.left + bracketLen, rect.top, ringPaint)
            // Top-Right
            canvas.drawLine(rect.right - bracketLen, rect.top, rect.right, rect.top, ringPaint)
            canvas.drawLine(rect.right, rect.top, rect.right, rect.top + bracketLen, ringPaint)
            // Bottom-Left
            canvas.drawLine(rect.left, rect.bottom - bracketLen, rect.left, rect.bottom, ringPaint)
            canvas.drawLine(rect.left, rect.bottom, rect.left + bracketLen, rect.bottom, ringPaint)
            // Bottom-Right
            canvas.drawLine(rect.right - bracketLen, rect.bottom, rect.right, rect.bottom, ringPaint)
            canvas.drawLine(rect.right, rect.bottom - bracketLen, rect.right, rect.bottom, ringPaint)
        } else {
            val orbitR = min(rect.width(), rect.height()) * 0.5f
            val sweepShader = SweepGradient(
                cx, cy,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.parseColor("#22D3EE"),
                    Color.parseColor("#A78BFA"),
                    Color.parseColor("#F0ABFC"),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.25f, 0.55f, 0.85f, 1f)
            )
            sweepMatrix.setRotate(timeSec * 155f, cx, cy)
            sweepShader.setLocalMatrix(sweepMatrix)
            sweepArcPaint.shader = sweepShader
            sweepArcPaint.strokeWidth = dp(3.4f)
            expandedRect.set(cx - orbitR, cy - orbitR, cx + orbitR, cy + orbitR)
            canvas.drawArc(expandedRect, 0f, 360f, false, sweepArcPaint)

            val dotPulse = 1f + 0.22f * sin(timeSec * 5.2f)
            glowPaint.shader = null
            glowPaint.color = Color.argb(240, 255, 255, 255)
            canvas.drawCircle(cx, cy, dp(5.2f) * dotPulse, glowPaint)
        }

        if (target.shape == PointerShape.ARROW) {
            val bounce = sin(timeSec * 5.5f) * dp(6f)
            val tipY = rect.top - dp(4f) + bounce
            val tailY = tipY - dp(30f)
            arrowPath.reset()
            arrowPath.moveTo(cx, tipY)
            arrowPath.lineTo(cx - dp(13f), tipY - dp(15f))
            arrowPath.lineTo(cx - dp(4.5f), tipY - dp(15f))
            arrowPath.lineTo(cx - dp(4.5f), tailY)
            arrowPath.lineTo(cx + dp(4.5f), tailY)
            arrowPath.lineTo(cx + dp(4.5f), tipY - dp(15f))
            arrowPath.lineTo(cx + dp(13f), tipY - dp(15f))
            arrowPath.close()

            glowPaint.shader = LinearGradient(
                cx, tailY, cx, tipY,
                Color.parseColor("#F0ABFC"),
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

    private fun drawStardustSwarm(canvas: Canvas, rect: RectF) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val halfW = rect.width() * 0.5f + dp(14f)
        val halfH = rect.height() * 0.5f + dp(12f)

        for (p in particles) {
            val angle = p.phase + timeSec * p.speed
            val wobble = sin(timeSec * 2.9f + p.phase) * dp(p.driftAmplitudeDp)
            val rx = halfW * p.ringScale + wobble
            val ry = halfH * p.ringScale + wobble * 0.65f
            val px = cx + cos(angle) * rx
            val py = cy + sin(angle) * ry - sin(timeSec * 2.1f + p.phase) * dp(2.5f)

            val twinkle = sin(timeSec * 4.8f + p.phase) * 0.5f + 0.5f
            val alpha = (115 + twinkle * 140).toInt().coerceIn(0, 255)
            val r = dp(p.baseRadiusDp) * (0.72f + 0.55f * twinkle)

            particlePaint.color = Color.argb(
                alpha,
                Color.red(p.color),
                Color.green(p.color),
                Color.blue(p.color)
            )
            canvas.drawCircle(px, py, r, particlePaint)

            if (p.isSparkle && twinkle > 0.42f) {
                sparklePaint.color = Color.argb(alpha, 255, 255, 255)
                sparklePaint.strokeWidth = dp(1.25f)
                val arm = r * 2.4f
                canvas.drawLine(px - arm, py, px + arm, py, sparklePaint)
                canvas.drawLine(px, py - arm, px, py + arm, sparklePaint)
            }
        }
    }

    private fun drawCalloutPill(
        canvas: Canvas,
        target: ScreenPointerTarget,
        rect: RectF,
        w: Float,
        h: Float,
        safeTopPx: Float,
        safeBottomPx: Float
    ) {
        val rawLabel = target.label.trim()
        if (rawLabel.isEmpty()) return

        val snapTag = if (target.snappedToBounds) "◎ " else "✦ "
        val badgeText = if (target.stepNumber > 0) {
            "${snapTag}Step ${target.stepNumber} · $rawLabel"
        } else {
            "$snapTag$rawLabel"
        }
        val textWidth = pillTextPaint.measureText(badgeText)
        val padH = dp(14f)
        val pillW = (textWidth + padH * 2f).coerceAtMost(w - dp(24f))
        val pillH = dp(34f)

        val minTop = safeTopPx + dp(10f)
        val maxTop = (h - safeBottomPx - pillH - dp(12f)).coerceAtLeast(minTop)

        val spaceAbove = rect.top - minTop
        val placeBelow = spaceAbove < (pillH + dp(18f))

        val pillLeft = (rect.centerX() - pillW / 2f)
            .coerceIn(dp(12f), (w - pillW - dp(12f)).coerceAtLeast(dp(12f)))
        val pillTop = if (placeBelow) {
            (rect.bottom + dp(16f)).coerceIn(minTop, maxTop)
        } else {
            (rect.top - pillH - dp(16f)).coerceIn(minTop, maxTop)
        }

        pillRect.set(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)
        canvas.drawRoundRect(pillRect, dp(17f), dp(17f), pillBgPaint)

        pillBorderPaint.shader = LinearGradient(
            pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
            intArrayOf(
                Color.parseColor("#22D3EE"),
                Color.parseColor("#A78BFA"),
                Color.parseColor("#F0ABFC")
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(pillRect, dp(17f), dp(17f), pillBorderPaint)

        val fm = pillTextPaint.fontMetrics
        val textY = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(badgeText, pillRect.left + padH, textY, pillTextPaint)
    }

    private fun readSafeVerticalInsets(): Pair<Float, Float> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = rootWindowInsets?.getInsetsIgnoringVisibility(
                WindowInsets.Type.displayCutout() or WindowInsets.Type.systemBars()
            )
            if (insets != null) {
                return max(insets.top.toFloat(), dp(42f)) to max(insets.bottom.toFloat(), dp(26f))
            }
        }
        return dp(44f) to dp(28f)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun createAgslAuroraShader(): RuntimeShader = RuntimeShader(
        """
        uniform float2 uCenter;
        uniform float2 uHalfSize;
        uniform float uCorner;
        uniform float uTime;

        half4 main(in float2 fragCoord) {
            float2 d = abs(fragCoord - uCenter) - max(uHalfSize - uCorner, float2(0.0));
            float dist = length(max(d, float2(0.0))) + min(max(d.x, d.y), 0.0) - uCorner;
            float ring = exp(-abs(dist) / 22.0);
            float inner = smoothstep(10.0, -6.0, dist) * 0.16;
            float angle = atan(fragCoord.y - uCenter.y, fragCoord.x - uCenter.x);
            float wave = 0.5 + 0.5 * sin(angle * 3.0 - uTime * 3.2);
            float wave2 = 0.5 + 0.5 * cos(angle * 2.0 + uTime * 2.4);
            half3 cyan = half3(0.133, 0.827, 0.933);
            half3 violet = half3(0.655, 0.545, 0.980);
            half3 orchid = half3(0.941, 0.671, 0.988);
            half3 col = mix(cyan, violet, half(wave));
            col = mix(col, orchid, half(wave2 * 0.45));
            float alpha = clamp(ring * 0.72 + inner, 0.0, 0.85);
            return half4(col * alpha, alpha);
        }
        """.trimIndent()
    )
}
