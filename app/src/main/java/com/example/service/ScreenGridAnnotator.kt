package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.data.model.PointerShape
import com.example.data.model.ScreenPointerTarget
import com.example.data.model.UiElementAnchor
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hybrid screen localization helper tailored for tall 19.5:9 displays (Galaxy S25 Ultra):
 * 1. Computes clean 16x16 luminance fingerprints BEFORE drawing any annotation.
 * 2. Draws an unobtrusive 0..100 percentage coordinate ruler + subtle 10% intersection dots
 *    ONLY onto the outbound JPEG copy sent to Gemini (never visible on the user's screen).
 * 3. Formats compact [UI_ANCHORS] bounds & snaps AI pointer/tap tool calls onto exact button Rects.
 */
object ScreenGridAnnotator {

    private const val GRID_SIZE = 16

    fun processAndEncodeFrame(
        source: Bitmap,
        maxWidth: Int,
        jpegQuality: Int,
        drawGrid: Boolean,
        uiAnchors: List<UiElementAnchor>
    ): CapturedFrame {
        val targetMax = maxWidth.coerceIn(360, 1080)
        val scaled = if (source.width > targetMax) {
            val ratio = targetMax.toFloat() / source.width.toFloat()
            val newHeight = (source.height * ratio).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, targetMax, newHeight, true).also {
                if (it !== source) source.recycle()
            }
        } else {
            source
        }

        // Compute luminance fingerprint from clean, unannotated pixels.
        val lumGrid = computeLuminanceGrid(scaled)

        val outboundBitmap = if (drawGrid) {
            val mutableCopy = scaled.copy(Bitmap.Config.ARGB_8888, true)
            if (mutableCopy != null) {
                scaled.recycle()
                drawSubtleCoordinateGrid(mutableCopy)
                mutableCopy
            } else {
                scaled
            }
        } else {
            scaled
        }

        val out = ByteArrayOutputStream()
        outboundBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(30, 90), out)
        val bytes = out.toByteArray()
        val w = outboundBitmap.width
        val h = outboundBitmap.height
        outboundBitmap.recycle()

        return CapturedFrame(
            jpegBytes = bytes,
            width = w,
            height = h,
            luminanceGrid = lumGrid,
            uiAnchors = uiAnchors
        )
    }

    fun computeLuminanceGrid(bitmap: Bitmap): IntArray {
        val thumb = Bitmap.createScaledBitmap(bitmap, GRID_SIZE, GRID_SIZE, true)
        val totalPixels = GRID_SIZE * GRID_SIZE
        val argbPixels = IntArray(totalPixels)
        thumb.getPixels(argbPixels, 0, GRID_SIZE, 0, 0, GRID_SIZE, GRID_SIZE)
        thumb.recycle()
        return IntArray(totalPixels) { idx ->
            val px = argbPixels[idx]
            (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
        }
    }

    /**
     * Draws subtle edge percentage markers (10..90) and faint 10% intersection micro-dots
     * so Gemini reads screen percentages with high spatial accuracy without blocking UI text.
     */
    fun drawSubtleCoordinateGrid(bitmap: Bitmap) {
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val scale = (w / 1080f).coerceIn(0.45f, 1.2f)

        val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * scale
            color = Color.argb(30, 34, 211, 238)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(58, 34, 211, 238)
        }
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(145, 7, 11, 20)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 165, 243, 252)
            textSize = 18f * scale
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pillRect = RectF()
        val dotRadius = 2.6f * scale

        for (step in 1..9) {
            val pct = step * 10
            val x = w * (pct / 100f)
            val y = h * (pct / 100f)

            // Faint vertical & horizontal tick lines (short edge ticks + subtle dashed look via low alpha)
            canvas.drawLine(x, 0f, x, 16f * scale, gridLinePaint)
            canvas.drawLine(x, h - 16f * scale, x, h, gridLinePaint)
            canvas.drawLine(0f, y, 16f * scale, y, gridLinePaint)
            canvas.drawLine(w - 16f * scale, y, w, y, gridLinePaint)

            // Tiny intersection micro-dots inside the screen (unobtrusive for OCR)
            for (cross in 1..9) {
                val cx = w * (cross / 10f)
                canvas.drawCircle(cx, y, dotRadius, dotPaint)
            }

            // Edge ruler badges along left edge (avoiding center punch-hole and rounded corners)
            if (step in 1..9) {
                val tag = pct.toString()
                val bw = 30f * scale
                val bh = 22f * scale
                pillRect.set(4f * scale, y - bh / 2f, 4f * scale + bw, y + bh / 2f)
                canvas.drawRoundRect(pillRect, 6f * scale, 6f * scale, pillBgPaint)
                val fm = labelPaint.fontMetrics
                canvas.drawText(
                    tag,
                    pillRect.centerX(),
                    pillRect.centerY() - (fm.ascent + fm.descent) / 2f,
                    labelPaint
                )
            }

            // Top X-axis numbers (skip 50% top center to avoid S25 Ultra punch hole)
            if (step != 5) {
                val tag = pct.toString()
                val bw = 30f * scale
                val bh = 20f * scale
                pillRect.set(x - bw / 2f, 6f * scale, x + bw / 2f, 6f * scale + bh)
                canvas.drawRoundRect(pillRect, 6f * scale, 6f * scale, pillBgPaint)
                val fm = labelPaint.fontMetrics
                canvas.drawText(
                    tag,
                    pillRect.centerX(),
                    pillRect.centerY() - (fm.ascent + fm.descent) / 2f,
                    labelPaint
                )
            }
        }
    }

    /**
     * Produces a compact list of real Android UI bounds to pair with the screenshot.
     */
    fun formatAnchorsForPrompt(anchors: List<UiElementAnchor>, maxItems: Int = 38): String {
        if (anchors.isEmpty()) return ""
        return buildString {
            append("[UI_ANCHORS (x1..x2, y1..y2 in % of full screen) — pass matching anchor_text or bounds to show_screen_pointer:]\n")
            anchors.take(maxItems).forEach { item ->
                val cleanLabel = item.label.replace("\n", " ").trim().take(42)
                append("#${item.index} \"$cleanLabel\" [${item.leftPercent.roundToInt()}..${item.rightPercent.roundToInt()}, ${item.topPercent.roundToInt()}..${item.bottomPercent.roundToInt()}]")
                append(" center=(${item.centerXPercent.roundToInt()},${item.centerYPercent.roundToInt()})")
                if (!item.clickable && item.scrollable) append(" (scrollable)")
                append('\n')
            }
        }.trim()
    }

    /**
     * Resolves a Gemini `show_screen_pointer` tool call onto exact UI button bounds when matched,
     * falling back seamlessly to explicit AI box bounds or grid-calibrated center + radius.
     */
    fun resolvePointerTarget(
        args: Map<String, String>,
        anchors: List<UiElementAnchor>,
        stepNumber: Int,
        fallbackInstruction: String
    ): ScreenPointerTarget {
        val rawX = args["x_percent"]?.toFloatOrNull()?.coerceIn(2f, 98f)
        val rawY = args["y_percent"]?.toFloatOrNull()?.coerceIn(2f, 98f)
        val x1 = args["x1_percent"]?.toFloatOrNull()?.coerceIn(1f, 99f)
        val y1 = args["y1_percent"]?.toFloatOrNull()?.coerceIn(1f, 99f)
        val x2 = args["x2_percent"]?.toFloatOrNull()?.coerceIn(1f, 99f)
        val y2 = args["y2_percent"]?.toFloatOrNull()?.coerceIn(1f, 99f)

        val anchorQuery = args["anchor_text"]?.trim().orEmpty()
        val label = args["label"]?.trim().orEmpty().take(36)
        val instruction = args["instruction"]?.trim().orEmpty().ifBlank { fallbackInstruction }
        val shape = PointerShape.fromTag(args["shape"])
        val radiusPct = (args["radius_percent"]?.toFloatOrNull() ?: 8f).coerceIn(4f, 22f)

        val estX = rawX ?: if (x1 != null && x2 != null) (x1 + x2) / 2f else 50f
        val estY = rawY ?: if (y1 != null && y2 != null) (y1 + y2) / 2f else 50f

        val matchedAnchor = findBestMatchingAnchor(
            anchors = anchors,
            anchorText = anchorQuery,
            label = label,
            estX = estX,
            estY = estY
        )

        val now = System.currentTimeMillis()
        if (matchedAnchor != null) {
            return ScreenPointerTarget(
                xPercent = matchedAnchor.centerXPercent.coerceIn(2f, 98f),
                yPercent = matchedAnchor.centerYPercent.coerceIn(2f, 98f),
                radiusPercent = max(
                    4.5f,
                    min(18f, max(matchedAnchor.rightPercent - matchedAnchor.leftPercent, matchedAnchor.bottomPercent - matchedAnchor.topPercent) * 0.55f)
                ),
                leftPercent = matchedAnchor.leftPercent,
                topPercent = matchedAnchor.topPercent,
                rightPercent = matchedAnchor.rightPercent,
                bottomPercent = matchedAnchor.bottomPercent,
                anchorText = matchedAnchor.label,
                snappedToBounds = true,
                shape = if (shape == PointerShape.ARROW) PointerShape.ARROW else PointerShape.BOX,
                label = label.ifBlank { matchedAnchor.label.take(32) },
                stepInstruction = instruction,
                stepNumber = stepNumber,
                updatedAtMs = now
            )
        }

        // Fallback to explicit AI-supplied bounding box if valid
        val hasValidExplicitBox = x1 != null && y1 != null && x2 != null && y2 != null &&
            (x2 - x1) >= 2f && (y2 - y1) >= 1.5f
        if (hasValidExplicitBox) {
            val l = min(x1!!, x2!!)
            val r = max(x1, x2)
            val t = min(y1!!, y2!!)
            val b = max(y1, y2)
            return ScreenPointerTarget(
                xPercent = ((l + r) / 2f).coerceIn(2f, 98f),
                yPercent = ((t + b) / 2f).coerceIn(2f, 98f),
                radiusPercent = radiusPct,
                leftPercent = l,
                topPercent = t,
                rightPercent = r,
                bottomPercent = b,
                anchorText = anchorQuery,
                snappedToBounds = false,
                shape = shape,
                label = label.ifBlank { "Step $stepNumber" },
                stepInstruction = instruction,
                stepNumber = stepNumber,
                updatedAtMs = now
            )
        }

        return ScreenPointerTarget(
            xPercent = estX,
            yPercent = estY,
            radiusPercent = radiusPct,
            anchorText = anchorQuery,
            snappedToBounds = false,
            shape = shape,
            label = label.ifBlank { "Step $stepNumber" },
            stepInstruction = instruction,
            stepNumber = stepNumber,
            updatedAtMs = now
        )
    }

    fun resolveTapCoordinates(
        args: Map<String, String>,
        anchors: List<UiElementAnchor>
    ): Pair<Float, Float> {
        val rawX = (args["x_percent"]?.toFloatOrNull() ?: 50f).coerceIn(2f, 98f)
        val rawY = (args["y_percent"]?.toFloatOrNull() ?: 50f).coerceIn(2f, 98f)
        val anchorQuery = args["anchor_text"]?.trim().orEmpty()
        val matched = findBestMatchingAnchor(anchors, anchorQuery, "", rawX, rawY)
        return if (matched != null) {
            matched.centerXPercent.coerceIn(2f, 98f) to matched.centerYPercent.coerceIn(2f, 98f)
        } else {
            rawX to rawY
        }
    }

    private fun findBestMatchingAnchor(
        anchors: List<UiElementAnchor>,
        anchorText: String,
        label: String,
        estX: Float,
        estY: Float
    ): UiElementAnchor? {
        if (anchors.isEmpty()) return null

        val cleanedLabel = label
            .removePrefix("Tap ")
            .removePrefix("Press ")
            .removePrefix("Open ")
            .removePrefix("Select ")
            .removePrefix("Click ")
            .trim()
        val queries = listOf(anchorText, cleanedLabel)
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 }
            .distinct()

        // 1. Exact or strong substring match prioritized by proximity to (estX, estY)
        for (q in queries) {
            val exact = anchors.filter { it.label.trim().lowercase() == q }
            if (exact.isNotEmpty()) {
                val nearest = exact.minBy { it.distanceTo(estX, estY) }
                if (nearest.distanceTo(estX, estY) <= 45f || exact.size == 1) {
                    return nearest
                }
            }
            val partial = anchors.filter {
                val cand = it.label.trim().lowercase()
                cand.contains(q) || (cand.length >= 3 && q.contains(cand))
            }
            if (partial.isNotEmpty()) {
                val nearest = partial.minBy { it.distanceTo(estX, estY) }
                if (nearest.distanceTo(estX, estY) <= 32f || partial.size == 1) {
                    return nearest
                }
            }
        }

        // 2. Spatial snap: if AI pointed directly inside a clickable UI node (not a giant whole-screen container)
        val containing = anchors.filter { anchor ->
            val widthPct = anchor.rightPercent - anchor.leftPercent
            val heightPct = anchor.bottomPercent - anchor.topPercent
            anchor.clickable &&
                heightPct <= 24f &&
                !(widthPct > 94f && heightPct > 30f) &&
                anchor.containsPoint(estX, estY, marginPct = 2.0f)
        }
        if (containing.isNotEmpty()) {
            // Prefer the smallest (most specific) UI element containing that point
            return containing.minBy {
                (it.rightPercent - it.leftPercent) * (it.bottomPercent - it.topPercent) +
                    abs(it.centerYPercent - estY) * 0.5f
            }
        }

        return null
    }
}
