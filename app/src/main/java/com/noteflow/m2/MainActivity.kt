package com.noteflow.m2

import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var stylusOnlyMode by mutableStateOf(true)
    private var canvasTopY by mutableFloatStateOf(0f)
    private var isOverlayOpen by mutableStateOf(true)
    private var isFrameLocked by mutableStateOf(false)
    private var activeTool by mutableStateOf(ActiveTool.PEN)
    private var cycleToolSignal by mutableIntStateOf(0)

    private var isStylusDownOrHovering = false
    private var lastStylusActivityMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val libraryStore = remember { LibraryStore(this@MainActivity) }
            val scope = rememberCoroutineScope()
            var libraryManifest by remember { mutableStateOf(LibraryManifest()) }
            var activeNotebookId by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                libraryManifest = libraryStore.loadLibrary()
            }

            val openEntry = remember(libraryManifest, activeNotebookId) {
                libraryManifest.notebooks.firstOrNull { it.id == activeNotebookId }
            }

            LaunchedEffect(openEntry?.id) {
                if (openEntry == null) {
                    isOverlayOpen = true
                }
            }

            if (openEntry == null) {
                LibraryHomeScreen(
                    libraryManifest = libraryManifest,
                    libraryStore = libraryStore,
                    onLibraryChanged = { libraryManifest = it },
                    onOpenNotebook = { entry ->
                        activeNotebookId = entry.id
                    },
                )
            } else {
                val folderPath = remember(libraryManifest, openEntry.folderId) {
                    libraryStore.folderPathSegments(libraryManifest, openEntry.folderId)
                }
                BackHandler {
                    activeNotebookId = null
                }
                key(openEntry.id) {
                    M2NotebookScreen(
                        notebookId = openEntry.id,
                        notebookTitle = openEntry.title,
                        folderPathSegments = folderPath,
                        onBackToLibrary = { activeNotebookId = null },
                        onNotebookModified = {
                            scope.launch {
                                val next = libraryManifest.copy(
                                    notebooks = libraryManifest.notebooks.map {
                                        if (it.id == openEntry.id) it.copy(updatedAtMs = System.currentTimeMillis()) else it
                                    },
                                )
                                libraryManifest = next
                                libraryStore.saveLibrary(next)
                            }
                        },
                        onNotebookSynced = {
                            scope.launch {
                                val next = libraryManifest.copy(
                                    notebooks = libraryManifest.notebooks.map {
                                        if (it.id == openEntry.id) it.copy(lastSyncedAtMs = System.currentTimeMillis()) else it
                                    },
                                )
                                libraryManifest = next
                                libraryStore.saveLibrary(next)
                            }
                        },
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
        }
    }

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
