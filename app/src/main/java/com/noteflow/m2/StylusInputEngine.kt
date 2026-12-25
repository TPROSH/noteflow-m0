package com.noteflow.m2

import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow

/**
 * Hardware-calibrated defaults for the Motorola Moto Pad 60 Pro (12.7" 3K 144Hz IPS)
 * paired with the Moto Pen Pro (4096 pressure levels, tilt support, active hover).
 */
object MotoPenProConfig {
    const val PRESSURE_DEADZONE = 0.02f
    const val PRESSURE_MAX_RAW = 1.05f
    const val DEFAULT_PRESSURE_GAMMA = 0.72f
    const val DEFAULT_NIB_ANGLE_DEG = 40f
    const val DEFAULT_TIP_FLATNESS = 0.72f
    const val DEFAULT_TIP_SHARPNESS = 0.35f
    const val DEFAULT_STABILIZATION = 10
    const val PALM_COOLDOWN_MS = 380L
    const val PALM_TOUCH_MAJOR_PX = 115f
    const val VELOCITY_THINNING_REF_PX_PER_MS = 2.6f

    /**
     * Normalizes raw OEM stylus pressure (which may start near 0.02 or exceed 1.0)
     * with a soft deadzone and responsive P^gamma curve so light strokes register
     * cleanly without heavy blobs.
     */
    fun calibratePressure(
        rawPressure: Float,
        sensitivity: Float = 0.55f,
        gamma: Float = DEFAULT_PRESSURE_GAMMA,
    ): Float {
        if (rawPressure < 0f) return 0.55f
        val clamped = rawPressure.coerceIn(0f, PRESSURE_MAX_RAW)
        if (clamped <= PRESSURE_DEADZONE) return 0.08f
        val norm = ((clamped - PRESSURE_DEADZONE) / (PRESSURE_MAX_RAW - PRESSURE_DEADZONE)).coerceIn(0f, 1f)
        val curved = norm.toDouble().pow(gamma.toDouble()).toFloat()
        val sens = sensitivity.coerceIn(0f, 1f)
        return (0.14f + (curved - 0.14f) * (0.45f + 0.75f * sens)).coerceIn(0.08f, 1.0f)
    }
}

/**
 * Casiez et al. (2012) One Euro Filter: speed-adaptive low-pass filter.
 * Applies strong jitter reduction when the stylus moves slowly (diagonals, fine print)
 * and automatically raises the cutoff frequency on fast strokes so there is near-zero lag.
 * Zero object allocations in [filter].
 */
class OneEuroFilter(
    private val minCutoff: Float = 4.2f,
    private val beta: Float = 0.045f,
    private val dCutoff: Float = 1.0f,
) {
    private var initialized = false
    private var lastTimeSec = 0.0
    private var xPrev = 0f
    private var dxPrev = 0f

    fun reset() {
        initialized = false
        lastTimeSec = 0.0
        xPrev = 0f
        dxPrev = 0f
    }

    fun filter(value: Float, timestampMs: Long): Float {
        val tSec = timestampMs * 0.001
        if (!initialized) {
            initialized = true
            lastTimeSec = tSec
            xPrev = value
            dxPrev = 0f
            return value
        }
        val dt = (tSec - lastTimeSec).toFloat()
        if (dt <= 1e-4f) return xPrev
        lastTimeSec = tSec

        val dx = (value - xPrev) / dt
        val aD = smoothingFactor(dt, dCutoff)
        val dxHat = aD * dx + (1f - aD) * dxPrev
        dxPrev = dxHat

        val cutoff = minCutoff + beta * abs(dxHat)
        val aX = smoothingFactor(dt, cutoff)
        val xHat = aX * value + (1f - aX) * xPrev
        xPrev = xHat
        return xHat
    }

    private fun smoothingFactor(dt: Float, cutoff: Float): Float {
        val r = (2.0 * PI * cutoff * dt).toFloat()
        return r / (r + 1f)
    }
}

/**
 * 2D One Euro Filter for stylus (x, y) coordinates with zero hot-loop allocations.
 */
class OneEuroFilter2D(
    minCutoff: Float = 4.2f,
    beta: Float = 0.045f,
    dCutoff: Float = 1.0f,
) {
    private val fx = OneEuroFilter(minCutoff, beta, dCutoff)
    private val fy = OneEuroFilter(minCutoff, beta, dCutoff)

    var lastX: Float = 0f
        private set
    var lastY: Float = 0f
        private set

    fun reset() {
        fx.reset()
        fy.reset()
        lastX = 0f
        lastY = 0f
    }

    fun filter(x: Float, y: Float, timestampMs: Long) {
        lastX = fx.filter(x, timestampMs)
        lastY = fy.filter(y, timestampMs)
    }

    companion object {
        /**
         * Maps user-facing stabilization slider (0..100) to speed-adaptive One Euro parameters.
         * At 10% (default), slow jitter vanishes while 144Hz cursive stays locked to the nib.
         */
        fun forStabilization(stabilization: Int): OneEuroFilter2D {
            val s = stabilization.coerceIn(0, 100) / 100f
            val minCutoff = 5.2f * (0.105f).toDouble().pow(s.toDouble()).toFloat()
            val beta = 0.055f * (0.08f).toDouble().pow(s.toDouble()).toFloat()
            return OneEuroFilter2D(minCutoff = minCutoff, beta = beta, dCutoff = 1.2f)
        }
    }
}

/**
 * Hardware-tuned Moto Pen Pro palm rejection guard for 12.7" 144Hz screens.
 * Tracks stylus hover/active state, rejects oversized palm contacts (touchMajor > 115px),
 * drops Android 13+ FLAG_CANCELED palm events, and remembers rejected palm pointer IDs
 * until lifted so resting the palm while writing never leaves stray marks or accidental scrolls.
 */
class MotoPalmRejectionGuard {
    private var isStylusDownOrHovering = false
    private var lastStylusActivityMs = 0L
    private val rejectedPalmPointerIds = HashSet<Int>(8)

    fun onGenericMotionEvent(ev: MotionEvent) {
        for (i in 0 until ev.pointerCount) {
            val t = ev.getToolType(i)
            if (t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER) {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                        isStylusDownOrHovering = true
                        lastStylusActivityMs = SystemClock.uptimeMillis()
                    }
                    MotionEvent.ACTION_HOVER_EXIT -> {
                        isStylusDownOrHovering = false
                        lastStylusActivityMs = SystemClock.uptimeMillis()
                    }
                }
                break
            }
        }
    }

    fun shouldBlockTouchEvent(
        ev: MotionEvent,
        stylusOnlyMode: Boolean,
        isOverlayOpen: Boolean,
        canvasTopY: Float,
        screenHeight: Int,
    ): Boolean {
        val action = ev.actionMasked

        // 1. Always allow genuine Moto Pen Pro stylus / tail-eraser events
        var hasStylus = false
        for (i in 0 until ev.pointerCount) {
            val t = ev.getToolType(i)
            if (t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER) {
                hasStylus = true
                break
            }
        }
        if (hasStylus) {
            lastStylusActivityMs = SystemClock.uptimeMillis()
            isStylusDownOrHovering = action != MotionEvent.ACTION_UP &&
                action != MotionEvent.ACTION_CANCEL
            return false
        }

        // 2. Clean up lifted / canceled palm pointer tracking
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            val wasRejected = ev.pointerCount > 0 && rejectedPalmPointerIds.contains(ev.getPointerId(0))
            rejectedPalmPointerIds.clear()
            if (wasRejected) return true
        } else if (action == MotionEvent.ACTION_POINTER_UP) {
            val idx = ev.actionIndex
            val pid = ev.getPointerId(idx)
            val isCanceledFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (ev.flags and MotionEvent.FLAG_CANCELED) != 0
            if (rejectedPalmPointerIds.remove(pid) || isCanceledFlag) {
                return true
            }
        }

        if (!stylusOnlyMode || isOverlayOpen || canvasTopY <= 0f) {
            return false
        }

        val bottomSafeZone = screenHeight - 130f
        val isInCanvas = ev.rawY >= canvasTopY && ev.rawY <= bottomSafeZone
        if (!isInCanvas) return false

        val now = SystemClock.uptimeMillis()
        val inCooldown = isStylusDownOrHovering ||
            (now - lastStylusActivityMs) < MotoPenProConfig.PALM_COOLDOWN_MS

        var isOversizedPalm = false
        var hasTrackedPalm = false
        for (idx in 0 until ev.pointerCount) {
            val pid = ev.getPointerId(idx)
            if (rejectedPalmPointerIds.contains(pid)) {
                hasTrackedPalm = true
            }
            if (ev.getTouchMajor(idx) > MotoPenProConfig.PALM_TOUCH_MAJOR_PX) {
                isOversizedPalm = true
                rejectedPalmPointerIds.add(pid)
            }
        }

        if (inCooldown || isOversizedPalm || hasTrackedPalm) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                val idx = ev.actionIndex
                rejectedPalmPointerIds.add(ev.getPointerId(idx))
            }
            return true
        }

        return false
    }

    companion object {
        fun isPalmCanceled(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_CANCEL) return true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (ev.flags and MotionEvent.FLAG_CANCELED) != 0
            ) {
                return true
            }
            return false
        }
    }
}
