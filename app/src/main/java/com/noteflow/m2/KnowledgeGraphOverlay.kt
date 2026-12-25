package com.noteflow.m2

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.hypot

@Composable
fun KnowledgeGraphOverlay(
    visible: Boolean,
    manifest: NotebookManifest,
    searchDb: SearchIndexDb,
    refreshNonce: Int,
    onJumpToPageIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    var graph by remember { mutableStateOf(KnowledgeGraphData(emptyList(), emptyList())) }
    var selectedNode by remember { mutableStateOf<KnowledgeNode?>(null) }
    var filterMode by remember { mutableStateOf("ALL") }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var canvasSize by remember { mutableStateOf(IntSize(1000, 700)) }

    LaunchedEffect(visible, refreshNonce, manifest.pages.size) {
        graph = withContext(Dispatchers.Default) {
            val records = runCatching { searchDb.getAllPages() }.getOrDefault(emptyList())
            val krgNodes = runCatching { searchDb.krgStore.getActiveNodes() }.getOrDefault(emptyList())
            val krgEdges = runCatching { searchDb.krgStore.getActiveEdges() }.getOrDefault(emptyList())
            runCatching {
                KnowledgeGraphEngine.buildGraph(manifest, records, krgNodes, krgEdges)
            }.getOrDefault(KnowledgeGraphData(emptyList(), emptyList()))
        }
    }

    val filteredEdges = remember(graph, filterMode) {
        when (filterMode) {
            "BACKLINK" -> graph.edges.filter { it.kind == GraphEdgeKind.BACKLINK }
            "TAG" -> graph.edges.filter { it.kind == GraphEdgeKind.SHARED_TAG }
            "SEMANTIC" -> graph.edges.filter { it.kind == GraphEdgeKind.SEMANTIC }
            "CONCEPT" -> graph.edges.filter { it.kind == GraphEdgeKind.CONCEPT_TRIPLE }
            else -> graph.edges
        }
    }

    Surface(
        color = Color(0xFF0A0D12),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(30f),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141923))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Default.Hub, contentDescription = null, tint = Color(0xFF39FF14))
                Text(
                    text = "Offline Knowledge Graph",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Spacer(Modifier.width(8.dp))
                listOf("ALL" to "All", "CONCEPT" to "Concepts", "BACKLINK" to "Backlinks", "TAG" to "#Tags", "SEMANTIC" to "Semantic").forEach { (key, label) ->
                    FilterChip(
                        selected = filterMode == key,
                        onClick = { filterMode = key },
                        label = { Text(label) },
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${graph.nodes.size} nodes • ${filteredEdges.size} links",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF90A4AE),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close Graph", tint = Color.White)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, gesturePan, gestureZoom, _ ->
                            zoom = (zoom * gestureZoom).coerceIn(0.45f, 3.0f)
                            pan += gesturePan
                        }
                    }
                    .pointerInput(graph, pan, zoom, canvasSize) {
                        detectTapGestures { tap ->
                            val cx = canvasSize.width / 2f + pan.x
                            val cy = canvasSize.height / 2f + pan.y
                            selectedNode = graph.nodes.minByOrNull { node ->
                                val sx = cx + node.x * zoom
                                val sy = cy + node.y * zoom
                                hypot(tap.x - sx, tap.y - sy)
                            }?.takeIf { node ->
                                val sx = cx + node.x * zoom
                                val sy = cy + node.y * zoom
                                hypot(tap.x - sx, tap.y - sy) <= 44f * zoom.coerceAtLeast(0.8f)
                            }
                        }
                    },
            ) {
                val activePageId = manifest.pages.getOrNull(manifest.activePageIndex)?.id
                val labelPaint = remember {
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        textSize = 26f
                        textAlign = Paint.Align.CENTER
                    }
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f + pan.x
                    val cy = size.height / 2f + pan.y
                    val nodeById = graph.nodes.associateBy { it.id }

                    filteredEdges.forEach { edge ->
                        val a = nodeById[edge.fromId] ?: return@forEach
                        val b = nodeById[edge.toId] ?: return@forEach
                        val p1 = Offset(cx + a.x * zoom, cy + a.y * zoom)
                        val p2 = Offset(cx + b.x * zoom, cy + b.y * zoom)
                        val (edgeColor, dash) = when (edge.kind) {
                            GraphEdgeKind.BACKLINK -> Color(0xFF39FF14) to null
                            GraphEdgeKind.SHARED_TAG -> Color(0xFFFFCA28).copy(alpha = 0.7f) to PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                            GraphEdgeKind.SEMANTIC -> Color(0xFF00E5FF).copy(alpha = 0.65f) to PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                            GraphEdgeKind.CONCEPT_TRIPLE -> Color(0xFFCE93D8).copy(alpha = 0.85f) to null
                        }
                        drawLine(
                            color = edgeColor,
                            start = p1,
                            end = p2,
                            strokeWidth = (2.5f + edge.weight * 2f) * zoom.coerceIn(0.6f, 1.6f),
                            pathEffect = dash,
                        )
                    }

                    graph.nodes.forEach { node ->
                        val pos = Offset(cx + node.x * zoom, cy + node.y * zoom)
                        val isCurrent = node.pageId != null && node.pageId == activePageId
                        val isSelected = selectedNode?.id == node.id
                        val radius = when (node.kind) {
                            GraphNodeKind.PAGE -> if (isCurrent) 28f else 22f
                            GraphNodeKind.TAG -> 17f
                            GraphNodeKind.CONCEPT -> 19f
                            GraphNodeKind.FORMULA -> 18f
                        } * zoom.coerceIn(0.65f, 1.8f)

                        val fillColor = when {
                            isCurrent -> Color(0xFF39FF14)
                            node.kind == GraphNodeKind.CONCEPT -> Color(0xFFAB47BC)
                            node.kind == GraphNodeKind.FORMULA -> Color(0xFF00E5FF)
                            node.kind == GraphNodeKind.TAG -> Color(0xFFFFB300)
                            node.latexEquations.isNotBlank() -> Color(0xFF00E5FF)
                            else -> Color(0xFF5C6BC0)
                        }

                        if (isSelected) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.3f),
                                radius = radius + 10f,
                                center = pos,
                            )
                        }
                        drawCircle(color = fillColor, radius = radius, center = pos)
                        drawContext.canvas.nativeCanvas.drawText(
                            node.label,
                            pos.x,
                            pos.y + radius + 28f,
                            labelPaint,
                        )
                    }
                }

                Surface(
                    color = Color(0xCC141923),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text("● Active / Backlink", color = Color(0xFF39FF14), style = MaterialTheme.typography.labelSmall)
                        Text("● Math / Semantic", color = Color(0xFF00E5FF), style = MaterialTheme.typography.labelSmall)
                        Text("● #Tag", color = Color(0xFFFFCA28), style = MaterialTheme.typography.labelSmall)
                        Text("● Concept", color = Color(0xFFCE93D8), style = MaterialTheme.typography.labelSmall)
                    }
                }

                selectedNode?.let { node ->
                    Surface(
                        color = Color(0xEE18202C),
                        shape = RoundedCornerShape(18.dp),
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp)
                            .fillMaxWidth(0.75f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(node.label, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                if (node.preview.isNotBlank()) {
                                    Text(
                                        node.preview.take(160),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFCFD8DC),
                                    )
                                }
                                if (node.latexEquations.isNotBlank()) {
                                    Text(
                                        "LaTeX: ${node.latexEquations.take(100)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = Color(0xFF00E5FF),
                                    )
                                }
                                if (node.tags.isNotEmpty()) {
                                    Text(
                                        node.tags.joinToString(" ") { "#$it" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFFCA28),
                                    )
                                }
                            }
                            if (node.pageIndex != null) {
                                Spacer(Modifier.width(12.dp))
                                Button(
                                    onClick = {
                                        onJumpToPageIndex(node.pageIndex)
                                        onDismiss()
                                    },
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Page")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
