package com.noteflow.m1

import android.graphics.Matrix as AndroidMatrix
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withSave
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

private data class HistorySnapshot(
    val manifest: NotebookManifest,
    val strokesByPage: Map<String, List<Stroke>>,
)

@Composable
fun M1NotebookScreen(
    stylusOnlyMode: Boolean,
    onStylusOnlyToggle: (Boolean) -> Unit,
    onCanvasTopYChanged: (Float) -> Unit,
    onOverlayOpenChanged: (Boolean) -> Unit,
    onActiveToolChanged: (ActiveTool) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val store = remember { NotebookStore(context) }
    val importer = remember { ImportConverter(context, store) }
    val bitmapCache = remember { PageBitmapCache(store) }

    DisposableEffect(Unit) {
        onDispose { bitmapCache.closeAll() }
    }

    // Core persisted notebook state
    var manifest by remember { mutableStateOf(NotebookManifest()) }
    var strokesByPage by remember { mutableStateOf<Map<String, List<Stroke>>>(emptyMap()) }
    var pendingStrokes by remember { mutableStateOf<List<Stroke>>(emptyList()) }
    var isInitialized by remember { mutableStateOf(false) }

    // Undo / Redo history stacks
    var undoStack by remember { mutableStateOf<List<HistorySnapshot>>(emptyList()) }
    var redoStack by remember { mutableStateOf<List<HistorySnapshot>>(emptyList()) }

    // Active tool & modals
    var activeTool by remember { mutableStateOf(ActiveTool.PEN) }
    var insertPlacement by remember { mutableStateOf(InsertPlacement.AFTER_CURRENT) }
    var showPageManager by remember { mutableStateOf(false) }
    var showZoomPopover by remember { mutableStateOf(false) }
    var showGoToPage by remember { mutableStateOf(false) }

    // Zoom & Frame Lock
    var targetScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var isFrameLocked by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "zoomScale",
    )

    // Current rendered page + links
    var renderedPage by remember { mutableStateOf<LoadedPageRender?>(null) }
    var eraserCursor by remember { mutableStateOf<Offset?>(null) }

    // Notify MainActivity whether any modal is blocking palm rejection
    LaunchedEffect(showPageManager, showZoomPopover, showGoToPage) {
        onOverlayOpenChanged(showPageManager || showZoomPopover || showGoToPage)
    }
    LaunchedEffect(activeTool) {
        onActiveToolChanged(activeTool)
    }

    // Crash recovery: load saved manifest + current page strokes on launch
    LaunchedEffect(Unit) {
        val loaded = store.loadManifest()
        val safeIdx = loaded.activePageIndex.coerceIn(0, (loaded.pages.size - 1).coerceAtLeast(0))
        manifest = loaded.copy(activePageIndex = safeIdx)
        val firstPageId = manifest.pages[safeIdx].id
        strokesByPage = mapOf(firstPageId to store.loadPageStrokes(firstPageId))
        isInitialized = true
    }

    val activePage = manifest.pages.getOrElse(manifest.activePageIndex) { manifest.pages.first() }
    val activePageStrokes = strokesByPage[activePage.id].orEmpty()

    // Anti-flicker synchronous handoff
    SideEffect {
        if (pendingStrokes.isNotEmpty()) {
            pendingStrokes = if (activePageStrokes.isEmpty()) {
                emptyList()
            } else {
                pendingStrokes.filter { pending -> activePageStrokes.none { it === pending } }
            }
        }
    }

    val strokesToDraw = remember(activePageStrokes, pendingStrokes) {
        if (pendingStrokes.isEmpty()) {
            activePageStrokes
        } else {
            activePageStrokes + pendingStrokes.filter { pending -> activePageStrokes.none { it === pending } }
        }
    }

    // Load bitmap + strokes + prefetch nearby (±2) whenever active page changes
    LaunchedEffect(isInitialized, activePage.id, activePage.sourceAssetName, activePage.sourcePageIndex) {
        if (!isInitialized) return@LaunchedEffect
        pendingStrokes = emptyList()
        if (!strokesByPage.containsKey(activePage.id)) {
            val loaded = store.loadPageStrokes(activePage.id)
            strokesByPage = strokesByPage + (activePage.id to loaded)
        }
        renderedPage = bitmapCache.renderFullPage(activePage)
        scope.launch {
            bitmapCache.prefetchNearby(manifest.pages, manifest.activePageIndex)
        }
    }

    fun pushUndoSnapshot() {
        undoStack = (undoStack + HistorySnapshot(manifest, strokesByPage)).takeLast(40)
        redoStack = emptyList()
    }

    fun persistManifestAndPage(newManifest: NotebookManifest, pageIdToSave: String?, strokes: List<Stroke>?) {
        scope.launch {
            store.saveManifest(newManifest)
            if (pageIdToSave != null && strokes != null) {
                store.savePageStrokes(pageIdToSave, strokes)
            }
        }
    }

    fun resolveInsertIndex(currentIdx: Int, total: Int, placement: InsertPlacement): Int = when (placement) {
        InsertPlacement.AFTER_CURRENT -> (currentIdx + 1).coerceIn(0, total)
        InsertPlacement.BEFORE_CURRENT -> currentIdx.coerceIn(0, total)
        InsertPlacement.FIRST_PAGE -> 0
        InsertPlacement.LAST_PAGE -> total
    }

    fun insertPagesAtPlacement(newPages: List<NotebookPage>) {
        if (newPages.isEmpty()) return
        pushUndoSnapshot()
        val insertIdx = resolveInsertIndex(manifest.activePageIndex, manifest.pages.size, insertPlacement)
        val updated = manifest.pages.toMutableList().apply { addAll(insertIdx, newPages) }
        val nextManifest = manifest.copy(pages = updated, activePageIndex = insertIdx)
        manifest = nextManifest
        persistManifestAndPage(nextManifest, null, null)
        scope.launch {
            snackbarHostState.showSnackbar("Added ${newPages.size} page(s) (${insertPlacement.label})")
        }
    }

    fun jumpToPageIndex(newIndex: Int) {
        val clamped = newIndex.coerceIn(0, (manifest.pages.size - 1).coerceAtLeast(0))
        if (clamped == manifest.activePageIndex) return
        val nextManifest = manifest.copy(activePageIndex = clamped)
        manifest = nextManifest
        persistManifestAndPage(nextManifest, null, null)
    }

    fun performUndo() {
        val prev = undoStack.lastOrNull() ?: return
        redoStack = redoStack + HistorySnapshot(manifest, strokesByPage)
        undoStack = undoStack.dropLast(1)
        manifest = prev.manifest
        strokesByPage = prev.strokesByPage
        val restoredPageId = manifest.pages[manifest.activePageIndex].id
        persistManifestAndPage(manifest, restoredPageId, strokesByPage[restoredPageId].orEmpty())
    }

    fun performRedo() {
        val next = redoStack.lastOrNull() ?: return
        undoStack = undoStack + HistorySnapshot(manifest, strokesByPage)
        redoStack = redoStack.dropLast(1)
        manifest = next.manifest
        strokesByPage = next.strokesByPage
        val restoredPageId = manifest.pages[manifest.activePageIndex].id
        persistManifestAndPage(manifest, restoredPageId, strokesByPage[restoredPageId].orEmpty())
    }

    // SAF Pickers for Universal Import Pipeline
    val importPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val importedPages = importer.importPdf(uri)
                    insertPagesAtPlacement(importedPages)
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("PDF import failed: ${err.localizedMessage}")
                }
            }
        }
    }

    val importImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                runCatching {
                    val importedPages = importer.importImages(uris)
                    insertPagesAtPlacement(importedPages)
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Image import failed: ${err.localizedMessage}")
                }
            }
        }
    }

    val defaultBrush = remember {
        Brush.createWithComposeColor(
            family = StockBrushes.pressurePen(),
            color = Color(0xFF1A237E),
            size = 5f,
            epsilon = 0.1f,
        )
    }
    val canvasStrokeRenderer = remember { CanvasStrokeRenderer.create() }
    val identityMatrix = remember { AndroidMatrix() }

    val usedRamMb = remember(strokesToDraw.size, activePage.id, renderedPage) {
        val rt = Runtime.getRuntime()
        ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
    }

    // Helper: check if a canvas tap hits an Android 16 PDF GotoLink
    fun handlePdfLinkTap(tapOffset: Offset) {
        val pageData = renderedPage ?: return
        if (pageData.gotoLinks.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) return

        val bmp = pageData.bitmap ?: return
        val cw = canvasSize.width.toFloat()
        val ch = canvasSize.height.toFloat()

        // Reverse zoom & pan around canvas center
        val centerX = cw / 2f
        val centerY = ch / 2f
        val unscaledX = (tapOffset.x - panOffset.x - centerX) / animatedScale + centerX
        val unscaledY = (tapOffset.y - panOffset.y - centerY) / animatedScale + centerY

        // Fit-rect of bitmap inside canvas
        val fitScale = min(cw / bmp.width.toFloat(), ch / bmp.height.toFloat())
        val drawW = bmp.width * fitScale
        val drawH = bmp.height * fitScale
        val left = (cw - drawW) / 2f
        val top = (ch - drawH) / 2f

        if (unscaledX < left || unscaledX > left + drawW || unscaledY < top || unscaledY > top + drawH) {
            return
        }

        val pdfX = ((unscaledX - left) / drawW) * pageData.pdfWidthPts
        val pdfY = ((unscaledY - top) / drawH) * pageData.pdfHeightPts

        val hit = pageData.gotoLinks.firstOrNull { link ->
            link.boundsInPdfPoints.any { rect ->
                pdfX >= rect.left - 6f && pdfX <= rect.right + 6f &&
                    pdfY >= rect.top - 6f && pdfY <= rect.bottom + 6f
            }
        } ?: return

        // Find the matching notebook page belonging to the same PDF asset
        val targetNotebookIndex = manifest.pages.indexOfFirst { p ->
            p.kind == PageKind.PDF_PAGE &&
                p.sourceAssetName == activePage.sourceAssetName &&
                p.sourcePageIndex == hit.targetPdfPageIndex
        }
        if (targetNotebookIndex >= 0) {
            jumpToPageIndex(targetNotebookIndex)
            scope.launch {
                snackbarHostState.showSnackbar("Jumped to Page ${targetNotebookIndex + 1}")
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFECEFF1))
                .statusBarsPadding(),
        ) {
            // Top Toolbar
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    IconButton(onClick = { showPageManager = true }) {
                        Icon(Icons.Default.GridView, contentDescription = "Page Manager")
                    }

                    Button(onClick = { importPdfLauncher.launch(arrayOf("application/pdf")) }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import PDF")
                    }

                    // Tool switcher: Pen / Eraser / Hand+Links
                    FilterChip(
                        selected = activeTool == ActiveTool.PEN,
                        onClick = { activeTool = ActiveTool.PEN },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Pen") },
                    )
                    FilterChip(
                        selected = activeTool == ActiveTool.ERASER,
                        onClick = { activeTool = ActiveTool.ERASER },
                        leadingIcon = { Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Eraser") },
                    )
                    FilterChip(
                        selected = activeTool == ActiveTool.HAND_LINK,
                        onClick = { activeTool = ActiveTool.HAND_LINK },
                        leadingIcon = { Icon(Icons.Default.PanTool, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Links") },
                    )

                    val undoTint by animateColorAsState(
                        if (undoStack.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                        label = "undoTint",
                    )
                    val redoTint by animateColorAsState(
                        if (redoStack.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                        label = "redoTint",
                    )

                    IconButton(onClick = { performUndo() }, enabled = undoStack.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = undoTint)
                    }
                    IconButton(onClick = { performRedo() }, enabled = redoStack.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = redoTint)
                    }

                    FilterChip(
                        selected = stylusOnlyMode,
                        onClick = { onStylusOnlyToggle(!stylusOnlyMode) },
                        label = { Text(if (stylusOnlyMode) "Palm: ON" else "Palm: OFF") },
                    )

                    OutlinedButton(
                        onClick = { jumpToPageIndex(manifest.activePageIndex - 1) },
                        enabled = manifest.activePageIndex > 0,
                    ) { Text("Prev") }

                    OutlinedButton(
                        onClick = { jumpToPageIndex(manifest.activePageIndex + 1) },
                        enabled = manifest.activePageIndex < manifest.pages.size - 1,
                    ) { Text("Next") }

                    Spacer(modifier = Modifier.weight(1f))

                    Text(
                        text = "API ${Build.VERSION.SDK_INT} | Links: ${renderedPage?.gotoLinks?.size ?: 0} | ${usedRamMb}MB",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Main Canvas Area
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        onCanvasTopYChanged(coords.positionInWindow().y)
                    }
                    .onSizeChanged { canvasSize = it }
                    .background(Color(0xFFCFD8DC))
                    .pointerInput(isFrameLocked, activeTool) {
                        if (!isFrameLocked && activeTool == ActiveTool.HAND_LINK) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                targetScale = (targetScale * zoom).coerceIn(0.6f, 4.0f)
                                panOffset += pan
                            }
                        }
                    }
                    .pointerInput(activePage.id, renderedPage, animatedScale, panOffset) {
                        detectTapGestures { tapOffset ->
                            handlePdfLinkTap(tapOffset)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val animatedRotation by animateFloatAsState(
                    targetValue = activePage.rotationDegrees.toFloat(),
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "canvasRot",
                )

                // Zoomed + Panned + Rotated Page Surface
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = animatedScale
                            scaleY = animatedScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                            rotationZ = animatedRotation
                        },
                ) {
                    val bmp = renderedPage?.bitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Page ${manifest.activePageIndex + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White),
                        ) {
                            val spacing = 56f
                            var y = spacing
                            while (y < size.height) {
                                drawLine(
                                    color = Color(0xFFE3F2FD),
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 2f,
                                )
                                y += spacing
                            }
                        }
                    }

                    // Layer 1: Dry finalized strokes
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val nativeCanvas = drawContext.canvas.nativeCanvas
                        strokesToDraw.forEach { stroke ->
                            nativeCanvas.withSave {
                                canvasStrokeRenderer.draw(
                                    canvas = this,
                                    stroke = stroke,
                                    strokeToScreenTransform = identityMatrix,
                                )
                            }
                        }
                        eraserCursor?.let { pos ->
                            drawCircle(
                                color = Color(0x66EF5350),
                                radius = 28f,
                                center = pos,
                            )
                        }
                    }

                    // Layer 2: Wet Ink OR Eraser Handler
                    when (activeTool) {
                        ActiveTool.PEN -> {
                            InProgressStrokes(
                                defaultBrush = defaultBrush,
                                nextBrush = { defaultBrush },
                                onStrokesFinished = { newStrokes ->
                                    pushUndoSnapshot()
                                    pendingStrokes = pendingStrokes + newStrokes
                                    val updated = activePageStrokes + newStrokes
                                    strokesByPage = strokesByPage + (activePage.id to updated)
                                    persistManifestAndPage(manifest, activePage.id, updated)
                                },
                            )
                        }

                        ActiveTool.ERASER -> {
                            var erasedInGesture by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(activePage.id) {
                                        detectDragGestures(
                                            onDragStart = { offset ->
                                                erasedInGesture = false
                                                eraserCursor = offset
                                            },
                                            onDragEnd = {
                                                eraserCursor = null
                                                if (erasedInGesture) {
                                                    persistManifestAndPage(
                                                        manifest,
                                                        activePage.id,
                                                        strokesByPage[activePage.id].orEmpty(),
                                                    )
                                                }
                                            },
                                            onDragCancel = { eraserCursor = null },
                                            onDrag = { change, _ ->
                                                val pos = change.position
                                                eraserCursor = pos
                                                val current = strokesByPage[activePage.id].orEmpty()
                                                val remaining = current.filterNot { stroke ->
                                                    StrokeEraser.hitsStroke(stroke, pos.x, pos.y)
                                                }
                                                if (remaining.size != current.size) {
                                                    if (!erasedInGesture) {
                                                        pushUndoSnapshot()
                                                        erasedInGesture = true
                                                    }
                                                    strokesByPage = strokesByPage + (activePage.id to remaining)
                                                }
                                                change.consume()
                                            },
                                        )
                                    },
                            )
                        }

                        ActiveTool.HAND_LINK -> {
                            // Hand/Link mode: taps trigger PDF GotoLinks, drags pan/zoom
                        }
                    }
                }
            }
        }

        // Bottom-left Notewise-style Zoom / Lock / Page Jump Pill
        BottomStatusPill(
            zoomPercent = (animatedScale * 100f).roundToInt(),
            isFrameLocked = isFrameLocked,
            currentPageNumber = manifest.activePageIndex + 1,
            totalPages = manifest.pages.size,
            onZoomPillClick = { showZoomPopover = true },
            onToggleFrameLock = { isFrameLocked = !isFrameLocked },
            onPageNumberClick = { showGoToPage = true },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
        )

        // Snackbar Host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
        )

        // Zoom-to-Fit & Lock Popover
        ZoomPopoverOverlay(
            visible = showZoomPopover,
            zoomPercent = (animatedScale * 100f).roundToInt(),
            isFrameLocked = isFrameLocked,
            onZoomToFit = {
                targetScale = 1f
                panOffset = Offset.Zero
            },
            onSetZoom = { z ->
                targetScale = z
                if (z == 1f) panOffset = Offset.Zero
            },
            onToggleFrameLock = { isFrameLocked = it },
            onDismiss = { showZoomPopover = false },
        )

        // Go-to-Page Modal with Validation
        GoToPageModal(
            visible = showGoToPage,
            currentPageNumber = manifest.activePageIndex + 1,
            totalPages = manifest.pages.size,
            onJumpToPageIndex = { jumpToPageIndex(it) },
            onDismiss = { showGoToPage = false },
        )

        // Notewise-Style Page Manager Grid Overlay
        PageManagerOverlay(
            visible = showPageManager,
            pages = manifest.pages,
            activePageIndex = manifest.activePageIndex,
            bitmapCache = bitmapCache,
            insertPlacement = insertPlacement,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            onPlacementChange = { insertPlacement = it },
            onSelectPage = { jumpToPageIndex(it) },
            onAddBlankPage = { insertPagesAtPlacement(listOf(NotebookPage())) },
            onImportPdf = { importPdfLauncher.launch(arrayOf("application/pdf")) },
            onImportImages = { importImagesLauncher.launch(arrayOf("image/*")) },
            onDuplicatePage = { idx ->
                pushUndoSnapshot()
                val original = manifest.pages[idx]
                val copy = original.copy(id = java.util.UUID.randomUUID().toString())
                val updated = manifest.pages.toMutableList().apply { add(idx + 1, copy) }
                val nextManifest = manifest.copy(pages = updated, activePageIndex = idx + 1)
                manifest = nextManifest
                val originalStrokes = strokesByPage[original.id].orEmpty()
                strokesByPage = strokesByPage + (copy.id to originalStrokes)
                scope.launch {
                    store.copyPageStrokes(original.id, copy.id)
                    store.saveManifest(nextManifest)
                }
            },
            onDeletePage = { idx ->
                if (manifest.pages.size <= 1) return@PageManagerOverlay
                pushUndoSnapshot()
                val removed = manifest.pages[idx]
                val updated = manifest.pages.toMutableList().apply { removeAt(idx) }
                val nextIdx = manifest.activePageIndex.coerceIn(0, updated.size - 1)
                val nextManifest = manifest.copy(pages = updated, activePageIndex = nextIdx)
                manifest = nextManifest
                strokesByPage = strokesByPage - removed.id
                scope.launch {
                    store.deletePageStrokes(removed.id)
                    store.saveManifest(nextManifest)
                }
            },
            onRotatePage = { idx ->
                pushUndoSnapshot()
                val updated = manifest.pages.toMutableList()
                val page = updated[idx]
                updated[idx] = page.copy(rotationDegrees = (page.rotationDegrees + 90) % 360)
                val nextManifest = manifest.copy(pages = updated)
                manifest = nextManifest
                persistManifestAndPage(nextManifest, null, null)
            },
            onToggleBookmark = { idx ->
                pushUndoSnapshot()
                val updated = manifest.pages.toMutableList()
                val page = updated[idx]
                updated[idx] = page.copy(bookmarked = !page.bookmarked)
                val nextManifest = manifest.copy(pages = updated)
                manifest = nextManifest
                persistManifestAndPage(nextManifest, null, null)
            },
            onUndo = { performUndo() },
            onRedo = { performRedo() },
            onClose = { showPageManager = false },
        )
    }
}
