package com.noteflow.m2

import android.graphics.Path

import android.graphics.Paint

import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import kotlin.math.PI
import kotlin.math.abs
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

    /**
     * Tests whether an eraser point (x, y) intersects any rigid CanvasShape
     * (straight line, rectangle, triangle, or ellipse) accounting for rotation.
     */
    fun hitsShape(shape: CanvasShape, x: Float, y: Float, radiusPx: Float = 28f): Boolean {
        val pad = radiusPx + shape.strokeWidth * 0.5f
        // Transform (x, y) into shape's local unrotated space around (centerX, centerY)
        val rad = (-shape.rotationDegrees * PI / 180.0)
        val dx = x - shape.centerX
        val dy = y - shape.centerY
        val lx = (dx * cos(rad) - dy * sin(rad)).toFloat()
        val ly = (dx * sin(rad) + dy * cos(rad)).toFloat()

        return when (shape.kind) {
            ShapeKind.LINE -> {
                distPointToSegment(
                    px = lx,
                    py = ly,
                    ax = -shape.lineDx,
                    ay = -shape.lineDy,
                    bx = shape.lineDx,
                    by = shape.lineDy,
                ) <= pad
            }
            ShapeKind.RECTANGLE -> {
                val hw = shape.width / 2f
                val hh = shape.height / 2f
                distPointToSegment(lx, ly, -hw, -hh, hw, -hh) <= pad ||
                    distPointToSegment(lx, ly, hw, -hh, hw, hh) <= pad ||
                    distPointToSegment(lx, ly, hw, hh, -hw, hh) <= pad ||
                    distPointToSegment(lx, ly, -hw, hh, -hw, -hh) <= pad
            }
            ShapeKind.TRIANGLE -> {
                val hw = shape.width / 2f
                val hh = shape.height / 2f
                distPointToSegment(lx, ly, 0f, -hh, hw, hh) <= pad ||
                    distPointToSegment(lx, ly, hw, hh, -hw, hh) <= pad ||
                    distPointToSegment(lx, ly, -hw, hh, 0f, -hh) <= pad
            }
            ShapeKind.ELLIPSE -> {
                val rx = (shape.width / 2f).coerceAtLeast(10f)
                val ry = (shape.height / 2f).coerceAtLeast(10f)
                val normR = sqrt((lx / rx) * (lx / rx) + (ly / ry) * (ly / ry))
                val avgR = (rx + ry) / 2f
                abs(normR - 1f) * avgR <= pad
            }
        }
    }

    fun shapeIntersectsRect(shape: CanvasShape, rect: Rect): Boolean {
        val hw = max(shape.width / 2f, abs(shape.lineDx)) + shape.strokeWidth
        val hh = max(shape.height / 2f, abs(shape.lineDy)) + shape.strokeWidth
        val sRect = Rect(shape.centerX - hw, shape.centerY - hh, shape.centerX + hw, shape.centerY + hh)
        return sRect.overlaps(rect)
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

    private fun distPointToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val abx = bx - ax
        val aby = by - ay
        val lenSq = abx * abx + aby * aby
        if (lenSq < 1e-4f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
        val cx = ax + t * abx
        val cy = ay + t * aby
        return hypot(px - cx, py - cy)
    }
}

object ScribbleDetector {

    /**
     * Strict handwriting-safe scribble detector:
     * Differentiates intentional back-and-forth scribble-to-erase from normal writing/signatures.
     * Requires:
     * 1. >= 6 sharp hairpin direction reversals (dot < -0.60, i.e., > 127° turn)
     * 2. Dense path coverage (pathLen >= 3.6x bounding diagonal)
     * 3. Back-and-forth re-crossing over the SAME span (sumAbsDx >= 3.6x width OR sumAbsDy >= 3.6x height),
     *    whereas normal handwriting/names progress left-to-right (~1.2x–2.2x width).
     */
    fun detectScribbleRect(stroke: Stroke): Rect? {
        val inputs = stroke.inputs
        val n = inputs.size
        if (n < 24) return null

        val scratch = StrokeInput()
        val sampled = ArrayList<Offset>()
        inputs.populate(0, scratch)
        sampled.add(Offset(scratch.x, scratch.y))
        for (i in 1 until n) {
            inputs.populate(i, scratch)
            val p = Offset(scratch.x, scratch.y)
            if (hypot(p.x - sampled.last().x, p.y - sampled.last().y) >= 12f) {
                sampled.add(p)
            }
        }
        if (sampled.size < 10) return null

        var totalPathLen = 0f
        var sumAbsDx = 0f
        var sumAbsDy = 0f
        var hairpinReversals = 0
        var prevDx = 0f
        var prevDy = 0f
        var hasPrev = false

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE

        for (i in sampled.indices) {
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
                sumAbsDx += abs(dx)
                sumAbsDy += abs(dy)
                if (len > 1f) {
                    val nx = dx / len
                    val ny = dy / len
                    if (hasPrev) {
                        val dot = prevDx * nx + prevDy * ny
                        if (dot < -0.60f) {
                            hairpinReversals++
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
        val reCrossesSpan = (sumAbsDx >= width * 3.6f) || (sumAbsDy >= height * 3.6f)

        return if (hairpinReversals >= 6 && totalPathLen >= diag * 3.6f && reCrossesSpan && diag >= 42f) {
            Rect(minX, minY, maxX, maxY)
        } else {
            null
        }
    }
}

object ShapeRecognizer {

    /**
     * Upgraded geometric shape snapper using closed-loop Douglas-Peucker simplification
     * + Shoelace area fill-ratio + radial error:
     * Accurately distinguishes Line, Circle/Ellipse, Rectangle/Square, and Triangle!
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

        // Require end-of-stroke dwell (hold >= 220ms)
        val endPt = pts.last()
        val endTime = times.last()
        var dwellStart = endTime
        for (i in n - 1 downTo 0) {
            if (hypot(pts[i].x - endPt.x, pts[i].y - endPt.y) <= 20f) {
                dwellStart = times[i]
            } else {
                break
            }
        }
        if (endTime - dwellStart < 220L) return null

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
        val colorArgb = android.graphics.Color.toArgb(stroke.brush.colorLong)

        // 1. Straight Line
        if (endDist > diag * 0.60f && pathLen <= endDist * 1.18f) {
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
                colorIntArgb = colorArgb,
                strokeWidth = stroke.brush.size.coerceIn(2f, 24f),
                isDashed = isDashed,
                lineDx = dx / 2f,
                lineDy = dy / 2f,
            )
        }

        // 2. Closed Shapes (Rectangle / Square / Triangle / Circle / Ellipse)
        if (endDist <= diag * 0.45f && w >= 28f && h >= 28f) {
            val cx = (minX + maxX) / 2f
            val cy = (minY + maxY) / 2f
            val rx = (w / 2f).coerceAtLeast(14f)
            val ry = (h / 2f).coerceAtLeast(14f)

            // Shoelace area vs bounding-box area
            var shoelace = 0f
            for (i in pts.indices) {
                val p1 = pts[i]
                val p2 = pts[(i + 1) % pts.size]
                shoelace += (p1.x * p2.y - p2.x * p1.y)
            }
            val polyArea = abs(shoelace) * 0.5f
            val fillRatio = polyArea / (w * h)

            // Normalized radial error to fitted ellipse
            var radialErrSum = 0f
            for (p in pts) {
                val nx = (p.x - cx) / rx
                val ny = (p.y - cy) / ry
                radialErrSum += abs(sqrt(nx * nx + ny * ny) - 1f)
            }
            val meanRadialErr = radialErrSum / pts.size

            // Closed-loop Douglas-Peucker vertex count (includes start/end corner properly!)
            val vertices = simplifyClosedPolygon(pts, epsilon = diag * 0.065f)
            val vCount = vertices.size

            val kind = when {
                // Rectangle / Square: 4 vertices OR high box fill-ratio (> 0.83)
                vCount == 4 || fillRatio >= 0.84f -> ShapeKind.RECTANGLE
                // Triangle: 3 vertices AND clearly triangular fill-ratio (< 0.66)
                vCount == 3 && fillRatio < 0.66f -> ShapeKind.TRIANGLE
                // Circle / Ellipse: low radial error (< 0.145) and smooth (5+ vertices or mid fill ratio)
                meanRadialErr < 0.145f -> ShapeKind.ELLIPSE
                // Fallback by fill ratio
                fillRatio < 0.62f -> ShapeKind.TRIANGLE
                fillRatio >= 0.78f -> ShapeKind.RECTANGLE
                else -> ShapeKind.ELLIPSE
            }

            // Snap near-square rectangles & near-circle ellipses cleanly
            val isNear1To1 = abs(w - h) / max(w, h) < 0.16f
            val snappedW = if (isNear1To1 && (kind == ShapeKind.RECTANGLE || kind == ShapeKind.ELLIPSE)) (w + h) / 2f else w
            val snappedH = if (isNear1To1 && (kind == ShapeKind.RECTANGLE || kind == ShapeKind.ELLIPSE)) (w + h) / 2f else h

            return CanvasShape(
                kind = kind,
                centerX = cx,
                centerY = cy,
                width = snappedW,
                height = snappedH,
                rotationDegrees = 0f,
                colorIntArgb = colorArgb,
                strokeWidth = stroke.brush.size.coerceIn(2f, 24f),
                isDashed = isDashed,
            )
        }

        return null
    }

    private fun simplifyClosedPolygon(pts: List<Offset>, epsilon: Float): List<Offset> {
        if (pts.size < 4) return pts
        // Find point farthest from first point to split closed loop into two open chains
        val p0 = pts.first()
        var farIdx = 0
        var maxD = -1f
        for (i in 1 until pts.size) {
            val d = hypot(pts[i].x - p0.x, pts[i].y - p0.y)
            if (d > maxD) {
                maxD = d
                farIdx = i
            }
        }
        val chain1 = douglasPeucker(pts.subList(0, farIdx + 1), epsilon)
        val chain2 = douglasPeucker(pts.subList(farIdx, pts.size) + p0, epsilon)
        val merged = (chain1.dropLast(1) + chain2.dropLast(1)).toMutableList()
        // Merge nearly-collinear adjacent vertices (handles start/end seam cleanly)
        var changed = true
        while (changed && merged.size > 3) {
            changed = false
            for (i in merged.indices) {
                val prev = merged[(i - 1 + merged.size) % merged.size]
                val curr = merged[i]
                val next = merged[(i + 1) % merged.size]
                if (perpDist(curr, prev, next) < epsilon * 0.85f) {
                    merged.removeAt(i)
                    changed = true
                    break
                }
            }
        }
        return merged
    }

    private fun douglasPeucker(pts: List<Offset>, epsilon: Float): List<Offset> {
        if (pts.size < 3) return pts
        var maxDist = 0f
        var index = 0
        val start = pts.first()
        val end = pts.last()
        for (i in 1 until pts.size - 1) {
            val d = perpDist(pts[i], start, end)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = douglasPeucker(pts.subList(0, index + 1), epsilon)
            val right = douglasPeucker(pts.subList(index, pts.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun perpDist(p: Offset, a: Offset, b: Offset): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        if (len < 1e-4f) return hypot(p.x - a.x, p.y - a.y)
        return abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x) / len
    }
}

object LassoEngine {

    /**
     * Detects a deliberate closed lasso loop drawn with the Pen when Circle-to-Lasso is enabled.
     * Uses strict size/length/closure thresholds so normal letters like 'o', '0', or 'a' are never intercepted.
     */
    fun detectCircleLassoPolygon(stroke: Stroke): List<Offset>? {
        val inputs = stroke.inputs
        if (inputs.size < 14) return null
        val scratch = StrokeInput()
        val pts = ArrayList<Offset>(inputs.size)
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var pathLen = 0f
        for (i in 0 until inputs.size) {
            inputs.populate(i, scratch)
            val p = Offset(scratch.x, scratch.y)
            if (pts.isNotEmpty()) {
                val prev = pts.last()
                pathLen += hypot(p.x - prev.x, p.y - prev.y)
            }
            pts.add(p)
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        val width = maxX - minX
        val height = maxY - minY
        val maxDim = max(width, height)
        if (width < 72f || height < 72f || pathLen < 220f) return null
        val closeDist = hypot(pts.last().x - pts.first().x, pts.last().y - pts.first().y)
        if (closeDist > maxDim * 0.38f) return null
        return pts
    }

    fun isPointInPolygon(pt: Offset, polygon: List<Offset>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val xi = polygon[i].x
            val yi = polygon[i].y
            val xj = polygon[j].x
            val yj = polygon[j].y
            val intersect = ((yi > pt.y) != (yj > pt.y)) &&
                (pt.x < (xj - xi) * (pt.y - yi) / ((yj - yi).takeIf { abs(it) > 1e-5f } ?: 1e-5f) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    fun isStrokeSelectedByPolygon(stroke: Stroke, polygon: List<Offset>): Boolean {
        val inputs = stroke.inputs
        if (inputs.size == 0) return false
        val scratch = StrokeInput()
        var hits = 0
        val step = max(1, inputs.size / 12)
        var checked = 0
        var i = 0
        while (i < inputs.size) {
            inputs.populate(i, scratch)
            checked++
            if (isPointInPolygon(Offset(scratch.x, scratch.y), polygon)) hits++
            i += step
        }
        return checked > 0 && hits * 2 >= checked
    }

    fun translateStroke(stroke: Stroke, dx: Float, dy: Float): Stroke {
        val inputs = stroke.inputs
        val scratch = StrokeInput()
        val out = MutableStrokeInputBatch()
        for (i in 0 until inputs.size) {
            inputs.populate(i, scratch)
            out.add(
                scratch.toolType,
                scratch.x + dx,
                scratch.y + dy,
                scratch.elapsedTimeMillis,
                pressure = scratch.pressure,
                tiltRadians = scratch.tiltRadians,
                orientationRadians = scratch.orientationRadians,
            )
        }
        return Stroke(brush = stroke.brush, inputs = out)
    }

    fun scaleStroke(stroke: Stroke, pivotX: Float, pivotY: Float, scaleX: Float, scaleY: Float): Stroke {
        val inputs = stroke.inputs
        val scratch = StrokeInput()
        val out = MutableStrokeInputBatch()
        for (i in 0 until inputs.size) {
            inputs.populate(i, scratch)
            out.add(
                scratch.toolType,
                pivotX + (scratch.x - pivotX) * scaleX,
                pivotY + (scratch.y - pivotY) * scaleY,
                scratch.elapsedTimeMillis,
                pressure = scratch.pressure,
                tiltRadians = scratch.tiltRadians,
                orientationRadians = scratch.orientationRadians,
            )
        }
        return Stroke(brush = stroke.brush, inputs = out)
    }

    fun recolorStroke(stroke: Stroke, newColorArgb: Int): Stroke {
        val brush = Brush.createWithComposeColor(
            family = stroke.brush.family,
            color = Color(newColorArgb),
            size = stroke.brush.size,
            epsilon = stroke.brush.epsilon,
        )
        return Stroke(brush = brush, inputs = stroke.inputs)
    }

    fun resizeStrokeThickness(stroke: Stroke, newSize: Float): Stroke {
        val argb = android.graphics.Color.toArgb(stroke.brush.colorLong)
        val brush = Brush.createWithComposeColor(
            family = stroke.brush.family,
            color = Color(argb),
            size = newSize.coerceIn(1f, 48f),
            epsilon = stroke.brush.epsilon,
        )
        return Stroke(brush = brush, inputs = stroke.inputs)
    }
}

object StrokeStabilizer {

    /**
     * Shapes stylus pressure to faithfully match Notewise's 3 pen types on Jetpack Ink 1.0.0:
     * - BALL: uniform monoline width (handled by StockBrushes.marker())
     * - FOUNTAIN (Natural): gentle, smooth pressure variation controlled by pressureSensitivity
     * - CALLIGRAPHY: strong pressure + directional nib contrast (thick downstrokes, crisp thin upstrokes)
     */
    fun applyPenDynamics(stroke: Stroke, penSettings: PenSettings): Stroke {
        if (penSettings.brushKind == PenBrushKind.BALL) return stroke
        val inputs = stroke.inputs
        val n = inputs.size
        if (n < 2) return stroke

        val scratch = StrokeInput()
        val outBatch = MutableStrokeInputBatch()

        for (i in 0 until n) {
            inputs.populate(i, scratch)
            val rawP = if (scratch.pressure >= 0f) scratch.pressure.coerceIn(0f, 1f) else 0.5f
            val t = i.toFloat() / (n - 1).coerceAtLeast(1).toFloat()

            val shapedPressure = when (penSettings.brushKind) {
                PenBrushKind.FOUNTAIN -> {
                    // Notewise-style Fountain pen: expressive pressure S-curve + natural entry/exit nib taper
                    val sens = penSettings.pressureSensitivity.coerceIn(0f, 1f)
                    val curved = (rawP * rawP * (3f - 2f * rawP)) // smoothstep
                    val weighted = (0.38f + (curved - 0.5f) * (0.40f + 0.85f * sens)).coerceIn(0.10f, 1.0f)
                    val startTaper = (t / 0.10f).coerceIn(0.45f, 1f)
                    val endTaper = ((1f - t) / 0.18f).coerceIn(0.30f, 1f)
                    (weighted * startTaper * endTaper).coerceIn(0.08f, 1.0f)
                }
                PenBrushKind.CALLIGRAPHY -> {
                    // Preserve expressive pressure for the chiseled 38-deg flat-nib CalligraphyNibRenderer
                    (0.20f + 0.80f * rawP).coerceIn(0.15f, 1.0f)
                }
                PenBrushKind.BALL -> 0.5f
            }

            outBatch.add(
                scratch.toolType,
                scratch.x,
                scratch.y,
                scratch.elapsedTimeMillis,
                pressure = shapedPressure,
                tiltRadians = scratch.tiltRadians,
                orientationRadians = scratch.orientationRadians,
            )
        }
        return Stroke(brush = stroke.brush, inputs = outBatch)
    }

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

    val pdfDarkColorFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -0.95f, 0f, 0f, 0f, 245f,
                0f, -0.95f, 0f, 0f, 245f,
                0f, 0f, -0.95f, 0f, 245f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )

    fun adaptInkColorForTheme(argb: Int, darkMode: Boolean): Int {
        val a = (argb ushr 24) and 0xFF
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val saturation = if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC.toFloat()
        val luma = 0.299f * r + 0.587f * g + 0.114f * b

        // Any very dark ink/text (including charcoal #111827 or dark navy) must invert in Dark Mode
        if (darkMode && luma < 85f) {
            return (a shl 24) or ((255 - r) shl 16) or ((255 - g) shl 8) or (255 - b)
        }
        // Any very light/white ink/text must invert in Light Mode
        if (!darkMode && luma > 210f && saturation < 0.35f) {
            return (a shl 24) or ((255 - r) shl 16) or ((255 - g) shl 8) or (255 - b)
        }
        if (saturation > 0.28f) return argb
        return argb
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


/**
 * Genuine 38-degree chiseled broad-edge ribbon nib renderer for Notewise-style Calligraphy strokes.
 * Strokes created with PenBrushKind.CALLIGRAPHY carry CALLIGRAPHY_EPSILON (0.137f) so all existing
 * Jetpack Ink features (Undo/Redo, Eraser, Scribble-to-Erase, Lasso, Persistence, PDF Export) work seamlessly.
 */

data class LiveCalPoint(
    val x: Float,
    val y: Float,
    val pressure: Float,
    val elapsedMs: Long,
)

object CalligraphyNibRenderer {
    const val CALLIGRAPHY_EPSILON = 0.137f
    private const val NIB_ANGLE_RAD = 0.6632251f // 38 degrees

    fun isCalligraphyStroke(stroke: Stroke): Boolean =
        abs(stroke.brush.epsilon - CALLIGRAPHY_EPSILON) < 0.0025f

    fun draw(canvas: Canvas, stroke: Stroke, argbOverride: Int? = null) {
        val inputs = stroke.inputs
        val n = inputs.size
        if (n < 1) return

        val color = argbOverride ?: android.graphics.Color.toArgb(stroke.brush.colorLong)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }

        val cosA = kotlin.math.cos(NIB_ANGLE_RAD.toDouble()).toFloat()
        val sinA = kotlin.math.sin(NIB_ANGLE_RAD.toDouble()).toFloat()
        val baseHalfW = (stroke.brush.size * 0.72f).coerceAtLeast(2.2f)
        val minHairline = (stroke.brush.size * 0.14f).coerceAtLeast(0.9f)

        val p0 = StrokeInput()
        val p1 = StrokeInput()
        val quad = Path()

        if (n == 1) {
            inputs.populate(0, p0)
            val hw = baseHalfW * (0.65f + 0.55f * p0.pressure.coerceIn(0.1f, 1f))
            val nx = cosA * hw
            val ny = -sinA * hw
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = minHairline * 2f
                strokeCap = Paint.Cap.SQUARE
            }
            canvas.drawLine(p0.x - nx, p0.y - ny, p0.x + nx, p0.y + ny, strokePaint)
            return
        }

        for (i in 0 until n - 1) {
            inputs.populate(i, p0)
            inputs.populate(i + 1, p1)
            val pr0 = if (p0.pressure >= 0f) p0.pressure.coerceIn(0.1f, 1f) else 0.55f
            val pr1 = if (p1.pressure >= 0f) p1.pressure.coerceIn(0.1f, 1f) else 0.55f
            val hw0 = baseHalfW * (0.58f + 0.62f * pr0)
            val hw1 = baseHalfW * (0.58f + 0.62f * pr1)

            val nx0 = cosA * hw0
            val ny0 = -sinA * hw0
            val nx1 = cosA * hw1
            val ny1 = -sinA * hw1

            // Perpendicular thickness floor so strokes parallel to nib stay crisp hairlines (never invisible)
            val dx = p1.x - p0.x
            val dy = p1.y - p0.y
            val segLen = hypot(dx, dy).coerceAtLeast(0.01f)
            val perpX = (-dy / segLen) * minHairline
            val perpY = (dx / segLen) * minHairline

            quad.reset()
            quad.moveTo(p0.x - nx0 - perpX, p0.y - ny0 - perpY)
            quad.lineTo(p0.x + nx0 + perpX, p0.y + ny0 + perpY)
            quad.lineTo(p1.x + nx1 + perpX, p1.y + ny1 + perpY)
            quad.lineTo(p1.x - nx1 - perpX, p1.y - ny1 - perpY)
            quad.close()
            canvas.drawPath(quad, fillPaint)
        }
    }

    fun drawLivePoints(canvas: Canvas, points: List<LiveCalPoint>, argbColor: Int, brushSize: Float) {
        val n = points.size
        if (n < 1) return

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = argbColor
            style = Paint.Style.FILL
        }

        val cosA = kotlin.math.cos(NIB_ANGLE_RAD.toDouble()).toFloat()
        val sinA = kotlin.math.sin(NIB_ANGLE_RAD.toDouble()).toFloat()
        val baseHalfW = (brushSize * 0.72f).coerceAtLeast(2.2f)
        val minHairline = (brushSize * 0.14f).coerceAtLeast(0.9f)
        val quad = Path()

        if (n == 1) {
            val p0 = points[0]
            val hw = baseHalfW * (0.65f + 0.55f * p0.pressure.coerceIn(0.1f, 1f))
            val nx = cosA * hw
            val ny = -sinA * hw
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = argbColor
                style = Paint.Style.STROKE
                strokeWidth = minHairline * 2f
                strokeCap = Paint.Cap.SQUARE
            }
            canvas.drawLine(p0.x - nx, p0.y - ny, p0.x + nx, p0.y + ny, strokePaint)
            return
        }

        for (i in 0 until n - 1) {
            val p0 = points[i]
            val p1 = points[i + 1]
            val pr0 = p0.pressure.coerceIn(0.1f, 1f)
            val pr1 = p1.pressure.coerceIn(0.1f, 1f)
            val hw0 = baseHalfW * (0.58f + 0.62f * pr0)
            val hw1 = baseHalfW * (0.58f + 0.62f * pr1)

            val nx0 = cosA * hw0
            val ny0 = -sinA * hw0
            val nx1 = cosA * hw1
            val ny1 = -sinA * hw1

            val dx = p1.x - p0.x
            val dy = p1.y - p0.y
            val segLen = hypot(dx, dy).coerceAtLeast(0.01f)
            val perpX = (-dy / segLen) * minHairline
            val perpY = (dx / segLen) * minHairline

            quad.reset()
            quad.moveTo(p0.x - nx0 - perpX, p0.y - ny0 - perpY)
            quad.lineTo(p0.x + nx0 + perpX, p0.y + ny0 + perpY)
            quad.lineTo(p1.x + nx1 + perpX, p1.y + ny1 + perpY)
            quad.lineTo(p1.x - nx1 - perpX, p1.y - ny1 - perpY)
            quad.close()
            canvas.drawPath(quad, fillPaint)
        }
    }

    fun buildInkStroke(points: List<LiveCalPoint>, brush: Brush): Stroke? {
        if (points.size < 2) return null
        val batch = MutableStrokeInputBatch()
        var lastT = -1L
        for (pt in points) {
            val t = if (pt.elapsedMs <= lastT) lastT + 1L else pt.elapsedMs
            lastT = t
            batch.add(
                androidx.ink.brush.InputToolType.STYLUS,
                pt.x,
                pt.y,
                t,
                pressure = pt.pressure.coerceIn(0.1f, 1f),
            )
        }
        return Stroke(brush = brush, inputs = batch)
    }
}


/**
 * Continuous Uniform-Alpha Highlighter Layer Renderer.
 * Groups highlighter strokes by RGB color and draws them at 100% opaque inside an offscreen layer,
 * then composites the layer once at a uniform translucent tint (~40% alpha, MULTIPLY on light paper).
 * Result: overlapping highlighter passes NEVER build up dark blotches, and black ink stays crisp on top.
 */
object HighlighterLayerRenderer {
    fun isHighlighterStroke(stroke: Stroke): Boolean =
        stroke.brush.family == StockBrushes.highlighter()

    fun drawHighlighterGroup(
        canvas: Canvas,
        highlighterStrokes: List<Stroke>,
        darkMode: Boolean,
    ) {
        if (highlighterStrokes.isEmpty()) return
        val byRgb = LinkedHashMap<Int, MutableList<Stroke>>()
        for (st in highlighterStrokes) {
            val rgb = android.graphics.Color.toArgb(st.brush.colorLong) and 0x00FFFFFF
            byRgb.getOrPut(rgb) { mutableListOf() }.add(st)
        }

        val scratch = StrokeInput()
        val strokePath = Path()

        for ((rgb, group) in byRgb) {
            val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = if (darkMode) 132 else 102
                xfermode = PorterDuffXfermode(
                    if (darkMode) PorterDuff.Mode.SCREEN else PorterDuff.Mode.MULTIPLY,
                )
            }
            val saveCount = canvas.saveLayer(null as android.graphics.RectF?, layerPaint)
            val solidColor = (0xFF shl 24) or rgb
            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = solidColor
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = solidColor
                style = Paint.Style.FILL
            }

            for (stroke in group) {
                val inputs = stroke.inputs
                val n = inputs.size
                if (n == 0) continue
                val width = stroke.brush.size.coerceIn(8f, 72f)
                if (n == 1) {
                    inputs.populate(0, scratch)
                    canvas.drawCircle(scratch.x, scratch.y, width * 0.5f, dotPaint)
                } else {
                    strokePath.reset()
                    inputs.populate(0, scratch)
                    var prevX = scratch.x
                    var prevY = scratch.y
                    strokePath.moveTo(prevX, prevY)
                    for (i in 1 until n) {
                        inputs.populate(i, scratch)
                        val midX = (prevX + scratch.x) * 0.5f
                        val midY = (prevY + scratch.y) * 0.5f
                        strokePath.quadTo(prevX, prevY, midX, midY)
                        prevX = scratch.x
                        prevY = scratch.y
                    }
                    strokePath.lineTo(prevX, prevY)
                    drawPaint.strokeWidth = width
                    canvas.drawPath(strokePath, drawPaint)
                }
            }
            canvas.restoreToCount(saveCount)
        }
    }
}
