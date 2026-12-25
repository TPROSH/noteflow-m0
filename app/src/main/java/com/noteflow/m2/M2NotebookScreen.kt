package com.noteflow.m2

import android.graphics.Bitmap
import android.graphics.Matrix as AndroidMatrix
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.input.motionprediction.MotionEventPredictor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.ExperimentalComposeUiApi
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.activity.result.IntentSenderRequest
import android.app.Activity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.graphics.withSave
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class ForegroundHistorySnapshot(
    val manifest: NotebookManifest,
    val strokesByPage: Map<String, List<Stroke>>,
    val foregroundOverlaysByPage: Map<String, PageOverlayData>,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun M2NotebookScreen(
    notebookId: String = NotebookStore.DEFAULT_NOTEBOOK_ID,
    notebookTitle: String = "My Notebook",
    folderPathSegments: List<String> = emptyList(),
    onBackToLibrary: () -> Unit = {},
    onNotebookModified: () -> Unit = {},
    onNotebookSynced: () -> Unit = {},
    stylusOnlyMode: Boolean,
    cycleToolSignal: Int,
    onStylusOnlyToggle: (Boolean) -> Unit,
    onCanvasTopYChanged: (Float) -> Unit,
    onOverlayOpenChanged: (Boolean) -> Unit,
    onFrameLockedChanged: (Boolean) -> Unit,
    onActiveToolChanged: (ActiveTool) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val store = remember(notebookId) { NotebookStore(context, notebookId) }
    val importer = remember { ImportConverter(context, store) }
    val bitmapCache = remember { PageBitmapCache(store) }

    DisposableEffect(Unit) {
        onDispose { bitmapCache.closeAll() }
    }

    // Persisted notebook state
    var manifest by remember { mutableStateOf(NotebookManifest()) }
    var strokesByPage by remember { mutableStateOf<Map<String, List<Stroke>>>(emptyMap()) }
    var overlaysByPage by remember { mutableStateOf<Map<String, PageOverlayData>>(emptyMap()) }
    var overlayBitmaps by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var pendingStrokes by remember { mutableStateOf<List<Stroke>>(emptyList()) }
    var isInitialized by remember { mutableStateOf(false) }

    // Layer-aware Undo / Redo (preserves embedded background images)
    var undoStack by remember { mutableStateOf<List<ForegroundHistorySnapshot>>(emptyList()) }
    var redoStack by remember { mutableStateOf<List<ForegroundHistorySnapshot>>(emptyList()) }

    // Tools & Settings
    var activeTool by remember { mutableStateOf(ActiveTool.PEN) }
    var penSettings by remember { mutableStateOf(PenSettings()) }
    var highlighterSettings by remember { mutableStateOf(HighlighterSettings()) }
    var laserSettings by remember { mutableStateOf(LaserSettings()) }

    // Popovers & Modals
    var showToolPopover by remember { mutableStateOf(false) }
    var showPageManager by remember { mutableStateOf(false) }
    var showZoomPopover by remember { mutableStateOf(false) }
    var showGoToPage by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRecolorDialog by remember { mutableStateOf(false) }
    var showThicknessDialog by remember { mutableStateOf(false) }
    var showDefaultTemplateDialog by remember { mutableStateOf(false) }
    var selectionClipboard by remember { mutableStateOf(SelectionClipboard()) }
    var isLaserPenDown by remember { mutableStateOf(false) }

    // M3 Google Drive Sync & Laptop PDF Export state
    val driveSyncManager = remember(context) { DriveSyncManager(context) }
    var driveSyncState by remember {
        mutableStateOf(
            DriveSyncUiState(
                isConnected = driveSyncManager.wasConnected(),
                autoSyncEnabled = driveSyncManager.isAutoSyncEnabled(),
                lastSyncTimeText = driveSyncManager.formatLastSyncTime(),
            ),
        )
    }
    var showDriveSyncDialog by remember { mutableStateOf(false) }
    var pendingDriveAction by remember { mutableStateOf<String?>(null) } // "sync_pdf", "sync_only", "restore"
    var lastDirtyMs by remember { mutableLongStateOf(0L) }

    // M4 Offline FTS5 Search + OCR/Math-to-LaTeX + Open-Source ONNX Runtime 1.20.0
    val searchDb = remember(context) { SearchIndexDb(context) }
    val ocrEngine = remember(context) { OfflineOcrEngine(context) }
    var showSearchOcrDialog by remember { mutableStateOf(false) }
    var searchOcrInitialTab by remember { mutableIntStateOf(0) }
    val liveCalligraphyBuffer = remember { ArrayList<LiveCalPoint>(256) }
    val liveCalligraphyPredicted = remember { ArrayList<LiveCalPoint>(16) }
    var liveCalligraphyVersion by remember { mutableIntStateOf(0) }
    val hostView = LocalView.current
    val motionPredictor = remember(hostView) { MotionEventPredictor.newInstance(hostView) }

    // M5 Offline Knowledge Graph state
    var showKnowledgeGraph by remember { mutableStateOf(false) }
    var graphRefreshNonce by remember { mutableIntStateOf(0) }
    var insertPlacement by remember { mutableStateOf(InsertPlacement.AFTER_CURRENT) }

    // Lasso / Free-Selection state (can hold multiple strokes, shapes, and images)
    var lassoPolygon by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var selectedStrokeIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedShapeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedImageId by remember { mutableStateOf<String?>(null) }
    var croppingImage by remember { mutableStateOf<PageImageOverlay?>(null) }
    var selectedTextId by remember { mutableStateOf<String?>(null) }
    var showConvertDialog by remember { mutableStateOf(false) }
    var convertDialogMathMode by remember { mutableStateOf(false) }
    var editingTextOverlay by remember { mutableStateOf<PageTextOverlay?>(null) }
    var lastChosenFontId by remember { mutableStateOf("hw_neat") }

    // Zoom, Pan & Frame Lock
    var targetScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var isFrameLocked by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "zoomScale",
    )

    // Current rendered page + eraser cursor + smooth fading laser
    var renderedPage by remember { mutableStateOf<LoadedPageRender?>(null) }
    var eraserCursor by remember { mutableStateOf<Offset?>(null) }
    var laserPoints by remember { mutableStateOf<List<LaserPoint>>(emptyList()) }
    var laserNowMs by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var currentLaserStrokeId by remember { mutableLongStateOf(1L) }

    fun clearSelection() {
        lassoPolygon = emptyList()
        selectedStrokeIndices = emptySet()
        selectedShapeIds = emptySet()
        selectedImageId = null
        selectedTextId = null
    }

    fun cycleToNextTool() {
        val next = activeTool.nextTool()
        activeTool = next
        showToolPopover = false
        if (next != ActiveTool.LASSO) clearSelection()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar("Tool: ${next.label}")
        }
    }

    // Respond to stylus button cycle signal from MainActivity
    LaunchedEffect(cycleToolSignal) {
        if (cycleToolSignal > 0) cycleToNextTool()
    }

    val anyOverlayOpen = showPageManager || showZoomPopover || showGoToPage || showToolPopover ||
        showRecolorDialog || showThicknessDialog || showDefaultTemplateDialog || showDriveSyncDialog ||
        showSearchOcrDialog || showKnowledgeGraph || showConvertDialog || showOverflowMenu ||
        croppingImage != null
    LaunchedEffect(anyOverlayOpen) {
        onOverlayOpenChanged(anyOverlayOpen)
    }
    LaunchedEffect(activeTool) { onActiveToolChanged(activeTool) }
    LaunchedEffect(isFrameLocked) { onFrameLockedChanged(isFrameLocked) }

    // Smooth Fading Laser ticker: stays 100% solid while pen is touching screen,
    // starts 0s..10s vanish countdown ONLY after pen lifts off screen!
    LaunchedEffect(laserPoints.isNotEmpty(), isLaserPenDown) {
        while (laserPoints.isNotEmpty()) {
            val now = SystemClock.uptimeMillis()
            laserNowMs = now
            if (!isLaserPenDown) {
                val alive = laserPoints.filter { p ->
                    p.fadeStartMs == Long.MAX_VALUE || now < (p.fadeStartMs + 600L)
                }
                if (alive.size != laserPoints.size) {
                    laserPoints = alive
                }
            }
            delay(16L)
        }
    }

    // Load saved manifest + first page on launch
    LaunchedEffect(Unit) {
        val loaded = store.loadManifest()
        val safeIdx = loaded.activePageIndex.coerceIn(0, (loaded.pages.size - 1).coerceAtLeast(0))
        val syncedTitle = notebookTitle.takeIf { it.isNotBlank() } ?: loaded.title
        manifest = loaded.copy(title = syncedTitle, activePageIndex = safeIdx)
        val firstPageId = manifest.pages[safeIdx].id
        strokesByPage = mapOf(firstPageId to store.loadPageStrokes(firstPageId))
        overlaysByPage = mapOf(firstPageId to store.loadPageOverlays(firstPageId))
        isInitialized = true
    }

    suspend fun indexSinglePageForGraph(
        page: NotebookPage,
        pageIndex: Int,
        pageStrokes: List<Stroke>,
        pageOv: PageOverlayData,
    ): Boolean = withContext(Dispatchers.IO) {
        if (pageStrokes.isEmpty() && pageOv.textItems.isEmpty() && pageOv.shapes.isEmpty()) return@withContext false
        runCatching {
            val existing = searchDb.getPage(page.id)
            val scan = ocrEngine.analyzePageInk(pageStrokes, pageOv.shapes)
            val inkOcrText = if (pageStrokes.isNotEmpty()) {
                runCatching { ocrEngine.recognizeHandwriting(pageStrokes, allowDownload = false).bestText }.getOrDefault("")
            } else ""
            val overlayText = pageOv.textItems.joinToString("\n") { it.text }.trim()
            val overlayLatex = pageOv.textItems.mapNotNull { it.latexSource.takeIf { s -> s.isNotBlank() } }.joinToString("\n").trim()
            val mergedText = listOfNotNull(
                overlayText.takeIf { it.isNotBlank() },
                inkOcrText.takeIf { it.isNotBlank() },
                existing?.recognizedText?.takeIf { it.isNotBlank() && !it.startsWith("Detected ") },
                scan.summaryText.takeIf { overlayText.isBlank() && inkOcrText.isBlank() && existing?.recognizedText.isNullOrBlank() },
            ).distinct().joinToString("\n")
            val mergedLatex = listOfNotNull(
                overlayLatex.takeIf { it.isNotBlank() },
                existing?.latexEquations?.takeIf { it.isNotBlank() },
                scan.latexCandidate.takeIf { overlayLatex.isBlank() && existing?.latexEquations.isNullOrBlank() },
            ).distinct().joinToString("\n")
            val tagSource = "${page.label}\n$mergedText"
            val tags = (existing?.tags.orEmpty() + OfflineOcrEngine.extractTags(tagSource)).distinct()
            val links = (existing?.backlinks.orEmpty() + OfflineOcrEngine.extractBacklinks(tagSource)).distinct()
            searchDb.upsertPage(
                PageIndexRecord(
                    pageId = page.id,
                    pageNumber = pageIndex + 1,
                    title = existing?.title?.ifBlank { page.label } ?: page.label,
                    recognizedText = mergedText,
                    latexEquations = mergedLatex,
                    tags = tags,
                    backlinks = links,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
            true
        }.getOrDefault(false)
    }

    // Silently prefetch 20MB offline ML Kit English handwriting model once so To Text / To Math is instant
    LaunchedEffect(Unit) {
        runCatching { ocrEngine.ensureOfflineInkModelDownloaded() }
    }

    // Automatic full-notebook background Knowledge Graph scan on launch
    LaunchedEffect(isInitialized) {
        if (!isInitialized) return@LaunchedEffect
        var anyIndexed = false
        val pagesSnapshot = manifest.pages
        withContext(Dispatchers.IO) {
            val existingIds = runCatching { searchDb.getAllPages().map { it.pageId }.toSet() }.getOrDefault(emptySet())
            pagesSnapshot.forEachIndexed { idx, page ->
                if (page.id !in existingIds) {
                    val st = strokesByPage[page.id] ?: runCatching { store.loadPageStrokes(page.id) }.getOrDefault(emptyList())
                    val ov = overlaysByPage[page.id] ?: runCatching { store.loadPageOverlays(page.id) }.getOrDefault(PageOverlayData())
                    if (indexSinglePageForGraph(page, idx, st, ov)) {
                        anyIndexed = true
                    }
                }
            }
        }
        if (anyIndexed) graphRefreshNonce++
    }

    // Automatic debounced Knowledge Graph & Search auto-indexer (2.0s after edits)
    LaunchedEffect(lastDirtyMs, manifest.activePageIndex) {
        if (lastDirtyMs <= 0L || !isInitialized) return@LaunchedEffect
        delay(2000L)
        val page = manifest.pages.getOrNull(manifest.activePageIndex) ?: return@LaunchedEffect
        val pageStrokes = strokesByPage[page.id].orEmpty()
        val pageOv = overlaysByPage[page.id] ?: PageOverlayData()
        if (indexSinglePageForGraph(page, manifest.activePageIndex, pageStrokes, pageOv)) {
            graphRefreshNonce++
        }
    }

    // Instant flush-index current page when opening Knowledge Graph
    LaunchedEffect(showKnowledgeGraph) {
        if (!showKnowledgeGraph || !isInitialized) return@LaunchedEffect
        val page = manifest.pages.getOrNull(manifest.activePageIndex) ?: return@LaunchedEffect
        val pageStrokes = strokesByPage[page.id].orEmpty()
        val pageOv = overlaysByPage[page.id] ?: PageOverlayData()
        if (indexSinglePageForGraph(page, manifest.activePageIndex, pageStrokes, pageOv)) {
            graphRefreshNonce++
        }
    }

    val activePage = manifest.pages.getOrElse(manifest.activePageIndex) { manifest.pages.first() }
    val activePageStrokes = strokesByPage[activePage.id].orEmpty()
    val activePageOverlays = overlaysByPage[activePage.id] ?: PageOverlayData()

    // Anti-flicker synchronous handoff for Jetpack Ink 1.0.0
    SideEffect {
        if (pendingStrokes.isNotEmpty()) {
            pendingStrokes = if (activePageStrokes.isEmpty()) {
                emptyList()
            } else {
                pendingStrokes.filter { pending -> activePageStrokes.none { it === pending } }
            }
        }
    }

    val strokesToDraw = remember(activePageStrokes, pendingStrokes, manifest.darkMode) {
        val combined = if (pendingStrokes.isEmpty()) {
            activePageStrokes
        } else {
            activePageStrokes + pendingStrokes.filter { pending -> activePageStrokes.none { it === pending } }
        }
        combined.map { SmartColorInverter.adaptStrokeForTheme(it, manifest.darkMode) }
    }

    LaunchedEffect(isInitialized, activePage.id, activePage.sourceAssetName, activePage.sourcePageIndex) {
        if (!isInitialized) return@LaunchedEffect
        pendingStrokes = emptyList()
        clearSelection()
        if (!strokesByPage.containsKey(activePage.id)) {
            strokesByPage = strokesByPage + (activePage.id to store.loadPageStrokes(activePage.id))
        }
        if (!overlaysByPage.containsKey(activePage.id)) {
            overlaysByPage = overlaysByPage + (activePage.id to store.loadPageOverlays(activePage.id))
        }
        renderedPage = bitmapCache.renderFullPage(activePage)
        scope.launch { bitmapCache.prefetchNearby(manifest.pages, manifest.activePageIndex) }
    }

    LaunchedEffect(activePageOverlays.images) {
        activePageOverlays.images.forEach { img ->
            if (!overlayBitmaps.containsKey(img.assetName)) {
                bitmapCache.loadOverlayBitmap(img.assetName)?.let { bmp ->
                    overlayBitmaps = overlayBitmaps + (img.assetName to bmp)
                }
            }
        }
    }

    fun clampPan(offset: Offset, scale: Float): Offset {
        if (scale <= 1.01f || canvasSize.width <= 0 || canvasSize.height <= 0) return Offset.Zero
        val maxX = (canvasSize.width * (scale - 1f)) / 2f + 48f
        val maxY = (canvasSize.height * (scale - 1f)) / 2f + 48f
        return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
    }

    fun buildForegroundMap(source: Map<String, PageOverlayData>): Map<String, PageOverlayData> =
        source.mapValues { (_, data) ->
            data.copy(images = data.images.filterNot { it.isEmbeddedInBackground })
        }

    fun restoreForegroundWithEmbeddedPreserved(
        savedForeground: Map<String, PageOverlayData>,
    ): Map<String, PageOverlayData> {
        val allPageIds = (overlaysByPage.keys + savedForeground.keys)
        return allPageIds.associateWith { pid ->
            val embeddedNow = overlaysByPage[pid]?.images?.filter { it.isEmbeddedInBackground }.orEmpty()
            val fg = savedForeground[pid] ?: PageOverlayData()
            PageOverlayData(
                shapes = fg.shapes,
                images = embeddedNow + fg.images.filterNot { it.isEmbeddedInBackground },
                textItems = fg.textItems,
            )
        }
    }

    fun pushUndoSnapshot() {
        undoStack = (
            undoStack + ForegroundHistorySnapshot(
                manifest = manifest,
                strokesByPage = strokesByPage,
                foregroundOverlaysByPage = buildForegroundMap(overlaysByPage),
            )
            ).takeLast(40)
        redoStack = emptyList()
    }

    fun persistState(
        newManifest: NotebookManifest,
        pageIdToSave: String? = null,
        strokes: List<Stroke>? = null,
        overlays: PageOverlayData? = null,
    ) {
        lastDirtyMs = SystemClock.uptimeMillis()
        onNotebookModified()
        val stampedManifest = if (pageIdToSave != null && canvasSize.width > 100 && canvasSize.height > 100) {
            val cw = canvasSize.width.toFloat()
            val ch = canvasSize.height.toFloat()
            val updatedPages = newManifest.pages.map { p ->
                if (p.id == pageIdToSave && (p.coordWidth <= 0f || p.coordHeight <= 0f)) {
                    p.copy(coordWidth = cw, coordHeight = ch)
                } else p
            }
            if (updatedPages != newManifest.pages) newManifest.copy(pages = updatedPages) else newManifest
        } else {
            newManifest
        }
        if (stampedManifest !== newManifest) {
            manifest = stampedManifest
        }
        scope.launch {
            runCatching {
                store.saveManifest(stampedManifest)
                if (pageIdToSave != null && strokes != null) store.savePageStrokes(pageIdToSave, strokes)
                if (pageIdToSave != null && overlays != null) store.savePageOverlays(pageIdToSave, overlays)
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
        persistState(nextManifest)
        scope.launch { snackbarHostState.showSnackbar("Added ${newPages.size} page(s) (${insertPlacement.label})") }
    }

    fun jumpToPageIndex(newIndex: Int) {
        val clamped = newIndex.coerceIn(0, (manifest.pages.size - 1).coerceAtLeast(0))
        if (clamped == manifest.activePageIndex) return
        val nextManifest = manifest.copy(activePageIndex = clamped)
        manifest = nextManifest
        targetScale = 1f
        panOffset = Offset.Zero
        persistState(nextManifest)
    }

    fun performUndo() {
        val prev = undoStack.lastOrNull() ?: return
        redoStack = redoStack + ForegroundHistorySnapshot(
            manifest = manifest,
            strokesByPage = strokesByPage,
            foregroundOverlaysByPage = buildForegroundMap(overlaysByPage),
        )
        undoStack = undoStack.dropLast(1)
        manifest = prev.manifest
        strokesByPage = prev.strokesByPage
        overlaysByPage = restoreForegroundWithEmbeddedPreserved(prev.foregroundOverlaysByPage)
        clearSelection()
        val safeIdx = manifest.activePageIndex.coerceIn(0, (manifest.pages.size - 1).coerceAtLeast(0))
        val pid = manifest.pages.getOrNull(safeIdx)?.id
        persistState(manifest, pid, pid?.let { strokesByPage[it].orEmpty() }, pid?.let { overlaysByPage[it] ?: PageOverlayData() })
    }

    fun performRedo() {
        val next = redoStack.lastOrNull() ?: return
        undoStack = undoStack + ForegroundHistorySnapshot(
            manifest = manifest,
            strokesByPage = strokesByPage,
            foregroundOverlaysByPage = buildForegroundMap(overlaysByPage),
        )
        redoStack = redoStack.dropLast(1)
        manifest = next.manifest
        strokesByPage = next.strokesByPage
        overlaysByPage = restoreForegroundWithEmbeddedPreserved(next.foregroundOverlaysByPage)
        clearSelection()
        val safeIdx = manifest.activePageIndex.coerceIn(0, (manifest.pages.size - 1).coerceAtLeast(0))
        val pid = manifest.pages.getOrNull(safeIdx)?.id
        persistState(manifest, pid, pid?.let { strokesByPage[it].orEmpty() }, pid?.let { overlaysByPage[it] ?: PageOverlayData() })
    }

    fun updateActiveOverlays(
        transform: (PageOverlayData) -> PageOverlayData,
        recordUndo: Boolean = true,
        persist: Boolean = true,
    ) {
        if (recordUndo) pushUndoSnapshot()
        val current = overlaysByPage[activePage.id] ?: PageOverlayData()
        val nextData = transform(current)
        overlaysByPage = overlaysByPage + (activePage.id to nextData)
        if (persist) {
            persistState(manifest, activePage.id, overlays = nextData)
        }
    }

    // Compute combined bounding box of all currently selected strokes & shapes (for Lasso move/resize)
    val selectionBounds: Rect? = remember(selectedStrokeIndices, selectedShapeIds, activePageStrokes, activePageOverlays.shapes) {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var any = false

        selectedStrokeIndices.forEach { idx ->
            activePageStrokes.getOrNull(idx)?.let { st ->
                StrokeEraser.strokeBounds(st)?.let { r ->
                    minX = min(minX, r.left); minY = min(minY, r.top)
                    maxX = max(maxX, r.right); maxY = max(maxY, r.bottom)
                    any = true
                }
            }
        }
        activePageOverlays.shapes.filter { it.id in selectedShapeIds }.forEach { sh ->
            val hw = max(sh.width / 2f, abs(sh.lineDx))
            val hh = max(sh.height / 2f, abs(sh.lineDy))
            minX = min(minX, sh.centerX - hw); minY = min(minY, sh.centerY - hh)
            maxX = max(maxX, sh.centerX + hw); maxY = max(maxY, sh.centerY + hh)
            any = true
        }
        if (any) Rect(minX - 16f, minY - 16f, maxX + 16f, maxY + 16f) else null
    }

    // SAF Pickers
    val importPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { insertPagesAtPlacement(importer.importPdf(uri)) }
                    .onFailure { snackbarHostState.showSnackbar("PDF import failed: ${it.localizedMessage}") }
            }
        }
    }

    val importImagesAsPagesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                runCatching { insertPagesAtPlacement(importer.importImagesAsPages(uris)) }
                    .onFailure { snackbarHostState.showSnackbar("Image import failed: ${it.localizedMessage}") }
            }
        }
    }

    // Crash-safe image insertion onto current page + auto-switch to Select tool so user can move/crop immediately
    val insertOverlayImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val w = canvasSize.width.toFloat().coerceAtLeast(800f)
                    val h = canvasSize.height.toFloat().coerceAtLeast(1000f)
                    val overlay = importer.importOverlayImage(uri, w, h)
                    bitmapCache.loadOverlayBitmap(overlay.assetName)?.let { bmp ->
                        overlayBitmaps = overlayBitmaps + (overlay.assetName to bmp)
                    }
                    updateActiveOverlays({ it.copy(images = it.images + overlay) })
                    clearSelection()
                    selectedImageId = overlay.id
                    activeTool = ActiveTool.LASSO
                    snackbarHostState.showSnackbar("Image added — drag to move, resize, crop, or Embed to Background")
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Could not insert image: ${err.localizedMessage ?: "Unsupported format"}")
                }
            }
        }
    }

    fun runDriveActionWithToken(token: String, action: String) {
        scope.launch {
            driveSyncState = driveSyncState.copy(isSyncing = true, lastError = null, statusMessage = "Syncing with Google Drive...")
            runCatching {
                when (action) {
                    "restore" -> {
                        val restored = driveSyncManager.restoreLatestNotebookFromDrive(token, manifest, store)
                        bitmapCache.closeAll()
                        strokesByPage = emptyMap()
                        overlaysByPage = emptyMap()
                        undoStack = emptyList()
                        redoStack = emptyList()
                        clearSelection()
                        manifest = restored
                        "Restored notebook from Drive/Student Notes/Notebooks"
                    }
                    "sync_only" -> driveSyncManager.syncNotebookAndPdfToDrive(token, manifest, store, bitmapCache, alsoExportPdf = false, folderPathSegments = folderPathSegments, notebookTitleOverride = notebookTitle).also { onNotebookSynced() }
                    else -> driveSyncManager.syncNotebookAndPdfToDrive(token, manifest, store, bitmapCache, alsoExportPdf = true, folderPathSegments = folderPathSegments, notebookTitleOverride = notebookTitle).also { onNotebookSynced() }
                }
            }.onSuccess { msg ->
                if (action != "restore") {
                    lastDirtyMs = 0L
                }
                driveSyncState = driveSyncState.copy(
                    isConnected = true,
                    isSyncing = false,
                    lastSyncTimeText = driveSyncManager.formatLastSyncTime(),
                    statusMessage = msg,
                    lastError = null,
                )
                snackbarHostState.showSnackbar(msg)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Google Drive sync failed"
                driveSyncState = driveSyncState.copy(isSyncing = false, lastError = msg)
                snackbarHostState.showSnackbar("Drive sync failed: $msg")
            }
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val action = pendingDriveAction ?: "sync_pdf"
        pendingDriveAction = null
        if (result.resultCode == Activity.RESULT_OK) {
            driveSyncManager.extractTokenFromConsentResult(result.data)
                .onSuccess { token -> runDriveActionWithToken(token, action) }
                .onFailure { err ->
                    driveSyncState = driveSyncState.copy(
                        isSyncing = false,
                        lastError = err.localizedMessage ?: "Google Drive authorization failed",
                    )
                }
        } else {
            driveSyncState = driveSyncState.copy(isSyncing = false, statusMessage = "Google Drive sign-in canceled")
        }
    }

    fun triggerDriveAction(action: String, interactive: Boolean = true) {
        scope.launch {
            driveSyncState = driveSyncState.copy(isSyncing = true, lastError = null)
            when (val outcome = driveSyncManager.requestDriveAuthorization()) {
                is DriveSyncManager.AuthOutcome.Token -> runDriveActionWithToken(outcome.accessToken, action)
                is DriveSyncManager.AuthOutcome.NeedsConsent -> {
                    if (interactive) {
                        pendingDriveAction = action
                        driveConsentLauncher.launch(IntentSenderRequest.Builder(outcome.pendingIntent).build())
                    } else {
                        driveSyncState = driveSyncState.copy(isSyncing = false)
                    }
                }
                is DriveSyncManager.AuthOutcome.Failure -> {
                    driveSyncState = driveSyncState.copy(isSyncing = false, lastError = outcome.message)
                    if (interactive) snackbarHostState.showSnackbar(outcome.message)
                }
            }
        }
    }

    val importOnnxModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "model.onnx"
                ocrEngine.importAndValidateOnnxModel(uri, name)
                    .onSuccess { info ->
                        snackbarHostState.showSnackbar(
                            "Loaded ONNX model ${info.fileName} (${String.format("%.1f", info.sizeMb)} MB)",
                        )
                    }
                    .onFailure { err ->
                        snackbarHostState.showSnackbar("ONNX load failed: ${err.localizedMessage}")
                    }
            }
        }
    }

    val exportLocalPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    PdfExporter.exportNotebookToUri(context, manifest, store, bitmapCache, uri)
                }.onSuccess { pageCount ->
                    snackbarHostState.showSnackbar("Exported $pageCount-page laptop-readable PDF")
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("PDF export failed: ${err.localizedMessage}")
                }
            }
        }
    }

    // Debounced 5-minute background Google Drive auto-sync (M3)
    LaunchedEffect(lastDirtyMs, driveSyncState.autoSyncEnabled, driveSyncState.isConnected) {
        if (lastDirtyMs > 0L && driveSyncState.autoSyncEnabled && driveSyncState.isConnected) {
            delay(5 * 60 * 1000L)
            triggerDriveAction("sync_pdf", interactive = false)
        }
    }

    // Flush to Google Drive when leaving the app (ON_STOP) if edits are pending
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestLastDirtyMs by rememberUpdatedState(lastDirtyMs)
    val latestDriveSyncState by rememberUpdatedState(driveSyncState)
    val latestTriggerDriveSync by rememberUpdatedState({ triggerDriveAction("sync_pdf", interactive = false) })
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (
                event == Lifecycle.Event.ON_STOP &&
                latestLastDirtyMs > 0L &&
                latestDriveSyncState.autoSyncEnabled &&
                latestDriveSyncState.isConnected &&
                !latestDriveSyncState.isSyncing
            ) {
                latestTriggerDriveSync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val backupZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val count = store.exportBackupZip(uri)
                    snackbarHostState.showSnackbar("Backup saved ($count files)")
                }.onFailure { snackbarHostState.showSnackbar("Backup failed: ${it.localizedMessage}") }
            }
        }
    }

    val restoreZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val restored = store.restoreBackupZip(uri)
                    val safeIdx = restored.activePageIndex.coerceIn(0, (restored.pages.size - 1).coerceAtLeast(0))
                    manifest = restored.copy(activePageIndex = safeIdx)
                    val pid = manifest.pages[safeIdx].id
                    strokesByPage = mapOf(pid to store.loadPageStrokes(pid))
                    overlaysByPage = mapOf(pid to store.loadPageOverlays(pid))
                    undoStack = emptyList()
                    redoStack = emptyList()
                    clearSelection()
                    renderedPage = bitmapCache.renderFullPage(manifest.pages[safeIdx])
                    snackbarHostState.showSnackbar("Backup restored (${manifest.pages.size} pages)")
                }.onFailure { snackbarHostState.showSnackbar("Restore failed: ${it.localizedMessage}") }
            }
        }
    }

    // Active Jetpack Ink 1.0.0 Brush (fixed with rememberUpdatedState so Highlighter & color changes apply immediately!)
    val currentInkBrush = remember(activeTool, penSettings, highlighterSettings, manifest.darkMode) {
        if (activeTool == ActiveTool.HIGHLIGHTER) {
            Brush.createWithComposeColor(
                family = StockBrushes.highlighter(),
                color = Color(highlighterSettings.colorArgb).copy(alpha = 0.38f),
                size = highlighterSettings.thickness.coerceIn(10f, 64f),
                epsilon = 0.25f,
            )
        } else {
            val family = when {
                penSettings.lineStyle == LineStyle.DASHED -> StockBrushes.dashedLine()
                penSettings.brushKind == PenBrushKind.BALL -> StockBrushes.marker()
                else -> StockBrushes.pressurePen()
            }
            val sizeBoost = when (penSettings.brushKind) {
                PenBrushKind.CALLIGRAPHY -> 1.45f
                PenBrushKind.FOUNTAIN -> 1.20f
                PenBrushKind.BALL -> 1.0f
            }
            val adaptedColor = SmartColorInverter.adaptInkColorForTheme(penSettings.colorArgb, manifest.darkMode)
            val eps = if (penSettings.brushKind == PenBrushKind.CALLIGRAPHY) {
                CalligraphyNibRenderer.CALLIGRAPHY_EPSILON
            } else if (penSettings.stabilization > 0) {
                0.25f
            } else {
                0.1f
            }
            Brush.createWithComposeColor(
                family = family,
                color = Color(adaptedColor),
                size = (penSettings.thickness * sizeBoost).coerceIn(1f, 60f),
                epsilon = eps,
            )
        }
    }
    val latestInkBrush by rememberUpdatedState(currentInkBrush)
    val latestActiveTool by rememberUpdatedState(activeTool)
    val latestPenSettings by rememberUpdatedState(penSettings)
    val latestActivePage by rememberUpdatedState(activePage)
    val latestStrokesByPage by rememberUpdatedState(strokesByPage)
    val latestOverlaysByPage by rememberUpdatedState(overlaysByPage)
    val latestManifest by rememberUpdatedState(manifest)

    val canvasStrokeRenderer = remember { CanvasStrokeRenderer.create() }
    val identityMatrix = remember { AndroidMatrix() }

    val usedRamMb = remember(strokesToDraw.size, activePage.id, renderedPage) {
        val rt = Runtime.getRuntime()
        ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
    }

    // Orientation & device-independent logical page size + auto-fit scale:
    // Guarantees the entire page fits cleanly in Portrait, Landscape, phones, and any tablet size!
    val logicalPageWidth = remember(activePage.id, activePage.coordWidth, canvasSize.width) {
        if (activePage.coordWidth > 100f) activePage.coordWidth else canvasSize.width.toFloat().coerceAtLeast(1f)
    }
    val logicalPageHeight = remember(activePage.id, activePage.coordHeight, canvasSize.height) {
        if (activePage.coordHeight > 100f) activePage.coordHeight else canvasSize.height.toFloat().coerceAtLeast(1f)
    }
    val baseFitScale = remember(logicalPageWidth, logicalPageHeight, canvasSize) {
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            min(
                canvasSize.width.toFloat() / logicalPageWidth,
                canvasSize.height.toFloat() / logicalPageHeight,
            ).coerceIn(0.2f, 4.0f)
        } else {
            1f
        }
    }

    fun screenToPageCoords(screenOffset: Offset): Offset {
        val vw = canvasSize.width.toFloat().coerceAtLeast(1f)
        val vh = canvasSize.height.toFloat().coerceAtLeast(1f)
        val effScale = (baseFitScale * animatedScale).coerceAtLeast(0.05f)
        return Offset(
            x = (screenOffset.x - panOffset.x - vw / 2f) / effScale + logicalPageWidth / 2f,
            y = (screenOffset.y - panOffset.y - vh / 2f) / effScale + logicalPageHeight / 2f,
        )
    }

    fun handleCanvasSingleTap(tapOffset: Offset) {
        val pagePt = screenToPageCoords(tapOffset)

        // 1. Check images (in LASSO mode, even embedded background images can be tapped to select/un-embed!)
        val candidateImages = if (activeTool == ActiveTool.LASSO) {
            activePageOverlays.images
        } else {
            activePageOverlays.images.filterNot { it.isEmbeddedInBackground }
        }
        val hitImg = candidateImages.lastOrNull { img ->
            abs(pagePt.x - img.centerX) <= img.width / 2f &&
                abs(pagePt.y - img.centerY) <= img.height / 2f
        }
        if (hitImg != null) {
            clearSelection()
            selectedImageId = hitImg.id
            activeTool = ActiveTool.LASSO
            return
        }

        // 1b. Check converted Text / Math overlays
        val hitText = activePageOverlays.textItems.lastOrNull { t ->
            abs(pagePt.x - t.centerX) <= (t.boxWidth / 2f).coerceAtLeast(80f) &&
                abs(pagePt.y - t.centerY) <= (t.boxHeight / 2f).coerceAtLeast(48f)
        }
        if (hitText != null) {
            clearSelection()
            selectedTextId = hitText.id
            activeTool = ActiveTool.LASSO
            return
        }

                // 2. Check snapped shapes
        val hitShape = activePageOverlays.shapes.lastOrNull { sh ->
            StrokeEraser.hitsShape(sh, pagePt.x, pagePt.y, radiusPx = 30f) ||
                (abs(pagePt.x - sh.centerX) <= sh.width / 2f && abs(pagePt.y - sh.centerY) <= sh.height / 2f)
        }
        if (hitShape != null) {
            clearSelection()
            selectedShapeIds = setOf(hitShape.id)
            activeTool = ActiveTool.LASSO
            return
        }

        clearSelection()

        // 3. Check Android 16 PDF GotoLinks (in logical page coordinates matching pagePt)
        val pageData = renderedPage ?: return
        if (pageData.gotoLinks.isEmpty() || logicalPageWidth <= 0f || logicalPageHeight <= 0f) return
        val bmp = pageData.bitmap ?: return
        val cw = logicalPageWidth
        val ch = logicalPageHeight
        val fitScale = min(cw / bmp.width.toFloat(), ch / bmp.height.toFloat())
        val drawW = bmp.width * fitScale
        val drawH = bmp.height * fitScale
        val left = (cw - drawW) / 2f
        val top = (ch - drawH) / 2f
        if (pagePt.x < left || pagePt.x > left + drawW || pagePt.y < top || pagePt.y > top + drawH) return

        val pdfX = ((pagePt.x - left) / drawW) * pageData.pdfWidthPts
        val pdfY = ((pagePt.y - top) / drawH) * pageData.pdfHeightPts
        val hit = pageData.gotoLinks.firstOrNull { link ->
            link.boundsInPdfPoints.any { rect ->
                pdfX >= rect.left - 6f && pdfX <= rect.right + 6f &&
                    pdfY >= rect.top - 6f && pdfY <= rect.bottom + 6f
            }
        } ?: return

        val targetNotebookIndex = manifest.pages.indexOfFirst { p ->
            p.kind == PageKind.PDF_PAGE &&
                p.sourceAssetName == activePage.sourceAssetName &&
                p.sourcePageIndex == hit.targetPdfPageIndex
        }
        if (targetNotebookIndex >= 0) {
            jumpToPageIndex(targetNotebookIndex)
            scope.launch { snackbarHostState.showSnackbar("Jumped to Page ${targetNotebookIndex + 1}") }
        }
    }

    val colorScheme = if (manifest.darkMode) {
        darkColorScheme(
            background = Color(0xFF000000),
            surface = Color(0xFF141416),
            surfaceVariant = Color(0xFF222226),
            primary = Color(0xFF39FF14),
            onPrimary = Color.Black,
        )
    } else {
        lightColorScheme()
    }

    MaterialTheme(colorScheme = colorScheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (manifest.darkMode) Color.Black else Color(0xFFECEFF1)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                // PERMANENTLY PINNED TOP TOOLBAR (zIndex 10f)
                Surface(
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(10f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        IconButton(onClick = onBackToLibrary) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Library")
                        }
                        IconButton(onClick = { showPageManager = true }) {
                            Icon(Icons.Default.GridView, contentDescription = "Page Manager")
                        }

                        // 1. Pen
                        FilterChip(
                            selected = activeTool == ActiveTool.PEN,
                            onClick = {
                                if (activeTool == ActiveTool.PEN) showToolPopover = !showToolPopover
                                else {
                                    activeTool = ActiveTool.PEN
                                    showToolPopover = false
                                    clearSelection()
                                }
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(penSettings.colorArgb))
                                        .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                                )
                            },
                            label = { Text("Pen") },
                        )

                        // 2. Highlighter
                        FilterChip(
                            selected = activeTool == ActiveTool.HIGHLIGHTER,
                            onClick = {
                                if (activeTool == ActiveTool.HIGHLIGHTER) showToolPopover = !showToolPopover
                                else {
                                    activeTool = ActiveTool.HIGHLIGHTER
                                    showToolPopover = false
                                    clearSelection()
                                }
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(highlighterSettings.colorArgb)),
                                )
                            },
                            label = { Text("Highlight") },
                        )

                        // 3. Eraser (erases both handwriting AND rigid shapes)
                        FilterChip(
                            selected = activeTool == ActiveTool.ERASER,
                            onClick = {
                                activeTool = ActiveTool.ERASER
                                showToolPopover = false
                                clearSelection()
                            },
                            leadingIcon = { Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Eraser") },
                        )

                        // 4. Smooth Laser Pen (with 0s–10s vanish delay)
                        FilterChip(
                            selected = activeTool == ActiveTool.LASER,
                            onClick = {
                                if (activeTool == ActiveTool.LASER) showToolPopover = !showToolPopover
                                else {
                                    activeTool = ActiveTool.LASER
                                    showToolPopover = false
                                    clearSelection()
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Flare,
                                    contentDescription = null,
                                    tint = Color(laserSettings.colorArgb),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text("Laser") },
                        )

                        // 5. Free-Selection / Lasso Tool (move, resize, recolor, crop, embed images)
                        FilterChip(
                            selected = activeTool == ActiveTool.LASSO,
                            onClick = {
                                activeTool = ActiveTool.LASSO
                                showToolPopover = false
                            },
                            leadingIcon = { Icon(Icons.Default.Gesture, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Select") },
                        )

                        // 6. Links / Hand
                        FilterChip(
                            selected = activeTool == ActiveTool.HAND_LINK,
                            onClick = {
                                activeTool = ActiveTool.HAND_LINK
                                showToolPopover = false
                                clearSelection()
                            },
                            leadingIcon = { Icon(Icons.Default.PanTool, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Links") },
                        )

                        // Insert Image Overlay onto page
                        IconButton(onClick = { insertOverlayImageLauncher.launch(arrayOf("image/*")) }) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Insert Image on Page")
                        }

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

                        // M4 Offline FTS5 Search & Math OCR
                        IconButton(
                            onClick = {
                                searchOcrInitialTab = 0
                                showSearchOcrDialog = true
                            },
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search & OCR")
                        }

                        // M5 Offline Knowledge Graph
                        IconButton(onClick = { showKnowledgeGraph = true }) {
                            Icon(Icons.Default.Hub, contentDescription = "Knowledge Graph")
                        }

                        // Instant 1-tap Save & Sync Now to Google Drive (+ Laptop PDF)
                        IconButton(
                            onClick = { triggerDriveAction("sync_pdf", interactive = true) },
                            enabled = !driveSyncState.isSyncing,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "Sync Now to Google Drive",
                                tint = if (driveSyncState.isSyncing) Color(0xFF00E5FF) else MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        // M3 Google Drive Cloud Sync Button
                        IconButton(onClick = { showDriveSyncDialog = true }) {
                            Icon(
                                imageVector = if (driveSyncState.isConnected) Icons.Default.CloudDone else Icons.Default.CloudQueue,
                                contentDescription = "Google Drive Sync",
                                tint = if (driveSyncState.isConnected) Color(0xFF39FF14) else MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        // Dark / Light Theme Toggle (Sun / Moon)
                        IconButton(
                            onClick = {
                                val next = manifest.copy(darkMode = !manifest.darkMode)
                                manifest = next
                                persistState(next)
                            },
                        ) {
                            Icon(
                                imageVector = if (manifest.darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = "Toggle Dark/Light Mode",
                            )
                        }

                        OutlinedButton(
                            onClick = { jumpToPageIndex(manifest.activePageIndex - 1) },
                            enabled = manifest.activePageIndex > 0,
                        ) { Text("Prev") }

                        OutlinedButton(
                            onClick = { jumpToPageIndex(manifest.activePageIndex + 1) },
                            enabled = manifest.activePageIndex < manifest.pages.size - 1,
                        ) { Text("Next") }

                        // 1-Tap '+' Add New Page using this notebook's Default Page Template
                        IconButton(
                            onClick = {
                                val newPage = PageTemplateCatalog.createPageForTemplate(manifest.defaultTemplateId)
                                insertPagesAtPlacement(listOf(newPage))
                            },
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Page (Default Template)")
                        }

                        // Overflow Menu
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More options")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Default Page Template") },
                                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showDefaultTemplateDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Import PDF") },
                                    leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        importPdfLauncher.launch(arrayOf("application/pdf"))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Import Images as Pages") },
                                    leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        importImagesAsPagesLauncher.launch(arrayOf("image/*"))
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (manifest.invertPdfInDarkMode) "PDF Dark Inversion: ON" else "PDF Dark Inversion: OFF",
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val nextVal = !manifest.invertPdfInDarkMode
                                        val next = manifest.copy(invertPdfInDarkMode = nextVal)
                                        manifest = next
                                        persistState(next)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                if (nextVal) "PDF & Page Image Dark Inversion: ON" else "PDF & Page Image Dark Inversion: OFF",
                                            )
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (stylusOnlyMode) "Palm Rejection: ON" else "Palm Rejection: OFF") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onStylusOnlyToggle(!stylusOnlyMode)
                                    },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Offline Knowledge Graph (M5)") },
                                    leadingIcon = { Icon(Icons.Default.Hub, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showKnowledgeGraph = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("OCR & Math-to-LaTeX (M4)") },
                                    leadingIcon = { Icon(Icons.Default.Functions, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        searchOcrInitialTab = 1
                                        showSearchOcrDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Google Drive Sync") },
                                    leadingIcon = { Icon(Icons.Default.CloudDone, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showDriveSyncDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Export Laptop PDF") },
                                    leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val safeName = manifest.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "Noteflow" }
                                        exportLocalPdfLauncher.launch("${safeName}.pdf")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Backup Notebook (.zip)") },
                                    leadingIcon = { Icon(Icons.Default.Backup, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        backupZipLauncher.launch("Noteflow_Backup.zip")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Restore Backup (.zip)") },
                                    leadingIcon = { Icon(Icons.Default.Restore, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        restoreZipLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                                    },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("M5 | API ${Build.VERSION.SDK_INT} | Links: ${renderedPage?.gotoLinks?.size ?: 0} | ${usedRamMb}MB") },
                                    enabled = false,
                                    onClick = {},
                                )
                            }
                        }
                    }
                }

                // CLIPPED MAIN CANVAS AREA
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .zIndex(0f)
                        .onGloballyPositioned { coords -> onCanvasTopYChanged(coords.positionInWindow().y) }
                        .onSizeChanged { newSz -> if (canvasSize != IntSize.Zero && (canvasSize.width > canvasSize.height) != (newSz.width > newSz.height)) { panOffset = Offset.Zero }; canvasSize = newSz }
                        .background(if (manifest.darkMode) Color(0xFF000000) else Color(0xFFCFD8DC))
                        // UNIFIED FINGER GESTURE LAYER (PointerEventPass.Initial):
                        // - Stylus passes untouched to Ink / Eraser / Laser / Lasso
                        // - Double-tap cycles top-bar tools (Pen -> Highlight -> Eraser -> Laser -> Select -> Links)
                        // - 2-finger pinch zooms & pans in ALL tools when unlocked
                        // - 1-finger drag scrolls pages at 100%, or pans freely 2D when zoomed > 100%
                        .pointerInput(
                            isFrameLocked,
                            stylusOnlyMode,
                            activeTool,
                            manifest.activePageIndex,
                            manifest.pages.size,
                            canvasSize,
                        ) {
                            awaitPointerEventScope {
                                var fingerDownPos: Offset? = null
                                var fingerTotalDrag = Offset.Zero
                                var pageScrollConsumedInGesture = false
                                var wasMultiTouch = false
                                var lastTapMs = 0L
                                var lastTapPos = Offset.Zero

                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val changes = event.changes
                                    if (changes.isEmpty()) continue

                                    val hasStylus = changes.any {
                                        it.type == PointerType.Stylus || it.type == PointerType.Eraser
                                    }
                                    if (hasStylus) continue

                                    // In LASSO mode, let single-finger touches reach selection handles & lasso drag
                                    val isLassoSingleTouch = activeTool == ActiveTool.LASSO && changes.size == 1
                                    if (isLassoSingleTouch) continue

                                    val shouldInterceptTouch = stylusOnlyMode ||
                                        activeTool == ActiveTool.HAND_LINK ||
                                        changes.size >= 2
                                    if (!shouldInterceptTouch) continue

                                    val pressedCount = changes.count { it.pressed }

                                    if (pressedCount >= 2) {
                                        wasMultiTouch = true
                                        if (!isFrameLocked) {
                                            val zoom = event.calculateZoom()
                                            val pan = event.calculatePan()
                                            if (zoom != 1f || pan != Offset.Zero) {
                                                val nextScale = (targetScale * zoom).coerceIn(1f, 4f)
                                                targetScale = nextScale
                                                panOffset = clampPan(panOffset + pan, nextScale)
                                            }
                                        }
                                        changes.forEach { it.consume() }
                                    } else if (pressedCount == 1) {
                                        val c = changes.first()
                                        if (!c.previousPressed && c.pressed) {
                                            fingerDownPos = c.position
                                            fingerTotalDrag = Offset.Zero
                                            pageScrollConsumedInGesture = false
                                            wasMultiTouch = false
                                        } else if (c.previousPressed && c.pressed && !wasMultiTouch) {
                                            val delta = c.position - c.previousPosition
                                            fingerTotalDrag += delta
                                            if (!isFrameLocked) {
                                                if (targetScale > 1.05f) {
                                                    panOffset = clampPan(panOffset + delta, targetScale)
                                                } else if (!pageScrollConsumedInGesture) {
                                                    if (fingerTotalDrag.y <= -110f && manifest.activePageIndex < manifest.pages.size - 1) {
                                                        pageScrollConsumedInGesture = true
                                                        jumpToPageIndex(manifest.activePageIndex + 1)
                                                    } else if (fingerTotalDrag.y >= 110f && manifest.activePageIndex > 0) {
                                                        pageScrollConsumedInGesture = true
                                                        jumpToPageIndex(manifest.activePageIndex - 1)
                                                    }
                                                }
                                            }
                                        }
                                        c.consume()
                                    } else {
                                        val start = fingerDownPos
                                        if (start != null && !wasMultiTouch && hypot(fingerTotalDrag.x, fingerTotalDrag.y) < 18f) {
                                            val now = SystemClock.uptimeMillis()
                                            val isDoubleTap = (now - lastTapMs) <= 320L &&
                                                hypot(start.x - lastTapPos.x, start.y - lastTapPos.y) <= 56f
                                            if (isDoubleTap) {
                                                lastTapMs = 0L
                                                cycleToNextTool()
                                            } else {
                                                lastTapMs = now
                                                lastTapPos = start
                                                handleCanvasSingleTap(start)
                                            }
                                        }
                                        fingerDownPos = null
                                        fingerTotalDrag = Offset.Zero
                                        pageScrollConsumedInGesture = false
                                        wasMultiTouch = false
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val animatedRotation by animateFloatAsState(
                        targetValue = activePage.rotationDegrees.toFloat(),
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "canvasRot",
                    )

                    // Zoomed + Panned + Rotated Page Surface (fits full page across Portrait/Landscape & all screens)
                    val pageWdp = with(density) { logicalPageWidth.toDp() }
                    val pageHdp = with(density) { logicalPageHeight.toDp() }
                    val effectiveScale = baseFitScale * animatedScale
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .requiredSize(width = pageWdp, height = pageHdp)
                            .graphicsLayer {
                                scaleX = effectiveScale
                                scaleY = effectiveScale
                                translationX = panOffset.x
                                translationY = panOffset.y
                                rotationZ = animatedRotation
                            },
                    ) {
                        // Layer 0: Page Background (PDF / Image Page / True Black or White Ruled Paper)
                        val bmp = renderedPage?.bitmap
                        if (bmp != null && !bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Page ${manifest.activePageIndex + 1}",
                                contentScale = ContentScale.Fit,
                                colorFilter = if (manifest.darkMode && manifest.invertPdfInDarkMode) {
                                    SmartColorInverter.pdfDarkColorFilter
                                } else {
                                    null
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (manifest.darkMode) Color(0xFF000000) else Color.White),
                            ) {
                                val lineColor = if (manifest.darkMode) Color(0xFF1F242B) else Color(0xFFE3F2FD)
                                val spacing = 56f
                                var y = spacing
                                while (y < size.height) {
                                    drawLine(
                                        color = lineColor,
                                        start = Offset(0f, y),
                                        end = Offset(size.width, y),
                                        strokeWidth = 2f,
                                    )
                                    y += spacing
                                }
                            }
                        }

                        // Layer 0.5: Embedded Background Images (under ink, immune to ink Undo)
                        activePageOverlays.images
                            .filter { it.isEmbeddedInBackground }
                            .forEach { img ->
                                val isSel = selectedImageId == img.id
                                overlayBitmaps[img.assetName]?.takeIf { !it.isRecycled }?.let { ovBmp ->
                                    val leftPx = (img.centerX - img.width / 2f).roundToInt()
                                    val topPx = (img.centerY - img.height / 2f).roundToInt()
                                    val wDp = with(density) { img.width.toDp() }
                                    val hDp = with(density) { img.height.toDp() }
                                    Image(
                                        bitmap = ovBmp.asImageBitmap(),
                                        contentDescription = "Embedded background image",
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier
                                            .offset { IntOffset(leftPx, topPx) }
                                            .size(width = wDp, height = hDp)
                                            .border(
                                                width = if (isSel) 2.5.dp else 0.dp,
                                                color = if (isSel) Color(0xFFFFEA00) else Color.Transparent,
                                            )
                                            .graphicsLayer { rotationZ = img.rotationDegrees },
                                    )
                                }
                            }

                        // Layer 1: Dry finalized Jetpack Ink strokes + Vector Shapes + Smooth Laser + Lasso Path
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val nativeCanvas = drawContext.canvas.nativeCanvas
                            val (highlighterStrokes, inkStrokes) = strokesToDraw.partition {
                                HighlighterLayerRenderer.isHighlighterStroke(it)
                            }
                            if (highlighterStrokes.isNotEmpty()) {
                                HighlighterLayerRenderer.drawHighlighterGroup(
                                    canvas = nativeCanvas,
                                    highlighterStrokes = highlighterStrokes,
                                    darkMode = manifest.darkMode,
                                )
                            }
                            inkStrokes.forEach { stroke ->
                                nativeCanvas.withSave {
                                    if (CalligraphyNibRenderer.isCalligraphyStroke(stroke)) {
                                        CalligraphyNibRenderer.draw(this, stroke)
                                    } else {
                                        canvasStrokeRenderer.draw(
                                            canvas = this,
                                            stroke = stroke,
                                            strokeToScreenTransform = identityMatrix,
                                        )
                                    }
                                }
                            }

                            // Live 144Hz Goodnotes-Style Calligraphy Wet Ink + MotionEventPredictor tip
                            if (liveCalligraphyVersion >= 0 && liveCalligraphyBuffer.isNotEmpty()) {
                                val calColor = SmartColorInverter.adaptInkColorForTheme(penSettings.colorArgb, manifest.darkMode)
                                nativeCanvas.withSave {
                                    CalligraphyNibRenderer.drawLivePoints(
                                        canvas = this,
                                        points = liveCalligraphyBuffer,
                                        argbColor = calColor,
                                        brushSize = (penSettings.thickness * 1.45f).coerceIn(1f, 60f),
                                        nibAngleDeg = penSettings.nibAngleDeg,
                                        tipFlatness = penSettings.tipFlatness,
                                        tipSharpness = penSettings.tipSharpness,
                                        predictedPoints = liveCalligraphyPredicted,
                                    )
                                }
                            }

                            // Vector Shapes
                            activePageOverlays.shapes.forEach { shape ->
                                val adaptedColor = Color(
                                    SmartColorInverter.adaptInkColorForTheme(shape.colorIntArgb, manifest.darkMode),
                                )
                                val strokeStyle = ComposeStroke(
                                    width = shape.strokeWidth,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                    pathEffect = if (shape.isDashed) PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f) else null,
                                )
                                withTransform({
                                    rotate(degrees = shape.rotationDegrees, pivot = Offset(shape.centerX, shape.centerY))
                                }) {
                                    val left = shape.centerX - shape.width / 2f
                                    val top = shape.centerY - shape.height / 2f
                                    when (shape.kind) {
                                        ShapeKind.LINE -> drawLine(
                                            color = adaptedColor,
                                            start = Offset(shape.centerX - shape.lineDx, shape.centerY - shape.lineDy),
                                            end = Offset(shape.centerX + shape.lineDx, shape.centerY + shape.lineDy),
                                            strokeWidth = shape.strokeWidth,
                                            cap = StrokeCap.Round,
                                            pathEffect = if (shape.isDashed) PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f) else null,
                                        )
                                        ShapeKind.RECTANGLE -> drawRect(
                                            color = adaptedColor,
                                            topLeft = Offset(left, top),
                                            size = Size(shape.width, shape.height),
                                            style = strokeStyle,
                                        )
                                        ShapeKind.ELLIPSE -> drawOval(
                                            color = adaptedColor,
                                            topLeft = Offset(left, top),
                                            size = Size(shape.width, shape.height),
                                            style = strokeStyle,
                                        )
                                        ShapeKind.TRIANGLE -> {
                                            val path = Path().apply {
                                                moveTo(shape.centerX, top)
                                                lineTo(left + shape.width, top + shape.height)
                                                lineTo(left, top + shape.height)
                                                close()
                                            }
                                            drawPath(path = path, color = adaptedColor, style = strokeStyle)
                                        }
                                    }
                                }
                            }

                            // Converted Text & Math Overlays (20 Offline Fonts)
                            activePageOverlays.textItems.forEach { textItem ->
                                val adaptedArgb = SmartColorInverter.adaptInkColorForTheme(
                                    textItem.colorIntArgb,
                                    manifest.darkMode,
                                )
                                FontCatalog.drawTextOverlay(
                                    canvas = drawContext.canvas.nativeCanvas,
                                    item = textItem,
                                    colorArgb = adaptedArgb,
                                    isSelected = selectedTextId == textItem.id,
                                )
                            }

                            // NoteWise-Style Solid Continuous Glowing Laser Beam (single unbroken path per stroke)
                            if (laserPoints.isNotEmpty()) {
                                val grouped = laserPoints.groupBy { it.strokeId }
                                grouped.values.forEach { pts ->
                                    if (pts.isEmpty()) return@forEach
                                    val tail = pts.last()
                                    val alpha = when {
                                        isLaserPenDown || tail.fadeStartMs == Long.MAX_VALUE -> 1f
                                        laserNowMs <= tail.fadeStartMs -> 1f
                                        else -> (1f - (laserNowMs - tail.fadeStartMs) / 600f).coerceIn(0f, 1f)
                                    }
                                    if (alpha <= 0.01f) return@forEach
                                    val baseColor = Color(tail.colorArgb)
                                    val strokeW = tail.width.coerceAtLeast(4f)

                                    if (pts.size == 1) {
                                        val pt = Offset(pts[0].x, pts[0].y)
                                        drawCircle(color = baseColor.copy(alpha = alpha * 0.28f), radius = strokeW * 1.45f, center = pt)
                                        drawCircle(color = baseColor.copy(alpha = alpha * 0.85f), radius = strokeW * 0.72f, center = pt)
                                        drawCircle(color = Color.White.copy(alpha = alpha * 0.96f), radius = strokeW * 0.34f, center = pt)
                                    } else {
                                        val beamPath = Path().apply {
                                            moveTo(pts[0].x, pts[0].y)
                                            for (i in 1 until pts.size) {
                                                val prev = pts[i - 1]
                                                val curr = pts[i]
                                                val midX = (prev.x + curr.x) * 0.5f
                                                val midY = (prev.y + curr.y) * 0.5f
                                                quadraticTo(prev.x, prev.y, midX, midY)
                                            }
                                            lineTo(tail.x, tail.y)
                                        }
                                        drawPath(
                                            path = beamPath,
                                            color = baseColor.copy(alpha = alpha * 0.26f),
                                            style = ComposeStroke(width = strokeW * 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                        )
                                        drawPath(
                                            path = beamPath,
                                            color = baseColor.copy(alpha = alpha * 0.86f),
                                            style = ComposeStroke(width = strokeW * 1.35f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                        )
                                        drawPath(
                                            path = beamPath,
                                            color = Color.White.copy(alpha = alpha * 0.95f),
                                            style = ComposeStroke(width = strokeW * 0.52f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                        )
                                        if (isLaserPenDown && tail.strokeId == currentLaserStrokeId) {
                                            val tip = Offset(tail.x, tail.y)
                                            drawCircle(color = baseColor.copy(alpha = 0.35f), radius = strokeW * 1.6f, center = tip)
                                            drawCircle(color = Color.White.copy(alpha = 0.98f), radius = strokeW * 0.55f, center = tip)
                                        }
                                    }
                                }
                            }

                            // Active Lasso freehand loop preview
                            if (lassoPolygon.size >= 2) {
                                val lassoPath = Path().apply {
                                    moveTo(lassoPolygon.first().x, lassoPolygon.first().y)
                                    for (i in 1 until lassoPolygon.size) {
                                        lineTo(lassoPolygon[i].x, lassoPolygon[i].y)
                                    }
                                }
                                drawPath(
                                    path = lassoPath,
                                    color = Color(0xFF00E5FF),
                                    style = ComposeStroke(
                                        width = 3.5f,
                                        cap = StrokeCap.Round,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                                    ),
                                )
                            }

                            eraserCursor?.let { pos ->
                                drawCircle(color = Color(0x66EF5350), radius = 28f, center = pos)
                            }
                        }

                        // Layer 1.5: Floating Image Overlays
                        activePageOverlays.images
                            .filterNot { it.isEmbeddedInBackground }
                            .forEach { img ->
                                val isSelected = selectedImageId == img.id
                                overlayBitmaps[img.assetName]?.takeIf { !it.isRecycled }?.let { ovBmp ->
                                    val leftPx = (img.centerX - img.width / 2f).roundToInt()
                                    val topPx = (img.centerY - img.height / 2f).roundToInt()
                                    val wDp = with(density) { img.width.toDp() }
                                    val hDp = with(density) { img.height.toDp() }

                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(leftPx, topPx) }
                                            .size(width = wDp, height = hDp)
                                            .border(
                                                width = if (isSelected) 2.5.dp else 0.dp,
                                                color = if (isSelected) Color(0xFF39FF14) else Color.Transparent,
                                            )
                                            .zIndex(if (isSelected) 5f else 1f),
                                    ) {
                                        Image(
                                            bitmap = ovBmp.asImageBitmap(),
                                            contentDescription = "Page image",
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }

                        // Layer 2: Active Input Surface (Ink / Eraser / Laser / Lasso+Selection Handles)
                        when (activeTool) {
                            ActiveTool.PEN, ActiveTool.HIGHLIGHTER -> {
                                val isLiveCalligraphy = activeTool == ActiveTool.PEN &&
                                    penSettings.brushKind == PenBrushKind.CALLIGRAPHY &&
                                    penSettings.lineStyle == LineStyle.SOLID

                                if (isLiveCalligraphy) {
                                    // Live 144Hz Goodnotes-Style Calligraphy Surface:
                                    // - Reads full MotionEvent.historySize coalesced sub-frame samples
                                    // - Applies speed-adaptive One Euro Filter in real time
                                    // - Renders MotionEventPredictor look-ahead tip to hide display latency
                                    // - Drops ACTION_CANCEL / FLAG_CANCELED palm events cleanly
                                    var activeCalPointerId by remember { mutableIntStateOf(-1) }
                                    var calStrokeStartMs by remember { mutableLongStateOf(0L) }
                                    var liveOneEuro by remember { mutableStateOf<OneEuroFilter2D?>(null) }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInteropFilter { ev ->
                                                val action = ev.actionMasked

                                                // Immediately discard stroke on palm cancel / FLAG_CANCELED
                                                if (MotoPalmRejectionGuard.isPalmCanceled(ev)) {
                                                    if (activeCalPointerId != -1) {
                                                        activeCalPointerId = -1
                                                        liveCalligraphyBuffer.clear()
                                                        liveCalligraphyPredicted.clear()
                                                        liveCalligraphyVersion++
                                                    }
                                                    return@pointerInteropFilter false
                                                }

                                                val penNow = latestPenSettings

                                                when (action) {
                                                    MotionEvent.ACTION_DOWN -> {
                                                        val toolType = ev.getToolType(0)
                                                        if (stylusOnlyMode &&
                                                            toolType != MotionEvent.TOOL_TYPE_STYLUS &&
                                                            toolType != MotionEvent.TOOL_TYPE_ERASER
                                                        ) {
                                                            return@pointerInteropFilter false
                                                        }
                                                        if (ev.getTouchMajor(0) > MotoPenProConfig.PALM_TOUCH_MAJOR_PX &&
                                                            toolType != MotionEvent.TOOL_TYPE_STYLUS
                                                        ) {
                                                            return@pointerInteropFilter false
                                                        }
                                                        activeCalPointerId = ev.getPointerId(0)
                                                        calStrokeStartMs = ev.eventTime
                                                        val filter = if (penNow.stabilization > 0) {
                                                            OneEuroFilter2D.forStabilization(penNow.stabilization)
                                                        } else null
                                                        liveOneEuro = filter
                                                        val x0 = ev.x
                                                        val y0 = ev.y
                                                        filter?.filter(x0, y0, 0L)
                                                        val p0 = MotoPenProConfig.calibratePressure(ev.pressure, penNow.pressureSensitivity)
                                                        liveCalligraphyBuffer.clear()
                                                        liveCalligraphyPredicted.clear()
                                                        liveCalligraphyBuffer.add(
                                                            LiveCalPoint(
                                                                x = x0,
                                                                y = y0,
                                                                pressure = p0,
                                                                elapsedMs = 0L,
                                                                tilt = ev.getAxisValue(MotionEvent.AXIS_TILT, 0),
                                                            ),
                                                        )
                                                        motionPredictor.record(ev)
                                                        liveCalligraphyVersion++
                                                        true
                                                    }

                                                    MotionEvent.ACTION_MOVE -> {
                                                        val pIdx = if (activeCalPointerId != -1) ev.findPointerIndex(activeCalPointerId) else -1
                                                        if (pIdx < 0) return@pointerInteropFilter false

                                                        val filter = liveOneEuro
                                                        // 1. Drain all sub-frame coalesced historical samples (zero polygonal edges!)
                                                        val histCount = ev.historySize
                                                        for (h in 0 until histCount) {
                                                            val hx = ev.getHistoricalX(pIdx, h)
                                                            val hy = ev.getHistoricalY(pIdx, h)
                                                            val ht = (ev.getHistoricalEventTime(h) - calStrokeStartMs).coerceAtLeast(1L)
                                                            val hp = MotoPenProConfig.calibratePressure(
                                                                ev.getHistoricalPressure(pIdx, h),
                                                                penNow.pressureSensitivity,
                                                            )
                                                            val fx: Float
                                                            val fy: Float
                                                            if (filter != null) {
                                                                filter.filter(hx, hy, ht)
                                                                fx = filter.lastX
                                                                fy = filter.lastY
                                                            } else {
                                                                fx = hx
                                                                fy = hy
                                                            }
                                                            liveCalligraphyBuffer.add(
                                                                LiveCalPoint(
                                                                    x = fx,
                                                                    y = fy,
                                                                    pressure = hp,
                                                                    elapsedMs = ht,
                                                                    tilt = ev.getHistoricalAxisValue(MotionEvent.AXIS_TILT, pIdx, h),
                                                                ),
                                                            )
                                                        }

                                                        // 2. Append current sample
                                                        val curT = (ev.eventTime - calStrokeStartMs).coerceAtLeast(1L)
                                                        val curP = MotoPenProConfig.calibratePressure(
                                                            ev.getPressure(pIdx),
                                                            penNow.pressureSensitivity,
                                                        )
                                                        val curX: Float
                                                        val curY: Float
                                                        if (filter != null) {
                                                            filter.filter(ev.getX(pIdx), ev.getY(pIdx), curT)
                                                            curX = filter.lastX
                                                            curY = filter.lastY
                                                        } else {
                                                            curX = ev.getX(pIdx)
                                                            curY = ev.getY(pIdx)
                                                        }
                                                        liveCalligraphyBuffer.add(
                                                            LiveCalPoint(
                                                                x = curX,
                                                                y = curY,
                                                                pressure = curP,
                                                                elapsedMs = curT,
                                                                tilt = ev.getAxisValue(MotionEvent.AXIS_TILT, pIdx),
                                                            ),
                                                        )

                                                        // 3. Record & render 144Hz MotionEventPredictor look-ahead tip
                                                        motionPredictor.record(ev)
                                                        liveCalligraphyPredicted.clear()
                                                        val predicted = motionPredictor.predict()
                                                        if (predicted != null) {
                                                            try {
                                                                val predIdx = predicted.findPointerIndex(activeCalPointerId)
                                                                if (predIdx >= 0) {
                                                                    for (ph in 0 until predicted.historySize) {
                                                                        liveCalligraphyPredicted.add(
                                                                            LiveCalPoint(
                                                                                x = predicted.getHistoricalX(predIdx, ph),
                                                                                y = predicted.getHistoricalY(predIdx, ph),
                                                                                pressure = curP,
                                                                                elapsedMs = (predicted.getHistoricalEventTime(ph) - calStrokeStartMs).coerceAtLeast(curT + 1L),
                                                                            ),
                                                                        )
                                                                    }
                                                                    liveCalligraphyPredicted.add(
                                                                        LiveCalPoint(
                                                                            x = predicted.getX(predIdx),
                                                                            y = predicted.getY(predIdx),
                                                                            pressure = curP,
                                                                            elapsedMs = (predicted.eventTime - calStrokeStartMs).coerceAtLeast(curT + 2L),
                                                                        ),
                                                                    )
                                                                }
                                                            } finally {
                                                                predicted.recycle()
                                                            }
                                                        }

                                                        liveCalligraphyVersion++
                                                        true
                                                    }

                                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                                                        val liftedId = ev.getPointerId(ev.actionIndex)
                                                        if (activeCalPointerId == -1 || (action == MotionEvent.ACTION_POINTER_UP && liftedId != activeCalPointerId)) {
                                                            return@pointerInteropFilter false
                                                        }
                                                        val pIdx = ev.findPointerIndex(activeCalPointerId)
                                                        if (pIdx >= 0) {
                                                            val endT = (ev.eventTime - calStrokeStartMs).coerceAtLeast(1L)
                                                            liveCalligraphyBuffer.add(
                                                                LiveCalPoint(
                                                                    x = ev.getX(pIdx),
                                                                    y = ev.getY(pIdx),
                                                                    pressure = MotoPenProConfig.calibratePressure(ev.getPressure(pIdx), penNow.pressureSensitivity),
                                                                    elapsedMs = endT,
                                                                ),
                                                            )
                                                        }
                                                        motionPredictor.record(ev)
                                                        val captured = ArrayList(liveCalligraphyBuffer)
                                                        activeCalPointerId = -1
                                                        liveOneEuro = null
                                                        liveCalligraphyBuffer.clear()
                                                        liveCalligraphyPredicted.clear()
                                                        liveCalligraphyVersion++

                                                        val builtStroke = CalligraphyNibRenderer.buildInkStroke(
                                                            points = captured,
                                                            brush = latestInkBrush,
                                                            nibAngleDeg = penNow.nibAngleDeg,
                                                            tipFlatness = penNow.tipFlatness,
                                                        )
                                                        if (builtStroke != null) {
                                                            val pageNow = latestActivePage
                                                            val currentStrokes = latestStrokesByPage[pageNow.id].orEmpty()
                                                            val currentOverlays = latestOverlaysByPage[pageNow.id] ?: PageOverlayData()

                                                            // 1. Scribble-to-Erase
                                                            if (penNow.scribbleToErase) {
                                                                val scribbleRect = ScribbleDetector.detectScribbleRect(builtStroke)
                                                                if (scribbleRect != null) {
                                                                    val remStrokes = currentStrokes.filterNot { StrokeEraser.strokesIntersectRect(it, scribbleRect) }
                                                                    val remShapes = currentOverlays.shapes.filterNot { StrokeEraser.shapeIntersectsRect(it, scribbleRect) }
                                                                    if (remStrokes.size != currentStrokes.size || remShapes.size != currentOverlays.shapes.size) {
                                                                        pushUndoSnapshot()
                                                                        strokesByPage = strokesByPage + (pageNow.id to remStrokes)
                                                                        val nextOv = currentOverlays.copy(shapes = remShapes)
                                                                        overlaysByPage = overlaysByPage + (pageNow.id to nextOv)
                                                                        persistState(latestManifest, pageNow.id, strokes = remStrokes, overlays = nextOv)
                                                                        return@pointerInteropFilter true
                                                                    }
                                                                }
                                                            }

                                                            // 1b. Circle-to-Lasso selection from Pen mode
                                                            if (penNow.circleToLasso) {
                                                                val loop = LassoEngine.detectCircleLassoPolygon(builtStroke)
                                                                if (loop != null) {
                                                                    val hitStrokes = currentStrokes.indices.filter { idx ->
                                                                        LassoEngine.isStrokeSelectedByPolygon(currentStrokes[idx], loop)
                                                                    }.toSet()
                                                                    val hitShapes = currentOverlays.shapes.filter { sh ->
                                                                        LassoEngine.isPointInPolygon(Offset(sh.centerX, sh.centerY), loop)
                                                                    }.map { it.id }.toSet()
                                                                    if (hitStrokes.isNotEmpty() || hitShapes.isNotEmpty()) {
                                                                        selectedImageId = null
                                                                        selectedTextId = null
                                                                        selectedStrokeIndices = hitStrokes
                                                                        selectedShapeIds = hitShapes
                                                                        activeTool = ActiveTool.LASSO
                                                                        return@pointerInteropFilter true
                                                                    }
                                                                }
                                                            }

                                                            // 2. Hold-to-Draw Shape Snapping
                                                            if (penNow.holdToDrawShape) {
                                                                val snapped = ShapeRecognizer.tryRecognizeShape(builtStroke, isDashed = false)
                                                                if (snapped != null) {
                                                                    updateActiveOverlays({ it.copy(shapes = it.shapes + snapped) })
                                                                    return@pointerInteropFilter true
                                                                }
                                                            }

                                                            // 3. Commit already One-Euro-smoothed Goodnotes calligraphy stroke
                                                            pushUndoSnapshot()
                                                            val updated = currentStrokes + builtStroke
                                                            strokesByPage = strokesByPage + (pageNow.id to updated)
                                                            persistState(latestManifest, pageNow.id, strokes = updated)
                                                        }
                                                        true
                                                    }

                                                    else -> activeCalPointerId != -1
                                                }
                                            },
                                    )
                                } else {
                                // Key on activeTool + brushKind so Pen <-> Highlighter & Ball <-> Fountain reset cleanly!
                                key(activeTool, penSettings.brushKind) {
                                    InProgressStrokes(
                                        defaultBrush = latestInkBrush,
                                        nextBrush = { latestInkBrush },
                                        onStrokesFinished = { newStrokes ->
                                            if (newStrokes.isEmpty()) return@InProgressStrokes
                                            val toolNow = latestActiveTool
                                            val penNow = latestPenSettings
                                            val pageNow = latestActivePage
                                            val currentStrokes = latestStrokesByPage[pageNow.id].orEmpty()
                                            val currentOverlays = latestOverlaysByPage[pageNow.id] ?: PageOverlayData()
                                            val isPen = toolNow == ActiveTool.PEN

                                            // 1. Strict handwriting-safe Scribble-to-Erase (erases BOTH strokes AND rigid shapes!)
                                            if (isPen && penNow.scribbleToErase && newStrokes.size == 1) {
                                                val scribbleRect = ScribbleDetector.detectScribbleRect(newStrokes.first())
                                                if (scribbleRect != null) {
                                                    val remainingStrokes = currentStrokes.filterNot {
                                                        StrokeEraser.strokesIntersectRect(it, scribbleRect)
                                                    }
                                                    val remainingShapes = currentOverlays.shapes.filterNot {
                                                        StrokeEraser.shapeIntersectsRect(it, scribbleRect)
                                                    }
                                                    if (remainingStrokes.size != currentStrokes.size ||
                                                        remainingShapes.size != currentOverlays.shapes.size
                                                    ) {
                                                        pushUndoSnapshot()
                                                        strokesByPage = strokesByPage + (pageNow.id to remainingStrokes)
                                                        val nextOv = currentOverlays.copy(shapes = remainingShapes)
                                                        overlaysByPage = overlaysByPage + (pageNow.id to nextOv)
                                                        persistState(latestManifest, pageNow.id, strokes = remainingStrokes, overlays = nextOv)
                                                        return@InProgressStrokes
                                                    }
                                                }
                                            }

                                            // 1b. Circle-to-Lasso selection from Pen mode
                                            if (isPen && penNow.circleToLasso && newStrokes.size == 1) {
                                                val loop = LassoEngine.detectCircleLassoPolygon(newStrokes.first())
                                                if (loop != null) {
                                                    val hitStrokes = currentStrokes.indices.filter { idx ->
                                                        LassoEngine.isStrokeSelectedByPolygon(currentStrokes[idx], loop)
                                                    }.toSet()
                                                    val hitShapes = currentOverlays.shapes.filter { sh ->
                                                        LassoEngine.isPointInPolygon(Offset(sh.centerX, sh.centerY), loop)
                                                    }.map { it.id }.toSet()
                                                    if (hitStrokes.isNotEmpty() || hitShapes.isNotEmpty()) {
                                                        selectedImageId = null
                                                        selectedTextId = null
                                                        selectedStrokeIndices = hitStrokes
                                                        selectedShapeIds = hitShapes
                                                        activeTool = ActiveTool.LASSO
                                                        return@InProgressStrokes
                                                    }
                                                }
                                            }

                                            // 2. Upgraded Hold-to-Draw Shape Snapping
                                            if (isPen && penNow.holdToDrawShape && newStrokes.size == 1) {
                                                val snapped = ShapeRecognizer.tryRecognizeShape(
                                                    stroke = newStrokes.first(),
                                                    isDashed = penNow.lineStyle == LineStyle.DASHED,
                                                )
                                                if (snapped != null) {
                                                    updateActiveOverlays({ it.copy(shapes = it.shapes + snapped) })
                                                    return@InProgressStrokes
                                                }
                                            }

                                            // 3. Apply Notewise-style Pen Dynamics (Fountain / Ball / Calligraphy) + Stabilization
                                            val processed = if (isPen) {
                                                newStrokes.map { raw ->
                                                    val dyn = StrokeStabilizer.applyPenDynamics(raw, penNow)
                                                    if (penNow.stabilization > 0) {
                                                        StrokeStabilizer.smoothIfNeeded(dyn, penNow.stabilization)
                                                    } else dyn
                                                }
                                            } else {
                                                newStrokes
                                            }
                                            pushUndoSnapshot()
                                            pendingStrokes = pendingStrokes + processed
                                            val updated = currentStrokes + processed
                                            strokesByPage = strokesByPage + (pageNow.id to updated)
                                            persistState(latestManifest, pageNow.id, strokes = updated)
                                        },
                                    )
                                }
                                }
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
                                                        val pid = activePage.id
                                                        persistState(
                                                            manifest,
                                                            pid,
                                                            strokes = strokesByPage[pid].orEmpty(),
                                                            overlays = overlaysByPage[pid] ?: PageOverlayData(),
                                                        )
                                                    }
                                                },
                                                onDragCancel = {
                                                    eraserCursor = null
                                                    if (erasedInGesture) {
                                                        val pid = activePage.id
                                                        persistState(
                                                            manifest,
                                                            pid,
                                                            strokes = strokesByPage[pid].orEmpty(),
                                                            overlays = overlaysByPage[pid] ?: PageOverlayData(),
                                                        )
                                                    }
                                                },
                                                onDrag = { change, _ ->
                                                    val pos = change.position
                                                    eraserCursor = pos
                                                    val pid = activePage.id
                                                    val curStrokes = strokesByPage[pid].orEmpty()
                                                    val remStrokes = curStrokes.filterNot { StrokeEraser.hitsStroke(it, pos.x, pos.y) }
                                                    val curOverlays = overlaysByPage[pid] ?: PageOverlayData()
                                                    val remShapes = curOverlays.shapes.filterNot { StrokeEraser.hitsShape(it, pos.x, pos.y) }

                                                    if (remStrokes.size != curStrokes.size || remShapes.size != curOverlays.shapes.size) {
                                                        if (!erasedInGesture) {
                                                            pushUndoSnapshot()
                                                            erasedInGesture = true
                                                        }
                                                        strokesByPage = strokesByPage + (pid to remStrokes)
                                                        overlaysByPage = overlaysByPage + (pid to curOverlays.copy(shapes = remShapes))
                                                    }
                                                    change.consume()
                                                },
                                            )
                                        },
                                )
                            }

                            ActiveTool.LASER -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(laserSettings) {
                                            detectDragGestures(
                                                onDragStart = { offset ->
                                                    isLaserPenDown = true
                                                    currentLaserStrokeId++
                                                    val now = SystemClock.uptimeMillis()
                                                    val holdMs = (laserSettings.fadeDelaySeconds * 1000f).toLong().coerceIn(0L, 10000L)
                                                    // Keep all existing strokes on screen while user continues writing
                                                    val pausedExisting = laserPoints.map { it.copy(fadeStartMs = Long.MAX_VALUE) }
                                                    laserPoints = pausedExisting + LaserPoint(
                                                        x = offset.x,
                                                        y = offset.y,
                                                        timestampMs = now,
                                                        colorArgb = laserSettings.colorArgb,
                                                        width = laserSettings.thickness,
                                                        strokeId = currentLaserStrokeId,
                                                        holdDurationMs = holdMs,
                                                        fadeStartMs = Long.MAX_VALUE,
                                                    )
                                                },
                                                onDragEnd = {
                                                    isLaserPenDown = false
                                                    val now = SystemClock.uptimeMillis()
                                                    val holdMs = (laserSettings.fadeDelaySeconds * 1000f).toLong().coerceIn(0L, 10000L)
                                                    // Start the 0s..10s vanish countdown strictly after pen lifts!
                                                    laserPoints = laserPoints.map { it.copy(fadeStartMs = now + holdMs) }
                                                },
                                                onDragCancel = {
                                                    isLaserPenDown = false
                                                    val now = SystemClock.uptimeMillis()
                                                    val holdMs = (laserSettings.fadeDelaySeconds * 1000f).toLong().coerceIn(0L, 10000L)
                                                    laserPoints = laserPoints.map { it.copy(fadeStartMs = now + holdMs) }
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val pos = change.position
                                                    val now = SystemClock.uptimeMillis()
                                                    val holdMs = (laserSettings.fadeDelaySeconds * 1000f).toLong().coerceIn(0L, 10000L)
                                                    laserPoints = (
                                                        laserPoints + LaserPoint(
                                                            x = pos.x,
                                                            y = pos.y,
                                                            timestampMs = now,
                                                            colorArgb = laserSettings.colorArgb,
                                                            width = laserSettings.thickness,
                                                            strokeId = currentLaserStrokeId,
                                                            holdDurationMs = holdMs,
                                                            fadeStartMs = Long.MAX_VALUE,
                                                        )
                                                        ).takeLast(900)
                                                },
                                            )
                                        },
                                )
                            }

                            ActiveTool.LASSO -> {
                                // Free-Selection / Lasso Layer: tap outside to deselect, tap item to select, or draw loop
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .zIndex(3f)
                                        .pointerInput(activePage.id, activePageOverlays) {
                                            detectTapGestures(
                                                onDoubleTap = { pt ->
                                                    val hitText = activePageOverlays.textItems.lastOrNull { t ->
                                                        val hw = (t.boxWidth.coerceAtLeast(120f) / 2f) + 20f
                                                        val hh = (t.boxHeight.coerceAtLeast(56f) / 2f) + 20f
                                                        abs(pt.x - t.centerX) <= hw && abs(pt.y - t.centerY) <= hh
                                                    }
                                                    if (hitText != null) {
                                                        clearSelection()
                                                        selectedTextId = hitText.id
                                                        editingTextOverlay = hitText
                                                        convertDialogMathMode = hitText.isMath
                                                        showConvertDialog = true
                                                    }
                                                },
                                                onTap = { pt ->
                                                    val hitText = activePageOverlays.textItems.lastOrNull { t ->
                                                        val hw = (t.boxWidth.coerceAtLeast(120f) / 2f) + 20f
                                                        val hh = (t.boxHeight.coerceAtLeast(56f) / 2f) + 20f
                                                        abs(pt.x - t.centerX) <= hw && abs(pt.y - t.centerY) <= hh
                                                    }
                                                    if (hitText != null) {
                                                        clearSelection()
                                                        selectedTextId = hitText.id
                                                        return@detectTapGestures
                                                    }
                                                    val hitImg = activePageOverlays.images.lastOrNull { img ->
                                                        abs(pt.x - img.centerX) <= img.width / 2f &&
                                                            abs(pt.y - img.centerY) <= img.height / 2f
                                                    }
                                                    if (hitImg != null) {
                                                        clearSelection()
                                                        selectedImageId = hitImg.id
                                                        return@detectTapGestures
                                                    }
                                                    val hitShape = activePageOverlays.shapes.lastOrNull { sh ->
                                                        StrokeEraser.hitsShape(sh, pt.x, pt.y, 32f) ||
                                                            (abs(pt.x - sh.centerX) <= sh.width / 2f && abs(pt.y - sh.centerY) <= sh.height / 2f)
                                                    }
                                                    if (hitShape != null) {
                                                        clearSelection()
                                                        selectedShapeIds = setOf(hitShape.id)
                                                        return@detectTapGestures
                                                    }
                                                    // Tapping anywhere outside the selected block clears selection cleanly
                                                    clearSelection()
                                                },
                                            )
                                        }
                                        .pointerInput(activePage.id, activePageStrokes, activePageOverlays) {
                                            detectDragGestures(
                                                onDragStart = { start ->
                                                    lassoPolygon = listOf(start)
                                                },
                                                onDragEnd = {
                                                    val poly = lassoPolygon
                                                    lassoPolygon = emptyList()
                                                    if (poly.size < 4) {
                                                        // Treat tiny drag as a tap-to-select on text, image, or shape
                                                        poly.firstOrNull()?.let { pt ->
                                                            val hitText = activePageOverlays.textItems.lastOrNull { t ->
                                                                val hw = (t.boxWidth.coerceAtLeast(120f) / 2f) + 20f
                                                                val hh = (t.boxHeight.coerceAtLeast(56f) / 2f) + 20f
                                                                abs(pt.x - t.centerX) <= hw && abs(pt.y - t.centerY) <= hh
                                                            }
                                                            if (hitText != null) {
                                                                clearSelection()
                                                                selectedTextId = hitText.id
                                                                return@detectDragGestures
                                                            }
                                                            val hitImg = activePageOverlays.images.lastOrNull { img ->
                                                                abs(pt.x - img.centerX) <= img.width / 2f &&
                                                                    abs(pt.y - img.centerY) <= img.height / 2f
                                                            }
                                                            if (hitImg != null) {
                                                                clearSelection()
                                                                selectedImageId = hitImg.id
                                                                return@detectDragGestures
                                                            }
                                                            val hitShape = activePageOverlays.shapes.lastOrNull { sh ->
                                                                StrokeEraser.hitsShape(sh, pt.x, pt.y, 32f) ||
                                                                    (abs(pt.x - sh.centerX) <= sh.width / 2f && abs(pt.y - sh.centerY) <= sh.height / 2f)
                                                            }
                                                            if (hitShape != null) {
                                                                clearSelection()
                                                                selectedShapeIds = setOf(hitShape.id)
                                                                return@detectDragGestures
                                                            }
                                                            clearSelection()
                                                        }
                                                        return@detectDragGestures
                                                    }

                                                    // Point-in-polygon selection across strokes, shapes, and images
                                                    val hitStrokeIdxs = activePageStrokes.mapIndexedNotNull { idx, st ->
                                                        if (LassoEngine.isStrokeSelectedByPolygon(st, poly)) idx else null
                                                    }.toSet()
                                                    val hitShapes = activePageOverlays.shapes.filter { sh ->
                                                        LassoEngine.isPointInPolygon(Offset(sh.centerX, sh.centerY), poly)
                                                    }.map { it.id }.toSet()
                                                    val hitImg = activePageOverlays.images.lastOrNull { img ->
                                                        val hw = img.width / 2f
                                                        val hh = img.height / 2f
                                                        LassoEngine.isPointInPolygon(Offset(img.centerX, img.centerY), poly) ||
                                                            LassoEngine.isPointInPolygon(Offset(img.centerX - hw, img.centerY - hh), poly) ||
                                                            LassoEngine.isPointInPolygon(Offset(img.centerX + hw, img.centerY + hh), poly) ||
                                                            poly.any { p -> abs(p.x - img.centerX) <= hw && abs(p.y - img.centerY) <= hh }
                                                    }
                                                    val hitText = activePageOverlays.textItems.lastOrNull { t ->
                                                        LassoEngine.isPointInPolygon(Offset(t.centerX, t.centerY), poly)
                                                    }

                                                    selectedStrokeIndices = hitStrokeIdxs
                                                    selectedShapeIds = hitShapes
                                                    selectedImageId = if (hitStrokeIdxs.isEmpty() && hitShapes.isEmpty()) hitImg?.id else null
                                                    selectedTextId = if (hitStrokeIdxs.isEmpty() && hitShapes.isEmpty() && hitImg == null) hitText?.id else null
                                                },
                                                onDragCancel = { lassoPolygon = emptyList() },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    lassoPolygon = lassoPolygon + change.position
                                                },
                                            )
                                        },
                                ) {
                                    // Interactive Move / Resize Box for Selected Image (rendered globally below too)
                                    Unit

                                    // Selected Text/Math Move + Resize + Edit Box is rendered globally below

                                                                        // Interactive Move / Resize / Rotate Box for Lasso-Selected Strokes & Shapes
                                    selectionBounds?.let { bounds ->
                                        val leftPx = bounds.left.roundToInt()
                                        val topPx = bounds.top.roundToInt()
                                        val wDp = with(density) { bounds.width.coerceAtLeast(48f).toDp() }
                                        val hDp = with(density) { bounds.height.coerceAtLeast(48f).toDp() }

                                        Box(
                                            modifier = Modifier
                                                .offset { IntOffset(leftPx, topPx) }
                                                .size(width = wDp, height = hDp)
                                                .border(2.dp, Color(0xFF00E5FF), RoundedCornerShape(6.dp))
                                                .pointerInput(selectedStrokeIndices, selectedShapeIds) {
                                                    detectDragGestures(
                                                        onDragStart = { pushUndoSnapshot() },
                                                        onDragEnd = {
                                                            val pid = activePage.id
                                                            persistState(manifest, pid, strokesByPage[pid].orEmpty(), overlaysByPage[pid])
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            val pid = activePage.id
                                                            if (selectedStrokeIndices.isNotEmpty()) {
                                                                val cur = strokesByPage[pid].orEmpty()
                                                                val moved = cur.mapIndexed { idx, st ->
                                                                    if (idx in selectedStrokeIndices) {
                                                                        LassoEngine.translateStroke(st, dragAmount.x, dragAmount.y)
                                                                    } else st
                                                                }
                                                                strokesByPage = strokesByPage + (pid to moved)
                                                            }
                                                            if (selectedShapeIds.isNotEmpty()) {
                                                                val curOv = overlaysByPage[pid] ?: PageOverlayData()
                                                                val movedShapes = curOv.shapes.map { sh ->
                                                                    if (sh.id in selectedShapeIds) {
                                                                        sh.copy(centerX = sh.centerX + dragAmount.x, centerY = sh.centerY + dragAmount.y)
                                                                    } else sh
                                                                }
                                                                overlaysByPage = overlaysByPage + (pid to curOv.copy(shapes = movedShapes))
                                                            }
                                                        },
                                                    )
                                                },
                                        ) {
                                            // Top Rotate handle (for single selected shape)
                                            if (selectedShapeIds.size == 1 && selectedStrokeIndices.isEmpty()) {
                                                val sid = selectedShapeIds.first()
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopCenter)
                                                        .offset(y = (-34).dp)
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF00E5FF))
                                                        .pointerInput(sid) {
                                                            detectDragGestures(
                                                                onDragStart = { pushUndoSnapshot() },
                                                                onDragEnd = {
                                                                    persistState(manifest, activePage.id, overlays = overlaysByPage[activePage.id])
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    change.consume()
                                                                    updateActiveOverlays(
                                                                        transform = { data ->
                                                                            data.copy(
                                                                                shapes = data.shapes.map {
                                                                                    if (it.id == sid) {
                                                                                        it.copy(rotationDegrees = (it.rotationDegrees + dragAmount.x * 0.6f) % 360f)
                                                                                    } else it
                                                                                },
                                                                            )
                                                                        },
                                                                        recordUndo = false,
                                                                        persist = false,
                                                                    )
                                                                },
                                                            )
                                                        },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(Icons.Default.Refresh, contentDescription = "Rotate", tint = Color.Black, modifier = Modifier.size(16.dp))
                                                }
                                            }

                                            // Bottom-right Resize Handle (scales selected shapes AND ink strokes!)
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF39FF14))
                                                    .pointerInput(selectedStrokeIndices, selectedShapeIds) {
                                                        detectDragGestures(
                                                            onDragStart = { pushUndoSnapshot() },
                                                            onDragEnd = {
                                                                val pid = activePage.id
                                                                persistState(manifest, pid, strokesByPage[pid].orEmpty(), overlaysByPage[pid])
                                                            },
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                val pid = activePage.id
                                                                val sx = ((bounds.width + dragAmount.x) / bounds.width.coerceAtLeast(40f)).coerceIn(0.85f, 1.15f)
                                                                val sy = ((bounds.height + dragAmount.y) / bounds.height.coerceAtLeast(40f)).coerceIn(0.85f, 1.15f)
                                                                if (selectedStrokeIndices.isNotEmpty()) {
                                                                    val cur = strokesByPage[pid].orEmpty()
                                                                    val scaled = cur.mapIndexed { idx, st ->
                                                                        if (idx in selectedStrokeIndices) {
                                                                            LassoEngine.scaleStroke(st, bounds.left, bounds.top, sx, sy)
                                                                        } else st
                                                                    }
                                                                    strokesByPage = strokesByPage + (pid to scaled)
                                                                }
                                                                if (selectedShapeIds.isNotEmpty()) {
                                                                    val curOv = overlaysByPage[pid] ?: PageOverlayData()
                                                                    val scaledShapes = curOv.shapes.map { sh ->
                                                                        if (sh.id in selectedShapeIds) {
                                                                            sh.copy(
                                                                                width = (sh.width + dragAmount.x).coerceIn(36f, 1600f),
                                                                                height = (sh.height + dragAmount.y).coerceIn(36f, 1600f),
                                                                                lineDx = sh.lineDx + dragAmount.x * 0.5f,
                                                                                lineDy = sh.lineDy + dragAmount.y * 0.5f,
                                                                            )
                                                                        } else sh
                                                                    }
                                                                    overlaysByPage = overlaysByPage + (pid to curOv.copy(shapes = scaledShapes))
                                                                }
                                                            },
                                                        )
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Default.OpenWith, contentDescription = "Resize", tint = Color.Black, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            ActiveTool.HAND_LINK -> {
                                // Handled by unified finger/tap navigation layer above
                            }
                        }

                        // Global Selected Text/Math Overlay Move + Corner Resize + Double-Tap Edit + Tap-Outside Deselect
                        activePageOverlays.textItems.firstOrNull { it.id == selectedTextId }?.let { selText ->
                            val effW = selText.boxWidth.coerceAtLeast(140f)
                            val effH = selText.boxHeight.coerceAtLeast(60f)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(8f)
                                    .pointerInput(selText.id, activePageOverlays.textItems) {
                                        detectTapGestures(
                                            onTap = { pt ->
                                                val inside = abs(pt.x - selText.centerX) <= effW / 2f + 16f &&
                                                    abs(pt.y - selText.centerY) <= effH / 2f + 16f
                                                if (!inside) {
                                                    val another = activePageOverlays.textItems.lastOrNull { other ->
                                                        other.id != selText.id &&
                                                            abs(pt.x - other.centerX) <= (other.boxWidth.coerceAtLeast(120f) / 2f) + 16f &&
                                                            abs(pt.y - other.centerY) <= (other.boxHeight.coerceAtLeast(56f) / 2f) + 16f
                                                    }
                                                    selectedTextId = another?.id
                                                }
                                            },
                                        )
                                    },
                            ) {
                                val leftPx = (selText.centerX - effW / 2f).roundToInt()
                                val topPx = (selText.centerY - effH / 2f).roundToInt()
                                val wDp = with(density) { effW.toDp() }
                                val hDp = with(density) { effH.toDp() }

                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(leftPx, topPx) }
                                        .size(width = wDp, height = hDp)
                                        .border(2.dp, Color(0xFF00E5FF), RoundedCornerShape(6.dp))
                                        .pointerInput(selText.id) {
                                            detectTapGestures(
                                                onDoubleTap = {
                                                    val latest = latestOverlaysByPage[latestActivePage.id]
                                                        ?.textItems?.firstOrNull { it.id == selText.id } ?: selText
                                                    editingTextOverlay = latest
                                                    convertDialogMathMode = latest.isMath
                                                    showConvertDialog = true
                                                },
                                            )
                                        }
                                        .pointerInput(selText.id) {
                                            detectDragGestures(
                                                onDragStart = { pushUndoSnapshot() },
                                                onDragEnd = {
                                                    persistState(manifest, activePage.id, overlays = overlaysByPage[activePage.id])
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    updateActiveOverlays(
                                                        transform = { ov ->
                                                            ov.copy(
                                                                textItems = ov.textItems.map { t ->
                                                                    if (t.id == selText.id) {
                                                                        t.copy(
                                                                            centerX = t.centerX + dragAmount.x,
                                                                            centerY = t.centerY + dragAmount.y,
                                                                        )
                                                                    } else t
                                                                },
                                                            )
                                                        },
                                                        recordUndo = false,
                                                                    persist = false,
                                                    )
                                                },
                                            )
                                        },
                                ) {
                                    // Corner Resize Handle for Text/Math Overlay
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF39FF14))
                                            .border(2.dp, Color.Black, CircleShape)
                                            .pointerInput(selText.id) {
                                                detectDragGestures(
                                                    onDragStart = { pushUndoSnapshot() },
                                                    onDragEnd = {
                                                        persistState(manifest, activePage.id, overlays = overlaysByPage[activePage.id])
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        updateActiveOverlays(
                                                            transform = { ov ->
                                                                ov.copy(
                                                                    textItems = ov.textItems.map { t ->
                                                                        if (t.id == selText.id) {
                                                                            t.copy(
                                                                                boxWidth = (t.boxWidth + dragAmount.x).coerceIn(140f, 1600f),
                                                                                boxHeight = (t.boxHeight + dragAmount.y).coerceIn(60f, 1200f),
                                                                            )
                                                                        } else t
                                                                    },
                                                                )
                                                            },
                                                            recordUndo = false,
                                                                    persist = false,
                                                        )
                                                    },
                                                )
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Default.OpenWith,
                                            contentDescription = "Resize Text Box",
                                            tint = Color.Black,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Global Selected Image Move + Corner Resize Handle + Tap-Outside Deselect
                        activePageOverlays.images.firstOrNull { it.id == selectedImageId }?.let { img ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(8f)
                                    .pointerInput(img.id) {
                                        detectTapGestures(
                                            onTap = { pt ->
                                                val inside = abs(pt.x - img.centerX) <= img.width / 2f &&
                                                    abs(pt.y - img.centerY) <= img.height / 2f
                                                if (!inside) {
                                                    selectedImageId = null
                                                }
                                            },
                                        )
                                    },
                            ) {
                                val leftPx = (img.centerX - img.width / 2f).roundToInt()
                                val topPx = (img.centerY - img.height / 2f).roundToInt()
                                val wDp = with(density) { img.width.toDp() }
                                val hDp = with(density) { img.height.toDp() }

                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(leftPx, topPx) }
                                        .size(width = wDp, height = hDp)
                                        .border(2.5.dp, Color(0xFF39FF14), RoundedCornerShape(4.dp))
                                        .pointerInput(img.id) {
                                            detectDragGestures(
                                                onDragStart = { pushUndoSnapshot() },
                                                onDragEnd = {
                                                    persistState(manifest, activePage.id, overlays = overlaysByPage[activePage.id])
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    updateActiveOverlays(
                                                        transform = { data ->
                                                            data.copy(
                                                                images = data.images.map {
                                                                    if (it.id == img.id) {
                                                                        it.copy(
                                                                            centerX = it.centerX + dragAmount.x,
                                                                            centerY = it.centerY + dragAmount.y,
                                                                        )
                                                                    } else it
                                                                },
                                                            )
                                                        },
                                                        recordUndo = false,
                                                                    persist = false,
                                                    )
                                                },
                                            )
                                        },
                                ) {
                                    // Prominent Corner Resize Handle (matches Lasso resize UX)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF39FF14))
                                            .border(2.dp, Color.Black, CircleShape)
                                            .pointerInput(img.id) {
                                                detectDragGestures(
                                                    onDragStart = { pushUndoSnapshot() },
                                                    onDragEnd = {
                                                        persistState(manifest, activePage.id, overlays = overlaysByPage[activePage.id])
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        updateActiveOverlays(
                                                            transform = { data ->
                                                                data.copy(
                                                                    images = data.images.map {
                                                                        if (it.id == img.id) {
                                                                            it.copy(
                                                                                width = (it.width + dragAmount.x).coerceIn(80f, 1600f),
                                                                                height = (it.height + dragAmount.y).coerceIn(80f, 1600f),
                                                                            )
                                                                        } else it
                                                                    },
                                                                )
                                                            },
                                                            recordUndo = false,
                                                                    persist = false,
                                                        )
                                                    },
                                                )
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Default.OpenWith,
                                            contentDescription = "Resize Image",
                                            tint = Color.Black,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Action Bar for Selected Image (Crop / Embed or Un-Embed / Delete)
            val selectedImg = activePageOverlays.images.firstOrNull { it.id == selectedImageId }
            if (selectedImg != null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .zIndex(12f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        IconButton(onClick = { croppingImage = selectedImg }) {
                            Icon(Icons.Default.Crop, contentDescription = "Crop Image")
                        }
                        FilterChip(
                            selected = selectedImg.isEmbeddedInBackground,
                            onClick = {
                                val nextEmbedded = !selectedImg.isEmbeddedInBackground
                                updateActiveOverlays({ data ->
                                    data.copy(
                                        images = data.images.map {
                                            if (it.id == selectedImg.id) it.copy(isEmbeddedInBackground = nextEmbedded) else it
                                        },
                                    )
                                })
                                if (nextEmbedded) selectedImageId = null
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (nextEmbedded) "Embedded to background (locked from ink Undo)" else "Moved back to foreground",
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    if (selectedImg.isEmbeddedInBackground) Icons.Default.LayersClear else Icons.Default.Layers,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(if (selectedImg.isEmbeddedInBackground) "Un-embed" else "Background") },
                        )
                        IconButton(
                            onClick = {
                                updateActiveOverlays({ data ->
                                    data.copy(images = data.images.filterNot { it.id == selectedImg.id })
                                })
                                selectedImageId = null
                            },
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Image", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Floating Action Bar for Select Mode (hidden while an image is selected so Crop/Background/Delete stays visible)
            if (selectedImg == null && (activeTool == ActiveTool.LASSO || selectedStrokeIndices.isNotEmpty() || selectedShapeIds.isNotEmpty() || selectedTextId != null)) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .zIndex(12f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        val hasSelection = selectedStrokeIndices.isNotEmpty() || selectedShapeIds.isNotEmpty()
                        val activeSelectedText = activePageOverlays.textItems.firstOrNull { it.id == selectedTextId }

                        // Two dedicated conversion buttons right in the Select bottom bar: To Text & To Math
                        FilterChip(
                            selected = false,
                            onClick = {
                                editingTextOverlay = activeSelectedText
                                convertDialogMathMode = false
                                showConvertDialog = true
                            },
                            leadingIcon = { Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(if (activeSelectedText != null) "Edit Text" else "To Text") },
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                editingTextOverlay = activeSelectedText
                                convertDialogMathMode = true
                                showConvertDialog = true
                            },
                            leadingIcon = { Icon(Icons.Default.Functions, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(if (activeSelectedText != null) "Edit Math" else "To Math") },
                        )
                        if (activeSelectedText != null) {
                            IconButton(
                                onClick = {
                                    updateActiveOverlays({ ov ->
                                        ov.copy(textItems = ov.textItems.filterNot { it.id == activeSelectedText.id })
                                    })
                                    selectedTextId = null
                                },
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Text", tint = MaterialTheme.colorScheme.error)
                            }
                        }

                        if (hasSelection) {
                            Text(
                                text = "${selectedStrokeIndices.size + selectedShapeIds.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                            FilterChip(
                                selected = false,
                                onClick = { showRecolorDialog = true },
                                leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Color") },
                            )
                            FilterChip(
                                selected = false,
                                onClick = { showThicknessDialog = true },
                                leadingIcon = { Icon(Icons.Default.LineWeight, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Thickness") },
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    pushUndoSnapshot()
                                    val pid = activePage.id
                                    val curStrokes = strokesByPage[pid].orEmpty()
                                    val curOv = overlaysByPage[pid] ?: PageOverlayData()
                                    val cutStrokes = curStrokes.filterIndexed { idx, _ -> idx in selectedStrokeIndices }
                                    val cutShapes = curOv.shapes.filter { it.id in selectedShapeIds }
                                    selectionClipboard = SelectionClipboard(strokes = cutStrokes, shapes = cutShapes)
                                    val remStrokes = curStrokes.filterIndexed { idx, _ -> idx !in selectedStrokeIndices }
                                    val remShapes = curOv.shapes.filterNot { it.id in selectedShapeIds }
                                    val nextOv = curOv.copy(shapes = remShapes)
                                    strokesByPage = strokesByPage + (pid to remStrokes)
                                    overlaysByPage = overlaysByPage + (pid to nextOv)
                                    persistState(manifest, pid, strokes = remStrokes, overlays = nextOv)
                                    clearSelection()
                                    scope.launch { snackbarHostState.showSnackbar("Cut to clipboard — tap Paste anywhere") }
                                },
                                leadingIcon = { Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Cut") },
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    pushUndoSnapshot()
                                    val pid = activePage.id
                                    val curStrokes = strokesByPage[pid].orEmpty()
                                    val curOv = overlaysByPage[pid] ?: PageOverlayData()
                                    val dupStrokes = curStrokes.filterIndexed { idx, _ -> idx in selectedStrokeIndices }
                                        .map { LassoEngine.translateStroke(it, 28f, 28f) }
                                    val dupShapes = curOv.shapes.filter { it.id in selectedShapeIds }.map { sh ->
                                        sh.copy(
                                            id = java.util.UUID.randomUUID().toString(),
                                            centerX = sh.centerX + 28f,
                                            centerY = sh.centerY + 28f,
                                        )
                                    }
                                    val startIdx = curStrokes.size
                                    val nextStrokes = curStrokes + dupStrokes
                                    val nextOv = curOv.copy(shapes = curOv.shapes + dupShapes)
                                    strokesByPage = strokesByPage + (pid to nextStrokes)
                                    overlaysByPage = overlaysByPage + (pid to nextOv)
                                    selectedStrokeIndices = (startIdx until nextStrokes.size).toSet()
                                    selectedShapeIds = dupShapes.map { it.id }.toSet()
                                    persistState(manifest, pid, strokes = nextStrokes, overlays = nextOv)
                                },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Duplicate") },
                            )
                        }
                        if (selectionClipboard.isNotEmpty) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    pushUndoSnapshot()
                                    val pid = activePage.id
                                    val curStrokes = strokesByPage[pid].orEmpty()
                                    val curOv = overlaysByPage[pid] ?: PageOverlayData()
                                    val pastedStrokes = selectionClipboard.strokes.map { LassoEngine.translateStroke(it, 24f, 24f) }
                                    val pastedShapes = selectionClipboard.shapes.map { sh ->
                                        sh.copy(
                                            id = java.util.UUID.randomUUID().toString(),
                                            centerX = sh.centerX + 24f,
                                            centerY = sh.centerY + 24f,
                                        )
                                    }
                                    val startIdx = curStrokes.size
                                    val nextStrokes = curStrokes + pastedStrokes
                                    val nextOv = curOv.copy(shapes = curOv.shapes + pastedShapes)
                                    strokesByPage = strokesByPage + (pid to nextStrokes)
                                    overlaysByPage = overlaysByPage + (pid to nextOv)
                                    selectedStrokeIndices = (startIdx until nextStrokes.size).toSet()
                                    selectedShapeIds = pastedShapes.map { it.id }.toSet()
                                    persistState(manifest, pid, strokes = nextStrokes, overlays = nextOv)
                                },
                                leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Paste") },
                            )
                        }
                        if (hasSelection) {
                            IconButton(
                                onClick = {
                                    pushUndoSnapshot()
                                    val pid = activePage.id
                                    val remStrokes = strokesByPage[pid].orEmpty().filterIndexed { idx, _ -> idx !in selectedStrokeIndices }
                                    val curOv = overlaysByPage[pid] ?: PageOverlayData()
                                    val remShapes = curOv.shapes.filterNot { it.id in selectedShapeIds }
                                    strokesByPage = strokesByPage + (pid to remStrokes)
                                    val nextOv = curOv.copy(shapes = remShapes)
                                    overlaysByPage = overlaysByPage + (pid to nextOv)
                                    persistState(manifest, pid, strokes = remStrokes, overlays = nextOv)
                                    clearSelection()
                                },
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Selection", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // Bottom-left Zoom / Lock / Page Jump Pill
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
                    .padding(16.dp)
                    .zIndex(12f),
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .zIndex(15f),
            )

            // Tool Settings Popover (Pen / Highlighter / Laser 0–10s delay + Grid & Spectrum Picker)
            ToolSettingsPopoverOverlay(
                visible = showToolPopover,
                activeTool = activeTool,
                penSettings = penSettings,
                highlighterSettings = highlighterSettings,
                laserSettings = laserSettings,
                onPenSettingsChange = { penSettings = it },
                onHighlighterSettingsChange = { highlighterSettings = it },
                onLaserSettingsChange = { laserSettings = it },
                onDismiss = { showToolPopover = false },
            )

            if (showRecolorDialog) {
                RecolorSelectionDialog(
                    initialColorArgb = penSettings.colorArgb,
                    onColorChosen = { newArgb ->
                        pushUndoSnapshot()
                        val pid = activePage.id
                        if (selectedStrokeIndices.isNotEmpty()) {
                            val updated = strokesByPage[pid].orEmpty().mapIndexed { idx, st ->
                                if (idx in selectedStrokeIndices) LassoEngine.recolorStroke(st, newArgb) else st
                            }
                            strokesByPage = strokesByPage + (pid to updated)
                        }
                        if (selectedShapeIds.isNotEmpty()) {
                            val curOv = overlaysByPage[pid] ?: PageOverlayData()
                            val updatedShapes = curOv.shapes.map { sh ->
                                if (sh.id in selectedShapeIds) sh.copy(colorIntArgb = newArgb) else sh
                            }
                            overlaysByPage = overlaysByPage + (pid to curOv.copy(shapes = updatedShapes))
                        }
                        persistState(manifest, pid, strokesByPage[pid].orEmpty(), overlaysByPage[pid])
                    },
                    onDismiss = { showRecolorDialog = false },
                )
            }

            if (showThicknessDialog) {
                val initialWidth = selectedShapeIds.firstOrNull()?.let { id ->
                    activePageOverlays.shapes.firstOrNull { it.id == id }?.strokeWidth
                } ?: selectedStrokeIndices.firstOrNull()?.let { idx ->
                    activePageStrokes.getOrNull(idx)?.brush?.size
                } ?: penSettings.thickness

                SelectionThicknessDialog(
                    initialThickness = initialWidth,
                    onThicknessChosen = { newThickness ->
                        pushUndoSnapshot()
                        val pid = activePage.id
                        if (selectedStrokeIndices.isNotEmpty()) {
                            val updated = strokesByPage[pid].orEmpty().mapIndexed { idx, st ->
                                if (idx in selectedStrokeIndices) LassoEngine.resizeStrokeThickness(st, newThickness) else st
                            }
                            strokesByPage = strokesByPage + (pid to updated)
                        }
                        if (selectedShapeIds.isNotEmpty()) {
                            val curOv = overlaysByPage[pid] ?: PageOverlayData()
                            val updatedShapes = curOv.shapes.map { sh ->
                                if (sh.id in selectedShapeIds) sh.copy(strokeWidth = newThickness) else sh
                            }
                            overlaysByPage = overlaysByPage + (pid to curOv.copy(shapes = updatedShapes))
                        }
                        persistState(manifest, pid, strokesByPage[pid].orEmpty(), overlaysByPage[pid])
                    },
                    onDismiss = { showThicknessDialog = false },
                )
            }

            if (showDriveSyncDialog) {
                DriveSyncDialog(
                    state = driveSyncState,
                    onToggleAutoSync = { enabled ->
                        driveSyncManager.setAutoSyncEnabled(enabled)
                        driveSyncState = driveSyncState.copy(autoSyncEnabled = enabled)
                    },
                    onSyncNow = { includePdf ->
                        triggerDriveAction(if (includePdf) "sync_pdf" else "sync_only", interactive = true)
                    },
                    onRestoreFromDrive = {
                        triggerDriveAction("restore", interactive = true)
                    },
                    onExportLocalPdf = {
                        showDriveSyncDialog = false
                        val safeName = manifest.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "Noteflow" }
                        exportLocalPdfLauncher.launch("${safeName}.pdf")
                    },
                    onDismiss = { showDriveSyncDialog = false },
                )
            }

            if (showConvertDialog) {
                val selectedStrokes = activePageStrokes.filterIndexed { idx, _ -> idx in selectedStrokeIndices }
                val selectedShapes = activePageOverlays.shapes.filter { it.id in selectedShapeIds }
                val scanHint = remember(selectedStrokes, selectedShapes, editingTextOverlay) {
                    if (editingTextOverlay != null) {
                        "Editing placed ${if (editingTextOverlay?.isMath == true) "Math" else "Text"} box • Choose any of 20 offline fonts"
                    } else if (selectedStrokes.isNotEmpty()) {
                        val scan = ocrEngine.analyzePageInk(selectedStrokes, selectedShapes)
                        scan.summaryText
                    } else {
                        "Tip: Circle handwriting with Select first, or type directly to place formatted English/Math/ASCII/$ text."
                    }
                }
                val prefillText = remember(editingTextOverlay, selectedStrokes, convertDialogMathMode) {
                    editingTextOverlay?.let {
                        if (it.isMath && it.latexSource.isNotBlank()) it.latexSource else it.text
                    } ?: run {
                        if (selectedStrokes.isNotEmpty()) {
                            val scan = ocrEngine.analyzePageInk(selectedStrokes, selectedShapes)
                            if (convertDialogMathMode) scan.latexCandidate else ""
                        } else {
                            ""
                        }
                    }
                }
                ConvertSelectionDialog(
                    initialModeMath = editingTextOverlay?.isMath ?: convertDialogMathMode,
                    initialText = prefillText,
                    initialFontId = editingTextOverlay?.fontId ?: lastChosenFontId,
                    initialColorArgb = editingTextOverlay?.colorIntArgb ?: penSettings.colorArgb,
                    initialFontSizePx = editingTextOverlay?.fontSizePx ?: 42f,
                    hasSelectedStrokes = selectedStrokeIndices.isNotEmpty() && editingTextOverlay == null,
                    strokeSummaryHint = scanHint,
                    onRecognizeStrokes = if (selectedStrokes.isNotEmpty() && editingTextOverlay == null) {
                        { ocrEngine.recognizeHandwriting(selectedStrokes, allowDownload = true) }
                    } else null,
                    onConfirm = { displayText, isMath, latexSource, fontId, fontSizePx, colorArgb, replaceSelected ->
                        pushUndoSnapshot()
                        lastChosenFontId = fontId
                        val pid = activePage.id
                        val existingEdit = editingTextOverlay
                        val cx = existingEdit?.centerX ?: selectionBounds?.center?.x ?: (canvasSize.width / 2f).coerceAtLeast(300f)
                        val cy = existingEdit?.centerY ?: selectionBounds?.center?.y ?: (canvasSize.height / 2f).coerceAtLeast(300f)
                        val bw = existingEdit?.boxWidth ?: selectionBounds?.width?.coerceIn(220f, 900f) ?: 460f
                        val bh = existingEdit?.boxHeight ?: selectionBounds?.height?.coerceIn(72f, 420f) ?: 100f

                        val newOverlay = PageTextOverlay(
                            id = existingEdit?.id ?: java.util.UUID.randomUUID().toString(),
                            text = displayText,
                            isMath = isMath,
                            latexSource = latexSource,
                            fontId = fontId,
                            centerX = cx,
                            centerY = cy,
                            fontSizePx = fontSizePx,
                            colorIntArgb = colorArgb,
                            boxWidth = bw,
                            boxHeight = bh,
                        )

                        val curOv = overlaysByPage[pid] ?: PageOverlayData()
                        val nextTextItems = if (existingEdit != null) {
                            curOv.textItems.map { if (it.id == existingEdit.id) newOverlay else it }
                        } else {
                            curOv.textItems + newOverlay
                        }
                        val nextOv = curOv.copy(textItems = nextTextItems)
                        val nextStrokes = if (replaceSelected) {
                            strokesByPage[pid].orEmpty().filterIndexed { idx, _ -> idx !in selectedStrokeIndices }
                        } else {
                            strokesByPage[pid].orEmpty()
                        }

                        strokesByPage = strokesByPage + (pid to nextStrokes)
                        overlaysByPage = overlaysByPage + (pid to nextOv)
                        persistState(manifest, pid, strokes = nextStrokes, overlays = nextOv)
                        clearSelection()
                        selectedTextId = newOverlay.id
                        showConvertDialog = false
                        editingTextOverlay = null

                        // Auto-index into offline SearchIndexDb & Knowledge Graph!
                        scope.launch {
                            runCatching {
                                val prev = searchDb.getPage(pid)
                                val combinedText = listOfNotNull(prev?.recognizedText?.takeIf { it.isNotBlank() }, displayText)
                                    .distinct()
                                    .joinToString("\n")
                                val combinedLatex = listOfNotNull(prev?.latexEquations?.takeIf { it.isNotBlank() }, latexSource.takeIf { it.isNotBlank() })
                                    .distinct()
                                    .joinToString("\n")
                                val tags = (prev?.tags.orEmpty() + OfflineOcrEngine.extractTags(combinedText)).distinct()
                                val links = (prev?.backlinks.orEmpty() + OfflineOcrEngine.extractBacklinks(combinedText)).distinct()
                                searchDb.upsertPage(
                                    PageIndexRecord(
                                        pageId = pid,
                                        pageNumber = manifest.activePageIndex + 1,
                                        title = prev?.title?.ifBlank { activePage.label } ?: activePage.label,
                                        recognizedText = combinedText,
                                        latexEquations = combinedLatex,
                                        tags = tags,
                                        backlinks = links,
                                        updatedAtMs = System.currentTimeMillis(),
                                    ),
                                )
                                graphRefreshNonce++
                            }
                            snackbarHostState.showSnackbar(
                                if (isMath) "Converted to Math & indexed for Search/Graph" else "Converted to Text & indexed for Search/Graph",
                            )
                        }
                    },
                    onDismiss = {
                        showConvertDialog = false
                        editingTextOverlay = null
                    },
                )
            }

                        if (showDefaultTemplateDialog) {
                DefaultTemplatePickerDialog(
                    currentTemplateId = manifest.defaultTemplateId,
                    showApplyToCurrentPageOption = true,
                    onConfirm = { tplId, applyToCurrent ->
                        val spec = PageTemplateCatalog.byId(tplId)
                        val updatedPages = if (applyToCurrent) {
                            manifest.pages.mapIndexed { idx, p ->
                                if (idx == manifest.activePageIndex) {
                                    if (spec.assetPath == null) {
                                        p.copy(kind = PageKind.BLANK_RULED, sourceAssetName = null, label = "Ruled Page")
                                    } else {
                                        p.copy(kind = PageKind.TEMPLATE_PAGE, sourceAssetName = spec.assetPath, label = spec.name)
                                    }
                                } else p
                            }
                        } else {
                            manifest.pages
                        }
                        val nextManifest = manifest.copy(
                            defaultTemplateId = tplId,
                            pages = updatedPages,
                        )
                        manifest = nextManifest
                        persistState(nextManifest)
                        showDefaultTemplateDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar("Default template set to '${spec.name}'")
                        }
                    },
                    onDismiss = { showDefaultTemplateDialog = false },
                )
            }

                        if (showSearchOcrDialog) {
                SearchAndOcrDialog(
                    initialTab = searchOcrInitialTab,
                    activePage = activePage,
                    activePageIndex = manifest.activePageIndex,
                    activePageStrokes = activePageStrokes,
                    activePageShapes = activePageOverlays.shapes,
                    searchDb = searchDb,
                    ocrEngine = ocrEngine,
                    notebookPageIds = remember(manifest.pages) { manifest.pages.map { it.id }.toSet() },
                    onJumpToPageId = { pid ->
                        val targetIdx = manifest.pages.indexOfFirst { it.id == pid }
                        if (targetIdx >= 0) jumpToPageIndex(targetIdx)
                    },
                    onImportOnnxModel = {
                        importOnnxModelLauncher.launch(arrayOf("*/*"))
                    },
                    onSavedIndex = {
                        graphRefreshNonce++
                        scope.launch { snackbarHostState.showSnackbar("Saved to offline FTS5 index & Knowledge Graph") }
                    },
                    onDismiss = { showSearchOcrDialog = false },
                )
            }

            KnowledgeGraphOverlay(
                visible = showKnowledgeGraph,
                manifest = manifest,
                searchDb = searchDb,
                refreshNonce = graphRefreshNonce,
                onJumpToPageIndex = { idx ->
                    jumpToPageIndex(idx)
                    showKnowledgeGraph = false
                },
                onDismiss = { showKnowledgeGraph = false },
            )

            ZoomPopoverOverlay(
                visible = showZoomPopover,
                zoomPercent = (animatedScale * 100f).roundToInt(),
                isFrameLocked = isFrameLocked,
                onZoomToFit = { targetScale = 1f; panOffset = Offset.Zero },
                onSetZoom = { z -> targetScale = z; panOffset = if (z <= 1.01f) Offset.Zero else clampPan(panOffset, z) },
                onToggleFrameLock = { isFrameLocked = it },
                onDismiss = { showZoomPopover = false },
            )

            GoToPageModal(
                visible = showGoToPage,
                currentPageNumber = manifest.activePageIndex + 1,
                totalPages = manifest.pages.size,
                onJumpToPageIndex = { jumpToPageIndex(it) },
                onDismiss = { showGoToPage = false },
            )

            croppingImage?.let { imgToCrop ->
                val bmp = overlayBitmaps[imgToCrop.assetName]?.takeIf { !it.isRecycled }
                if (bmp != null) {
                    ImageCropDialog(
                        bitmap = bmp,
                        onConfirmCrop = { l, t, r, b ->
                            croppingImage = null
                            scope.launch {
                                runCatching {
                                    val (newAsset, newAspect) = importer.cropOverlayAsset(imgToCrop.assetName, l, t, r, b)
                                    bitmapCache.loadOverlayBitmap(newAsset)?.let { newBmp ->
                                        overlayBitmaps = overlayBitmaps + (newAsset to newBmp)
                                    }
                                    updateActiveOverlays({ data ->
                                        data.copy(
                                            images = data.images.map {
                                                if (it.id == imgToCrop.id) {
                                                    it.copy(assetName = newAsset, height = (it.width * newAspect).coerceIn(80f, 1400f))
                                                } else it
                                            },
                                        )
                                    })
                                    snackbarHostState.showSnackbar("Image cropped")
                                }.onFailure { snackbarHostState.showSnackbar("Crop failed: ${it.localizedMessage}") }
                            }
                        },
                        onDismiss = { croppingImage = null },
                    )
                } else {
                    croppingImage = null
                }
            }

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
                onReorderPage = { fromIndex, toIndex ->
                    if (fromIndex in manifest.pages.indices && toIndex in manifest.pages.indices && fromIndex != toIndex) {
                        pushUndoSnapshot()
                        val activeId = activePage.id
                        val updated = manifest.pages.toMutableList()
                        val moved = updated.removeAt(fromIndex)
                        updated.add(toIndex, moved)
                        val newActiveIdx = updated.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
                        val nextManifest = manifest.copy(pages = updated, activePageIndex = newActiveIdx)
                        manifest = nextManifest
                        persistState(nextManifest)
                    }
                },
                onAddBlankPage = { insertPagesAtPlacement(listOf(PageTemplateCatalog.createPageForTemplate(manifest.defaultTemplateId))) },
                onImportPdf = { importPdfLauncher.launch(arrayOf("application/pdf")) },
                onImportImages = { importImagesAsPagesLauncher.launch(arrayOf("image/*")) },
                onDuplicatePage = { idx ->
                    pushUndoSnapshot()
                    val original = manifest.pages[idx]
                    val copy = original.copy(id = java.util.UUID.randomUUID().toString())
                    val updated = manifest.pages.toMutableList().apply { add(idx + 1, copy) }
                    val nextManifest = manifest.copy(pages = updated, activePageIndex = idx + 1)
                    manifest = nextManifest
                    strokesByPage = strokesByPage + (copy.id to strokesByPage[original.id].orEmpty())
                    overlaysByPage = overlaysByPage + (copy.id to (overlaysByPage[original.id] ?: PageOverlayData()))
                    scope.launch {
                        runCatching { store.copyPageData(original.id, copy.id) }
                        persistState(nextManifest)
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
                    overlaysByPage = overlaysByPage - removed.id
                    scope.launch {
                        runCatching { store.deletePageData(removed.id) }
                        runCatching { searchDb.deletePage(removed.id) }
                        graphRefreshNonce++
                        persistState(nextManifest)
                    }
                },
                onRotatePage = { idx ->
                    pushUndoSnapshot()
                    val updated = manifest.pages.toMutableList()
                    val page = updated[idx]
                    updated[idx] = page.copy(rotationDegrees = (page.rotationDegrees + 90) % 360)
                    val nextManifest = manifest.copy(pages = updated)
                    manifest = nextManifest
                    persistState(nextManifest)
                },
                onToggleBookmark = { idx ->
                    pushUndoSnapshot()
                    val updated = manifest.pages.toMutableList()
                    val page = updated[idx]
                    updated[idx] = page.copy(bookmarked = !page.bookmarked)
                    val nextManifest = manifest.copy(pages = updated)
                    manifest = nextManifest
                    persistState(nextManifest)
                },
                onUndo = { performUndo() },
                onRedo = { performRedo() },
                onClose = { showPageManager = false },
            )
        }
    }
}
