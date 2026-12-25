package com.noteflow.m2

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.toArgb
import androidx.ink.brush.Brush
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object StrokeEraser {

    fun hitsStroke(stroke: Stroke, x: Float, y: Float, radiusPx: Float = 28f): Boolean {
        val inputs = stroke.inputs
        val count = inputs.size
        if (count == 0) return false
        val scratch = StrokeInput()
        val threshold = radiusPx + stroke.brush.size * 0.5f
        for (i in 0 until count) {
            inputs.populate(i, scratch)
            if (hypot(scratch.x - x, scratch.y - y) <= threshold) return true
        }
        return false
    }

    fun strokeBounds(stroke: Stroke): Rect? {
        val inputs = stroke.inputs
        if (inputs.size == 0) return null
        val s = StrokeInput()
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in 0 until inputs.size) {
            inputs.populate(i, s)
            if (s.x < minX) minX = s.x
            if (s.y < minY) minY = s.y
            if (s.x > maxX) maxX = s.x
            if (s.y > maxY) maxY = s.y
        }
        return Rect(minX, minY, maxX, maxY)
    }

    fun strokesIntersectRect(stroke: Stroke, rect: Rect): Boolean {
        val inputs = stroke.inputs
        if (inputs.size == 0) return false
        val s = StrokeInput()
        val pad = stroke.brush.size * 0.5f + 10f
        for (i in 0 until inputs.size) {
            inputs.populate(i, s)
            if (s.x >= rect.left - pad && s.x <= rect.right + pad &&
                s.y >= rect.top - pad && s.y <= rect.bottom + pad
            ) {
                return true
            }
        }
        return false
    }
}

object ScribbleDetector {

    /**
     * Detects rapid back-and-forth scribble gestures (>= 3 sharp direction reversals with
     * dense path coverage) so Scribble-to-Erase removes crossed strokes without leaving Pen mode.
     */
    fun detectScribbleRect(stroke: Stroke): Rect? {
        val inputs = stroke.inputs
        val n = inputs.size
        if (n < 14) return null

        val pts = ArrayList<Offset>(n)
        val scratch = StrokeInput()
        for (i in 0 until n) {
            inputs.populate(i, scratch)
            pts.add(Offset(scratch.x, scratch.y))
        }

        // Subsample points at least 10px apart so micro-jitter doesn't count as reversals
        val sampled = ArrayList<Offset>()
        sampled.add(pts.first())
        for (p in pts) {
            if (hypot(p.x - sampled.last().x, p.y - sampled.last().y) >= 10f) {
                sampled.add(p)
            }
        }
        if (sampled.size < 6) return null

        var totalPathLen = 0f
        var reversals = 0
        var prevDx = 0f
        var prevDy = 0f
        var hasPrev = false

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE

        for (i in 0 until sampled.size) {
            val p = sampled[i]
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
            if (i > 0) {
                val dx = p.x - sampled[i - 1].x
                val dy = p.y - sampled[i - 1].y
                val len = hypot(dx, dy)
                totalPathLen += len
                if (len > 1f) {
                    val nx = dx / len
                    val ny = dy / len
                    if (hasPrev) {
                        val dot = prevDx * nx + prevDy * ny
                        if (dot < -0.45f) {
                            reversals++
                        }
                    }
                    prevDx = nx
                    prevDy = ny
                    hasPrev = true
                }
            }
        }

        val width = (maxX - minX).coerceAtLeast(1f)
        val height = (maxY - minY).coerceAtLeast(1f)
        val diag = hypot(width, height).coerceAtLeast(1f)

        // A scribble has >= 3 sharp zig-zag reversals and path length >= 2.4x its bounding diagonal
        return if (reversals >= 3 && totalPathLen >= diag * 2.4f && diag >= 28f) {
            Rect(minX, minY, maxX, maxY)
        } else {
            null
        }
    }
}

object ShapeRecognizer {

    /**
     * Recognizes held/clean geometric strokes (Line, Circle/Ellipse, Rectangle, Triangle)
     * when Hold-to-Draw Shape is enabled.
     * Triggers when the user pauses at the end of a stroke (dwell >= 220ms) OR draws a very clean shape.
     */
    fun tryRecognizeShape(
        stroke: Stroke,
        isDashed: Boolean,
    ): CanvasShape? {
        val inputs = stroke.inputs
        val n = inputs.size
        if (n < 8) return null

        val pts = ArrayList<Offset>(n)
        val times = LongArray(n)
        val scratch = StrokeInput()
        for (i in 0 until n) {
            inputs.populate(i, scratch)
            pts.add(Offset(scratch.x, scratch.y))
            times[i] = scratch.elapsedTimeMillis
        }

        // Measure end-of-stroke dwell (hold)
        val endPt = pts.last()
        val endTime = times.last()
        var dwellStart = endTime
        for (i in n - 1 downTo 0) {
            if (hypot(pts[i].x - endPt.x, pts[i].y - endPt.y) <= 18f) {
                dwellStart = times[i]
            } else {
                break
            }
        }
        val heldMs = endTime - dwellStart
        if (heldMs < 220L) return null

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var pathLen = 0f
        for (i in pts.indices) {
            val p = pts[i]
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
            if (i > 0) pathLen += hypot(p.x - pts[i - 1].x, p.y - pts[i - 1].y)
        }

        val w = (maxX - minX).coerceAtLeast(1f)
        val h = (maxY - minY).coerceAtLeast(1f)
        val diag = hypot(w, h)
        if (diag < 35f || pathLen < 35f) return null

        val start = pts.first()
        val endDist = hypot(endPt.x - start.x, endPt.y - start.y)

        // 1. Straight line check (open stroke, path length close to direct distance)
        if (endDist > diag * 0.65f && pathLen <= endDist * 1.18f) {
            val cx = (start.x + endPt.x) / 2f
            val cy = (start.y + endPt.y) / 2f
            val dx = endPt.x - start.x
            val dy = endPt.y - start.y
            return CanvasShape(
                kind = ShapeKind.LINE,
                centerX = cx,
                centerY = cy,
                width = max(abs(dx), 40f),
                height = max(abs(dy), 40f),
                colorIntArgb = android.graphics.Color.toArgb(stroke.brush.colorLong),
                strokeWidth = stroke.brush.size.coerceIn(2f, 24f),
                isDashed = isDashed,
                lineDx = dx / 2f,
                lineDy = dy / 2f,
            )
        }

        // Closed shape checks (start near end)
        if (endDist <= diag * 0.42f && w >= 28f && h >= 28f) {
            val cx = (minX + maxX) / 2f
            val cy = (minY + maxY) / 2f
            val rx = (w / 2f).coerceAtLeast(14f)
            val ry = (h / 2f).coerceAtLeast(14f)

            // 2. Ellipse / Circle normalized radial error
            var radialErrSum = 0f
            for (p in pts) {
                val nx = (p.x - cx) / rx
                val ny = (p.y - cy) / ry
                val r = sqrt(nx * nx + ny * ny)
                radialErrSum += abs(r - 1f)
            }
            val meanRadialErr = radialErrSum / pts.size

            // Count sharp corners to distinguish triangle vs rectangle vs ellipse
            val corners = countCorners(pts, diag * 0.08f)

            val kind = when {
                meanRadialErr < 0.20f && corners <= 2 -> ShapeKind.ELLIPSE
                corners == 3 -> ShapeKind.TRIANGLE
                corners >= 4 -> ShapeKind.RECTANGLE
                meanRadialErr < 0.28f -> ShapeKind.ELLIPSE
                else -> ShapeKind.RECTANGLE
            }

            return CanvasShape(
                kind = kind,
                centerX = cx,
                centerY = cy,
                width = w,
                height = h,
                rotationDegrees = 0f,
                colorIntArgb = android.graphics.Color.toArgb(stroke.brush.colorLong),
                strokeWidth = stroke.brush.size.coerceIn(2f, 24f),
                isDashed = isDashed,
            )
        }

        return null
    }

    private fun countCorners(pts: List<Offset>, minSeg: Float): Int {
        val poly = ArrayList<Offset>()
        poly.add(pts.first())
        for (p in pts) {
            if (hypot(p.x - poly.last().x, p.y - poly.last().y) >= minSeg.coerceAtLeast(16f)) {
                poly.add(p)
            }
        }
        if (poly.size < 4) return 0
        var corners = 0
        for (i in 1 until poly.size - 1) {
            val v1x = poly[i].x - poly[i - 1].x
            val v1y = poly[i].y - poly[i - 1].y
            val v2x = poly[i + 1].x - poly[i].x
            val v2y = poly[i + 1].y - poly[i].y
            val l1 = hypot(v1x, v1y)
            val l2 = hypot(v2x, v2y)
            if (l1 > 1f && l2 > 1f) {
                val cosA = ((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1f, 1f)
                if (cosA < 0.45f) corners++
            }
        }
        return corners
    }
}

object StrokeStabilizer {

    /**
     * Applies optional 1-Euro-inspired tremor-damping smoothing to a completed stroke
     * ONLY when stabilization > 0, keeping 0 at raw Jetpack Ink 1.0 latency/geometry.
     */
    fun smoothIfNeeded(stroke: Stroke, stabilization: Int): Stroke {
        if (stabilization <= 0) return stroke
        val inputs = stroke.inputs
        val n = inputs.size
        if (n < 4) return stroke

        val alpha = (1f - (stabilization.coerceIn(1, 100) / 115f)).coerceIn(0.15f, 0.92f)
        val scratch = StrokeInput()
        val outBatch = MutableStrokeInputBatch()

        inputs.populate(0, scratch)
        var fx = scratch.x
        var fy = scratch.y
        outBatch.add(
            scratch.toolType,
            fx,
            fy,
            scratch.elapsedTimeMillis,
            pressure = scratch.pressure,
            tiltRadians = scratch.tiltRadians,
            orientationRadians = scratch.orientationRadians,
        )

        for (i in 1 until n) {
            inputs.populate(i, scratch)
            if (i == n - 1) {
                fx = scratch.x
                fy = scratch.y
            } else {
                fx += alpha * (scratch.x - fx)
                fy += alpha * (scratch.y - fy)
            }
            outBatch.add(
                scratch.toolType,
                fx,
                fy,
                scratch.elapsedTimeMillis,
                pressure = scratch.pressure,
                tiltRadians = scratch.tiltRadians,
                orientationRadians = scratch.orientationRadians,
            )
        }
        return Stroke(brush = stroke.brush, inputs = outBatch)
    }
}

object SmartColorInverter {

    /**
     * Smart PDF dark-mode ColorMatrix: inverts luminance (white paper -> dark charcoal)
     * while preserving color saturation cleanly.
     */
    val pdfDarkColorFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -0.88f, 0f, 0f, 0f, 232f,
                0f, -0.88f, 0f, 0f, 232f,
                0f, 0f, -0.88f, 0f, 232f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )

    /**
     * Inverts near-black <-> near-white ink automatically when switching Dark/Light mode,
     * while keeping vivid colors (neon green, red, orange, yellow, blue, purple) untouched.
     */
    fun adaptInkColorForTheme(argb: Int, darkMode: Boolean): Int {
        val a = (argb ushr 24) and 0xFF
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val saturation = if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC.toFloat()
        val luma = 0.299f * r + 0.587f * g + 0.114f * b

        if (saturation > 0.28f) return argb
        return if (darkMode && luma < 70f) {
            (a shl 24) or ((255 - r) shl 16) or ((255 - g) shl 8) or (255 - b)
        } else if (!darkMode && luma > 205f) {
            (a shl 24) or ((255 - r) shl 16) or ((255 - g) shl 8) or (255 - b)
        } else {
            argb
        }
    }

    fun adaptStrokeForTheme(stroke: Stroke, darkMode: Boolean): Stroke {
        val originalArgb = android.graphics.Color.toArgb(stroke.brush.colorLong)
        val adaptedArgb = adaptInkColorForTheme(originalArgb, darkMode)
        if (adaptedArgb == originalArgb) return stroke
        val adaptedBrush = Brush.createWithComposeColor(
            family = stroke.brush.family,
            color = Color(adaptedArgb),
            size = stroke.brush.size,
            epsilon = stroke.brush.epsilon,
        )
        return Stroke(brush = adaptedBrush, inputs = stroke.inputs)
    }
}
