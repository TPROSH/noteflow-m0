package com.noteflow.m0

import android.graphics.Matrix as AndroidMatrix
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withSave
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import kotlinx.coroutines.launch

@Composable
fun M0CanvasScreen(
    stylusOnlyMode: Boolean,
    onStylusOnlyToggle: (Boolean) -> Unit,
    onCanvasTopYChanged: (Float) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pdfLoader = remember { PdfPageLoader(context) }
    DisposableEffect(Unit) {
        onDispose { pdfLoader.close() }
    }

    var renderedPage by remember { mutableStateOf<RenderedPdfPage?>(null) }
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf("Blank paper (tap Open PDF to test your 2027 Planner)") }

    // M0 strokes in memory (M1 adds autosave + undo/redo)
    var finishedStrokes by remember { mutableStateOf<List<Stroke>>(emptyList()) }
    var pendingStrokes by remember { mutableStateOf<List<Stroke>>(emptyList()) }

    // Anti-flicker synchronous handoff from wet ink to dry ink
    SideEffect {
        if (pendingStrokes.isNotEmpty()) {
            pendingStrokes = if (finishedStrokes.isEmpty()) {
                emptyList()
            } else {
                pendingStrokes.filter { pending -> finishedStrokes.none { it === pending } }
            }
        }
    }

    val strokesToDraw = remember(finishedStrokes, pendingStrokes) {
        if (pendingStrokes.isEmpty()) {
            finishedStrokes
        } else {
            finishedStrokes + pendingStrokes.filter { pending -> finishedStrokes.none { it === pending } }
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

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val count = pdfLoader.open(uri)
                    totalPages = count
                    currentPageIndex = 0
                    finishedStrokes = emptyList()
                    pendingStrokes = emptyList()
                    renderedPage = pdfLoader.renderPage(0)
                    statusMessage = "Loaded PDF ($count pages)"
                }.onFailure { err ->
                    statusMessage = "PDF error: ${err.localizedMessage}"
                }
            }
        }
    }

    fun loadPage(newIndex: Int) {
        if (totalPages <= 0) return
        val clamped = newIndex.coerceIn(0, totalPages - 1)
        scope.launch {
            renderedPage = pdfLoader.renderPage(clamped)
            currentPageIndex = clamped
            finishedStrokes = emptyList()
            pendingStrokes = emptyList()
        }
    }

    val usedRamMb = remember(finishedStrokes.size, currentPageIndex, renderedPage) {
        val rt = Runtime.getRuntime()
        ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFECEFF1))
            .statusBarsPadding(),
    ) {
        // Top Toolbar (always accepts finger taps even when Stylus-Only is ON)
        Surface(
            tonalElevation = 3.dp,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }) {
                        Text("Open PDF")
                    }

                    if (totalPages > 0) {
                        OutlinedButton(
                            onClick = { loadPage(currentPageIndex - 1) },
                            enabled = currentPageIndex > 0,
                        ) {
                            Text("Prev")
                        }
                        Text(
                            text = "${currentPageIndex + 1} / $totalPages",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        OutlinedButton(
                            onClick = { loadPage(currentPageIndex + 1) },
                            enabled = currentPageIndex < totalPages - 1,
                        ) {
                            Text("Next")
                        }
                    }

                    FilterChip(
                        selected = stylusOnlyMode,
                        onClick = { onStylusOnlyToggle(!stylusOnlyMode) },
                        label = {
                            Text(if (stylusOnlyMode) "Palm Reject: ON" else "Palm Reject: OFF")
                        },
                    )

                    OutlinedButton(
                        onClick = {
                            finishedStrokes = emptyList()
                            pendingStrokes = emptyList()
                        },
                    ) {
                        Text("Clear")
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Text(
                        text = "API ${Build.VERSION.SDK_INT} | Strokes: ${strokesToDraw.size} | " +
                            "Links: ${renderedPage?.gotoLinkCount ?: 0} | Heap: ${usedRamMb}MB",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Drawing Area (Jetpack Ink 1.0.0 Wet + Dry layers over PDF/Paper)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    onCanvasTopYChanged(coords.positionInWindow().y)
                }
                .background(Color(0xFFCFD8DC)),
            contentAlignment = Alignment.Center,
        ) {
            val page = renderedPage
            if (page != null) {
                Image(
                    bitmap = page.bitmap.asImageBitmap(),
                    contentDescription = "PDF Page ${page.pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Default ruled starter paper so you can test stylus lag immediately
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
            }

            // Layer 2: Ultra-low-latency Wet Ink (Jetpack Ink 1.0.0)
            InProgressStrokes(
                defaultBrush = defaultBrush,
                nextBrush = { defaultBrush },
                onStrokesFinished = { newStrokes ->
                    pendingStrokes = pendingStrokes + newStrokes
                    finishedStrokes = finishedStrokes + newStrokes
                },
            )
        }
    }
}
