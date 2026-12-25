package com.noteflow.m2

import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private var stylusOnlyMode by mutableStateOf(true)
    private var canvasTopY by mutableFloatStateOf(0f)
    private var isOverlayOpen by mutableStateOf(false)
    private var isFrameLocked by mutableStateOf(false)
    private var activeTool by mutableStateOf(ActiveTool.PEN)
    private var cycleToolSignal by mutableIntStateOf(0)

    private var isStylusDownOrHovering = false
    private var lastStylusActivityMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            M2NotebookScreen(
                stylusOnlyMode = stylusOnlyMode,
                cycleToolSignal = cycleToolSignal,
                onStylusOnlyToggle = { stylusOnlyMode = it },
                onCanvasTopYChanged = { canvasTopY = it },
                onOverlayOpenChanged = { isOverlayOpen = it },
                onFrameLockedChanged = { isFrameLocked = it },
                onActiveToolChanged = { activeTool = it },
            )
        }
    }

    /**
     * Also lets the Moto Pen Pro barrel button (KEYCODE_STYLUS_BUTTON_PRIMARY / TAIL)
     * cycle through the top-bar tools cleanly.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_STYLUS_BUTTON_PRIMARY ||
            keyCode == KeyEvent.KEYCODE_STYLUS_BUTTON_SECONDARY ||
            keyCode == KeyEvent.KEYCODE_STYLUS_BUTTON_TAIL
        ) {
            if (!isOverlayOpen) {
                cycleToolSignal++
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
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
