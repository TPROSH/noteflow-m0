package com.noteflow.m1

import androidx.ink.strokes.StrokeInput
import androidx.ink.strokes.Stroke
import kotlin.math.hypot

object StrokeEraser {

    /**
     * Returns true if the eraser point (x, y) in canvas coordinates intersects any point
     * of the given stroke within [radiusPx].
     */
    fun hitsStroke(stroke: Stroke, x: Float, y: Float, radiusPx: Float = 28f): Boolean {
        val inputs = stroke.inputs
        val count = inputs.size
        if (count == 0) return false

        val scratch = StrokeInput()
        val threshold = radiusPx + stroke.brush.size * 0.5f

        for (i in 0 until count) {
            inputs.populate(i, scratch)
            if (hypot(scratch.x - x, scratch.y - y) <= threshold) {
                return true
            }
        }
        return false
    }
}
