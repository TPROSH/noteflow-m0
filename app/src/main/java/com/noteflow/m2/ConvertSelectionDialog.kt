package com.noteflow.m2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt

/**
 * In-Selection "To Text" & "To Math" Conversion Dialog with 20 Offline Fonts.
 * Supports English, Math symbols, ASCII characters, and $ currency (no Hindi).
 */
@Composable
fun ConvertSelectionDialog(
    initialModeMath: Boolean,
    initialText: String,
    initialFontId: String,
    initialColorArgb: Int,
    initialFontSizePx: Float,
    hasSelectedStrokes: Boolean,
    strokeSummaryHint: String,
    onRecognizeStrokes: (suspend () -> HandwritingOcrResult)? = null,
    onConfirm: (
        displayText: String,
        isMath: Boolean,
        latexSource: String,
        fontId: String,
        fontSizePx: Float,
        colorArgb: Int,
        replaceSelectedStrokes: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var isMathMode by remember { mutableStateOf(initialModeMath) }
    var rawInput by remember { mutableStateOf(initialText) }
    var selectedFontId by remember {
        mutableStateOf(
            if (initialFontId.isNotBlank()) initialFontId
            else if (initialModeMath) "math_serif_italic" else "hw_neat",
        )
    }
    var fontFilter by remember { mutableStateOf("ALL") }
    var fontSizePx by remember { mutableFloatStateOf(initialFontSizePx.coerceIn(22f, 96f)) }
    var colorArgb by remember { mutableIntStateOf(initialColorArgb) }
    var replaceStrokes by remember { mutableStateOf(hasSelectedStrokes) }
    var isRecognizing by remember { mutableStateOf(false) }
    var ocrStatusText by remember { mutableStateOf(strokeSummaryHint) }
    var ocrCandidates by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(hasSelectedStrokes, onRecognizeStrokes) {
        if (hasSelectedStrokes && onRecognizeStrokes != null && rawInput.isBlank()) {
            isRecognizing = true
            ocrStatusText = "Recognizing handwriting offline..."
            val res = runCatching { onRecognizeStrokes() }.getOrNull()
            isRecognizing = false
            if (res != null) {
                ocrStatusText = res.statusMessage
                ocrCandidates = res.candidates
                if (res.bestText.isNotBlank() && rawInput.isBlank()) {
                    rawInput = res.bestText
                }
            }
        }
    }

    val activeFont = remember(selectedFontId) { FontCatalog.byId(selectedFontId) }
    val previewDisplayText = remember(rawInput, isMathMode) {
        if (isMathMode) FontCatalog.formatPrettyMathDisplay(rawInput) else rawInput
    }
    val latexSource = remember(rawInput, isMathMode) {
        if (isMathMode) OfflineOcrEngine.convertPlainMathToLatex(rawInput) else ""
    }

    val quickColors = remember {
        listOf(
            0xFF39FF14.toInt(),
            0xFFFFFFFF.toInt(),
            0xFF00E5FF.toInt(),
            0xFFFFEB3B.toInt(),
            0xFFFF5252.toInt(),
            0xFF111827.toInt(),
            0xFF2563EB.toInt(),
            0xFF9333EA.toInt(),
        )
    }

    val quickSymbols = remember(isMathMode) {
        if (isMathMode) {
            listOf("=", "+", "-", "×", "÷", "/", "^2", "√()", "π", "θ", "∫", "∑", "≤", "≥", "≠", "±", "→", "$")
        } else {
            listOf("$", "%", "#", "@", "&", "-", ":", "(", ")", "[", "]", "/", "=", "+", "→")
        }
    }

    val filteredFonts = remember(fontFilter) {
        when (fontFilter) {
            "HW" -> FontCatalog.allFonts.filter { it.category == FontCategory.HANDWRITING }
            "CLEAN" -> FontCatalog.allFonts.filter { it.category == FontCategory.CLEAN_MATH }
            else -> FontCatalog.allFonts
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 10.dp,
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 560.dp),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !isMathMode,
                        onClick = {
                            isMathMode = false
                            if (selectedFontId == "math_serif_italic") selectedFontId = "hw_neat"
                        },
                        leadingIcon = { Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("To Text") },
                    )
                    FilterChip(
                        selected = isMathMode,
                        onClick = {
                            isMathMode = true
                            if (selectedFontId == "hw_neat") selectedFontId = "math_serif_italic"
                        },
                        leadingIcon = { Icon(Icons.Default.Functions, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("To Math") },
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                if (ocrStatusText.isNotBlank()) {
                    Text(
                        text = ocrStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRecognizing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (ocrCandidates.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        ocrCandidates.forEach { cand ->
                            FilterChip(
                                selected = rawInput == cand,
                                onClick = { rawInput = cand },
                                label = { Text(cand) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it },
                    label = {
                        Text(
                            if (isMathMode) {
                                "Math / Mixed Text (e.g., Total = $45, x^2 + sqrt(y)/2)"
                            } else {
                                "English Text, Numbers, ASCII & $ (e.g., Roshan - $250 #1)"
                            },
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                // 1-Tap Math & ASCII / $ quick insert chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    quickSymbols.forEach { sym ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            tonalElevation = 3.dp,
                            modifier = Modifier.clickable { rawInput += sym },
                        ) {
                            Text(
                                text = sym,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                // Live Preview Box
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0E1420),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Preview • ${activeFont.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                        Text(
                            text = previewDisplayText.ifBlank {
                                if (isMathMode) "y = mx + c   |   ∫ x² dx   |   $99.50" else "Student Notes — English, 123 & $!"
                            },
                            color = Color(colorArgb),
                            fontSize = (fontSizePx * 0.58f).coerceIn(14f, 34f).sp,
                            fontFamily = activeFont.toComposeFontFamily(),
                            fontWeight = activeFont.toComposeWeight(),
                            fontStyle = activeFont.toComposeStyle(),
                        )
                        if (isMathMode && latexSource.isNotBlank()) {
                            Text(
                                text = "LaTeX: $latexSource",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFF00E5FF),
                            )
                        }
                    }
                }

                // Size & Color row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Size ${fontSizePx.roundToInt()}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.width(56.dp),
                    )
                    Slider(
                        value = fontSizePx,
                        onValueChange = { fontSizePx = it },
                        valueRange = 22f..96f,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        quickColors.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(
                                        width = if (colorArgb == c) 2.5.dp else 1.dp,
                                        color = if (colorArgb == c) Color(0xFF00E5FF) else Color.Gray,
                                        shape = CircleShape,
                                    )
                                    .clickable { colorArgb = c },
                            )
                        }
                    }
                }

                HorizontalDivider()

                // 20-Font Picker Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("20 Offline Fonts:", style = MaterialTheme.typography.labelLarge)
                    FilterChip(
                        selected = fontFilter == "ALL",
                        onClick = { fontFilter = "ALL" },
                        label = { Text("All (20)") },
                    )
                    FilterChip(
                        selected = fontFilter == "HW",
                        onClick = { fontFilter = "HW" },
                        label = { Text("Handwriting (10)") },
                    )
                    FilterChip(
                        selected = fontFilter == "CLEAN",
                        onClick = { fontFilter = "CLEAN" },
                        label = { Text("Clean & Math (10)") },
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 175.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filteredFonts, key = { it.id }) { spec ->
                        val isPicked = spec.id == selectedFontId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            tonalElevation = if (isPicked) 6.dp else 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isPicked) 1.5.dp else 0.dp,
                                    color = if (isPicked) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { selectedFontId = spec.id },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Column {
                                    Text(
                                        text = spec.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isPicked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = spec.samplePreview,
                                        fontFamily = spec.toComposeFontFamily(),
                                        fontWeight = spec.toComposeWeight(),
                                        fontStyle = spec.toComposeStyle(),
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (isPicked) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (hasSelectedStrokes) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { replaceStrokes = !replaceStrokes },
                        ) {
                            Checkbox(
                                checked = replaceStrokes,
                                onCheckedChange = { replaceStrokes = it },
                            )
                            Text("Replace selected ink", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Spacer(Modifier.width(4.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        Button(
                            enabled = rawInput.isNotBlank(),
                            onClick = {
                                val finalDisplay = if (isMathMode) {
                                    FontCatalog.formatPrettyMathDisplay(rawInput)
                                } else {
                                    rawInput.trim()
                                }
                                onConfirm(
                                    finalDisplay,
                                    isMathMode,
                                    latexSource,
                                    selectedFontId,
                                    fontSizePx,
                                    colorArgb,
                                    replaceStrokes && hasSelectedStrokes,
                                )
                            },
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isMathMode) "Place Math" else "Place Text")
                        }
                    }
                }
            }
        }
    }
}
