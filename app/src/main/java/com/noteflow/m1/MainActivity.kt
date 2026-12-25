package com.noteflow.m1

import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private var stylusOnlyMode by mutableStateOf(true)
    private var canvasTopY by mutableFloatStateOf(0f)
    private var isOverlayOpen by mutableStateOf(false)
    private var activeTool by mutableStateOf(ActiveTool.PEN)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                M1NotebookScreen(
                    stylusOnlyMode = stylusOnlyMode,
                    onStylusOnlyToggle = { stylusOnlyMode = it },
                    onCanvasTopYChanged = { canvasTopY = it },
                    onOverlayOpenChanged = { isOverlayOpen = it },
                    onActiveToolChanged = { activeTool = it },
                )
            }
        }
    }

    /**
     * Hardware palm rejection:
     * - Always lets finger touches through when a modal/Page Manager is open, or when
     *   in Links/Hand mode, or when tapping the bottom-left status pill.
     * - On the canvas in Pen/Eraser mode with Palm Reject ON, blocks finger/palm drags
     *   so resting your palm creates 0 stray ink strokes, while Moto Pen Pro passes through at 144Hz.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (stylusOnlyMode && !isOverlayOpen && activeTool != ActiveTool.HAND_LINK && canvasTopY > 0f) {
            val bottomSafeZone = window.decorView.height - 130f
            val isInDrawingZone = ev.rawY >= canvasTopY && ev.rawY <= bottomSafeZone
            if (isInDrawingZone) {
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
