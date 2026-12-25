package com.noteflow.m2

import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private var stylusOnlyMode by mutableStateOf(true)
    private var canvasTopY by mutableFloatStateOf(0f)
    private var isOverlayOpen by mutableStateOf(false)
    private var isFrameLocked by mutableStateOf(false)
    private var activeTool by mutableStateOf(ActiveTool.PEN)

    private var isStylusDownOrHovering = false
    private var lastStylusActivityMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            M2NotebookScreen(
                stylusOnlyMode = stylusOnlyMode,
                onStylusOnlyToggle = { stylusOnlyMode = it },
                onCanvasTopYChanged = { canvasTopY = it },
                onOverlayOpenChanged = { isOverlayOpen = it },
                onFrameLockedChanged = { isFrameLocked = it },
                onActiveToolChanged = { activeTool = it },
            )
        }
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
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
        return super.dispatchGenericMotionEvent(ev)
    }

    /**
     * Smart Palm Rejection for Moto Pen Pro:
     * - Stylus always passes straight through at 144Hz.
     * - While stylus is down/hovering, within 250ms of pen lift, or on large palm contacts,
     *   blocks stray palm touches on the canvas.
     * - Once pen is lifted, clean 1-finger scroll / 2D zoomed pan and 2-finger pinch-zoom
     *   pass through to the Compose finger-navigation layer (which consumes them so zero
     *   finger ink is drawn).
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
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
            isStylusDownOrHovering = ev.actionMasked != MotionEvent.ACTION_UP &&
                ev.actionMasked != MotionEvent.ACTION_CANCEL
            return super.dispatchTouchEvent(ev)
        }

        if (stylusOnlyMode && !isOverlayOpen && canvasTopY > 0f) {
            val bottomSafeZone = window.decorView.height - 130f
            val isInCanvas = ev.rawY >= canvasTopY && ev.rawY <= bottomSafeZone
            if (isInCanvas) {
                val now = SystemClock.uptimeMillis()
                val inCooldown = isStylusDownOrHovering || (now - lastStylusActivityMs) < 250L
                val isOversizedPalm = (0 until ev.pointerCount).any { idx ->
                    ev.getTouchMajor(idx) > 135f
                }
                if (inCooldown || isOversizedPalm) {
                    return true
                }
            }
        }

        return super.dispatchTouchEvent(ev)
    }
}
