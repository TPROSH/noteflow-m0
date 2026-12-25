package com.noteflow.m2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.ink.strokes.Stroke
import kotlinx.coroutines.launch

@Composable
fun SearchAndOcrDialog(
    initialTab: Int,
    activePage: NotebookPage,
    activePageIndex: Int,
    activePageStrokes: List<Stroke>,
    activePageShapes: List<CanvasShape>,
    searchDb: SearchIndexDb,
    ocrEngine: OfflineOcrEngine,
    notebookPageIds: Set<String> = emptySet(),
    onJumpToPageId: (String) -> Unit,
    onImportOnnxModel: () -> Unit,
    onSavedIndex: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var searchHits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }

    var pageTitle by remember { mutableStateOf(activePage.label) }
    var recognizedText by remember { mutableStateOf("") }
    var latexText by remember { mutableStateOf("") }
    var tagsText by remember { mutableStateOf("") }
    var scanStatus by remember { mutableStateOf(ocrEngine.activeEngineLabel()) }

    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(activePage.id) {
        val existing = runCatching { searchDb.getPage(activePage.id) }.getOrNull()
        if (existing != null) {
            pageTitle = existing.title
            recognizedText = existing.recognizedText
            latexText = existing.latexEquations
            tagsText = existing.tags.joinToString(" ") { "#$it" }
        } else {
            pageTitle = activePage.label
            recognizedText = ""
            latexText = ""
            tagsText = ""
        }
    }

    LaunchedEffect(searchQuery, selectedTab, notebookPageIds) {
        if (selectedTab == 0) {
            val allHits = runCatching { searchDb.search(searchQuery) }.getOrDefault(emptyList())
            searchHits = if (notebookPageIds.isEmpty()) allHits else allHits.filter { it.pageId in notebookPageIds }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 10.dp,
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 520.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Search") },
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        leadingIcon = { Icon(Icons.Default.Functions, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("OCR & Math LaTeX") },
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Close") }
                }

                HorizontalDivider()

                if (selectedTab == 0) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search handwriting, LaTeX, or #tags (offline)") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (searchHits.isEmpty()) {
                        Text(
                            text = if (searchQuery.isBlank()) {
                                "No pages indexed yet. Switch to 'OCR & Math LaTeX' to scan or tag your current page."
                            } else {
                                "No matches found for \"$searchQuery\"."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(searchHits, key = { it.pageId }) { hit ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    tonalElevation = 3.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onJumpToPageId(hit.pageId)
                                            onDismiss()
                                        },
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "Page ${hit.pageNumber} — ${hit.title}",
                                                style = MaterialTheme.typography.titleSmall,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (hit.tags.isNotEmpty()) {
                                                Text(
                                                    text = hit.tags.take(3).joinToString(" ") { "#$it" },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFF39FF14),
                                                )
                                            }
                                        }
                                        if (hit.snippet.isNotBlank()) {
                                            Text(
                                                text = hit.snippet,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (hit.latexEquations.isNotBlank()) {
                                            Text(
                                                text = "LaTeX: ${hit.latexEquations.take(90)}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                color = Color(0xFF00E5FF),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 430.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Page ${activePageIndex + 1} • $scanStatus",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val res = ocrEngine.analyzePageInk(activePageStrokes, activePageShapes)
                                    scanStatus = "${res.engineLabel} (${res.lineCount} lines, ${res.mathRegionCount} math)"
                                    if (recognizedText.isBlank() && res.summaryText.isNotBlank()) {
                                        recognizedText = res.summaryText
                                    }
                                    if (latexText.isBlank() && res.latexCandidate.isNotBlank()) {
                                        latexText = res.latexCandidate
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan Page Ink")
                            }
                            OutlinedButton(
                                onClick = {
                                    val src = latexText.ifBlank { recognizedText }
                                    latexText = OfflineOcrEngine.convertPlainMathToLatex(src)
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Functions, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("To LaTeX")
                            }
                        }

                        OutlinedTextField(
                            value = pageTitle,
                            onValueChange = { pageTitle = it },
                            label = { Text("Page Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = recognizedText,
                            onValueChange = { recognizedText = it },
                            label = { Text("Recognized Text / Notes (supports #tags & [[Page 2]] links)") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = latexText,
                            onValueChange = { latexText = it },
                            label = { Text("LaTeX Equations (e.g. \\frac{a}{b} = \\theta^2)") },
                            trailingIcon = {
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(latexText)) },
                                    enabled = latexText.isNotBlank(),
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy LaTeX")
                                }
                            },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = tagsText,
                            onValueChange = { tagsText = it },
                            label = { Text("Tags (e.g. #control #rl #gate2027)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onImportOnnxModel,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Load .onnx Model")
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        val combinedTags = (
                                            OfflineOcrEngine.extractTags("$tagsText $recognizedText") +
                                                tagsText.split(Regex("[,\\s]+")).map { it.removePrefix("#").trim().lowercase() }
                                            ).filter { it.isNotBlank() }.distinct()
                                        val links = OfflineOcrEngine.extractBacklinks(recognizedText)
                                        searchDb.upsertPage(
                                            PageIndexRecord(
                                                pageId = activePage.id,
                                                pageNumber = activePageIndex + 1,
                                                title = pageTitle.ifBlank { activePage.label },
                                                recognizedText = recognizedText,
                                                latexEquations = latexText,
                                                tags = combinedTags,
                                                backlinks = links,
                                                updatedAtMs = System.currentTimeMillis(),
                                            ),
                                        )
                                        onSavedIndex()
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save to Index")
                            }
                        }
                    }
                }
            }
        }
    }
}
