package com.noteflow.m0

import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private var stylusOnlyMode by mutableStateOf(true)
    private var canvasTopY by mutableStateOf(0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                M0CanvasScreen(
                    stylusOnlyMode = stylusOnlyMode,
                    onStylusOnlyToggle = { stylusOnlyMode = it },
                    onCanvasTopYChanged = { canvasTopY = it },
                )
            }
        }
    }

    /**
     * Hardware-level palm rejection for M0:
     * When Palm Reject is ON, any finger/palm touch inside the canvas region (below the toolbar)
     * is discarded before reaching Jetpack Ink, while Moto Pen Pro stylus events pass through
     * untouched at full 144Hz.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (stylusOnlyMode && canvasTopY > 0f) {
            val isInCanvas = ev.rawY >= canvasTopY
            if (isInCanvas) {
                var hasStylusPointer = false
                for (i in 0 until ev.pointerCount) {
                    val toolType = ev.getToolType(i)
                    if (toolType == MotionEvent.TOOL_TYPE_STYLUS ||
                        toolType == MotionEvent.TOOL_TYPE_ERASER
                    ) {
                        hasStylusPointer = true
                        break
                    }
                }
                if (!hasStylusPointer) {
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}
