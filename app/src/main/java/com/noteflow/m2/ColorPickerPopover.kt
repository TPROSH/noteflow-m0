package com.noteflow.m2

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush as ComposeBrush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val GRID_SWATCHES: List<Int> = listOf(
    0xFFFFFFFF.toInt(), 0xFFD1D5DB.toInt(), 0xFF9CA3AF.toInt(), 0xFF6B7280.toInt(), 0xFF374151.toInt(), 0xFF000000.toInt(),
    0xFF39FF14.toInt(), 0xFF00E5FF.toInt(), 0xFFFFEA00.toInt(), 0xFFFF9100.toInt(), 0xFFFF1744.toInt(), 0xFFD500F9.toInt(),
    0xFF1E88E5.toInt(), 0xFF1A237E.toInt(), 0xFF00897B.toInt(), 0xFF43A047.toInt(), 0xFFF4511E.toInt(), 0xFFE91E63.toInt(),
    0xFFB9F6CA.toInt(), 0xFF80D8FF.toInt(), 0xFFFFFF8D.toInt(), 0xFFFFD180.toInt(), 0xFFFF8A80.toInt(), 0xFFEA80FC.toInt(),
)

@Composable
fun SharedGridSpectrumColorPicker(
    selectedColorArgb: Int,
    onColorSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickerTab by remember { mutableIntStateOf(0) }

    val initialHsv = remember(selectedColorArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(selectedColorArgb, it) }
    }
    var hue by remember(selectedColorArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(selectedColorArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(selectedColorArgb) { mutableFloatStateOf(initialHsv[2]) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Color",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = pickerTab == 0,
                onClick = { pickerTab = 0 },
                leadingIcon = { Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Grid") },
            )
            FilterChip(
                selected = pickerTab == 1,
                onClick = { pickerTab = 1 },
                leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Spectrum") },
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (pickerTab == 0) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GRID_SWATCHES.chunked(6).forEach { rowColors ->
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        rowColors.forEach { argb ->
                            val isSelected = argb == selectedColorArgb
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.45f),
                                        shape = CircleShape,
                                    )
                                    .clickable { onColorSelected(argb) },
                            ) {
                                if (isSelected) {
                                    val luma = 0.299f * AndroidColor.red(argb) +
                                        0.587f * AndroidColor.green(argb) +
                                        0.114f * AndroidColor.blue(argb)
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = if (luma > 160f) Color.Black else Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val pureHueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))

            fun emitHsv(h: Float, s: Float, v: Float) {
                hue = h.coerceIn(0f, 360f)
                sat = s.coerceIn(0f, 1f)
                value = v.coerceIn(0f, 1f)
                onColorSelected(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .pointerInput(hue) {
                        detectTapGestures { offset ->
                            val s = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = (1f - offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            emitHsv(hue, s, v)
                        }
                    }
                    .pointerInput(hue) {
                        detectDragGestures { change, _ ->
                            val s = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = (1f - change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            emitHsv(hue, s, v)
                            change.consume()
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(brush = ComposeBrush.horizontalGradient(listOf(Color.White, pureHueColor)))
                    drawRect(brush = ComposeBrush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val cx = sat * size.width
                    val cy = (1f - value) * size.height
                    drawCircle(color = Color.White, radius = 10f, center = Offset(cx, cy), style = ComposeStroke(width = 3f))
                    drawCircle(color = Color.Black, radius = 12f, center = Offset(cx, cy), style = ComposeStroke(width = 1.5f))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val rainbowColors = remember {
                listOf(
                    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
                    Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .pointerInput(sat, value) {
                        detectTapGestures { offset ->
                            val h = (offset.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            emitHsv(h, sat, value)
                        }
                    }
                    .pointerInput(sat, value) {
                        detectDragGestures { change, _ ->
                            val h = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            emitHsv(h, sat, value)
                            change.consume()
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRoundRect(
                        brush = ComposeBrush.horizontalGradient(rainbowColors),
                        cornerRadius = CornerRadius(24f, 24f),
                    )
                    val hx = (hue / 360f) * size.width
                    drawCircle(
                        color = Color.White,
                        radius = size.height * 0.45f,
                        center = Offset(hx, size.height / 2f),
                        style = ComposeStroke(width = 3.5f),
                    )
                }
            }
        }
    }
}

@Composable
fun RecolorSelectionDialog(
    initialColorArgb: Int,
    onColorChosen: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.width(340.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Recolor Selection", style = MaterialTheme.typography.titleMedium)
                SharedGridSpectrumColorPicker(
                    selectedColorArgb = initialColorArgb,
                    onColorSelected = { argb ->
                        onColorChosen(argb)
                        onDismiss()
                    },
                )
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    }
}

@Composable
fun SelectionThicknessDialog(
    initialThickness: Float,
    onThicknessChosen: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by remember { mutableFloatStateOf(initialThickness.coerceIn(1f, 30f)) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 10.dp,
            modifier = Modifier.width(340.dp),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Selection Thickness", style = MaterialTheme.typography.titleMedium)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                        val y = size.height / 2f
                        drawLine(
                            color = Color(0xFF39FF14),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = chosen.coerceIn(1f, 30f),
                            cap = StrokeCap.Round,
                        )
                    }
                }

                ThicknessControlRow(
                    label = "Thickness",
                    value = chosen,
                    range = 1f..30f,
                    onValueChange = { chosen = it },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onThicknessChosen(chosen)
                            onDismiss()
                        },
                    ) { Text("Apply") }
                }
            }
        }
    }
}

@Composable
fun ToolSettingsPopoverOverlay(
    visible: Boolean,
    activeTool: ActiveTool,
    penSettings: PenSettings,
    highlighterSettings: HighlighterSettings,
    laserSettings: LaserSettings,
    onPenSettingsChange: (PenSettings) -> Unit,
    onHighlighterSettingsChange: (HighlighterSettings) -> Unit,
    onLaserSettingsChange: (LaserSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.94f, animationSpec = tween(160)),
        exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.95f, animationSpec = tween(120)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.25f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Card(
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                modifier = Modifier
                    .padding(top = 68.dp, start = 16.dp, end = 16.dp, bottom = 24.dp)
                    .width(340.dp)
                    .clickable(enabled = false) {},
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (activeTool) {
                        ActiveTool.PEN -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF0D0D0D),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val path = Path()
                                    val steps = 48
                                    for (i in 0..steps) {
                                        val t = i / steps.toFloat()
                                        val x = 24f + t * (size.width - 48f)
                                        val y = size.height / 2f + sin(t * 2f * PI.toFloat()) * (size.height * 0.26f)
                                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = path,
                                        color = Color(penSettings.colorArgb),
                                        style = ComposeStroke(
                                            width = penSettings.thickness.coerceIn(2f, 26f),
                                            cap = StrokeCap.Round,
                                            pathEffect = if (penSettings.lineStyle == LineStyle.DASHED) {
                                                PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                                            } else {
                                                null
                                            },
                                        ),
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                PenBrushKind.entries.forEach { kind ->
                                    FilterChip(
                                        selected = penSettings.brushKind == kind,
                                        onClick = { onPenSettingsChange(penSettings.copy(brushKind = kind)) },
                                        label = { Text(kind.label) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Line type", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                LineStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = penSettings.lineStyle == style,
                                        onClick = { onPenSettingsChange(penSettings.copy(lineStyle = style)) },
                                        label = { Text(style.label) },
                                    )
                                }
                            }

                            Text(
                                text = penSettings.brushKind.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            ThicknessControlRow(
                                label = "Thickness",
                                value = penSettings.thickness,
                                range = 1f..32f,
                                onValueChange = { onPenSettingsChange(penSettings.copy(thickness = it)) },
                            )

                            if (penSettings.brushKind == PenBrushKind.FOUNTAIN || penSettings.brushKind == PenBrushKind.CALLIGRAPHY) {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Pressure sensitivity", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                        Text(
                                            text = "${(penSettings.pressureSensitivity * 100f).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Slider(
                                        value = penSettings.pressureSensitivity,
                                        onValueChange = { onPenSettingsChange(penSettings.copy(pressureSensitivity = it.coerceIn(0f, 1f))) },
                                        valueRange = 0f..1f,
                                    )
                                }
                            }

                            if (penSettings.brushKind == PenBrushKind.CALLIGRAPHY) {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Tip flatness", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                        Text(
                                            text = "${(penSettings.tipFlatness * 100f).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Slider(
                                        value = penSettings.tipFlatness,
                                        onValueChange = { onPenSettingsChange(penSettings.copy(tipFlatness = it.coerceIn(0.15f, 0.95f))) },
                                        valueRange = 0.15f..0.95f,
                                    )
                                }
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Nib angle", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                        Text(
                                            text = "${penSettings.nibAngleDeg.toInt()}°",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Slider(
                                        value = penSettings.nibAngleDeg,
                                        onValueChange = { onPenSettingsChange(penSettings.copy(nibAngleDeg = it.coerceIn(0f, 90f))) },
                                        valueRange = 0f..90f,
                                    )
                                }
                            }

                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Stabilization (One Euro)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    Text(
                                        text = if (penSettings.stabilization == 0) "0% (Raw 144Hz)" else "${penSettings.stabilization}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Slider(
                                    value = penSettings.stabilization.toFloat(),
                                    onValueChange = { onPenSettingsChange(penSettings.copy(stabilization = it.toInt())) },
                                    valueRange = 0f..100f,
                                )
                            }

                            HorizontalDivider()

                            CompactSwitchRow(
                                title = "Hold to draw shape",
                                checked = penSettings.holdToDrawShape,
                                onCheckedChange = { onPenSettingsChange(penSettings.copy(holdToDrawShape = it)) },
                            )
                            CompactSwitchRow(
                                title = "Scribble to erase",
                                checked = penSettings.scribbleToErase,
                                onCheckedChange = { onPenSettingsChange(penSettings.copy(scribbleToErase = it)) },
                            )
                            CompactSwitchRow(
                                title = "Circle to lasso",
                                checked = penSettings.circleToLasso,
                                onCheckedChange = { onPenSettingsChange(penSettings.copy(circleToLasso = it)) },
                            )

                            HorizontalDivider()

                            SharedGridSpectrumColorPicker(
                                selectedColorArgb = penSettings.colorArgb,
                                onColorSelected = { onPenSettingsChange(penSettings.copy(colorArgb = it)) },
                            )
                        }

                        ActiveTool.HIGHLIGHTER -> {
                            Text("Highlighter Settings", style = MaterialTheme.typography.titleMedium)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF0D0D0D),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawLine(
                                        color = Color(highlighterSettings.colorArgb).copy(alpha = 0.50f),
                                        start = Offset(24f, size.height / 2f),
                                        end = Offset(size.width - 24f, size.height / 2f),
                                        strokeWidth = highlighterSettings.thickness.coerceIn(10f, 34f),
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                            ThicknessControlRow(
                                label = "Width",
                                value = highlighterSettings.thickness,
                                range = 10f..56f,
                                onValueChange = { onHighlighterSettingsChange(highlighterSettings.copy(thickness = it)) },
                            )
                            HorizontalDivider()
                            SharedGridSpectrumColorPicker(
                                selectedColorArgb = highlighterSettings.colorArgb,
                                onColorSelected = { onHighlighterSettingsChange(highlighterSettings.copy(colorArgb = it)) },
                            )
                        }

                        ActiveTool.LASER -> {
                            Text("Smooth Fading Laser", style = MaterialTheme.typography.titleMedium)
                            ThicknessControlRow(
                                label = "Beam size",
                                value = laserSettings.thickness,
                                range = 4f..24f,
                                onValueChange = { onLaserSettingsChange(laserSettings.copy(thickness = it)) },
                            )
                            // Configurable 0s to 10s vanish delay
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Vanish delay", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    val secs = (laserSettings.fadeDelaySeconds * 2f).roundToInt() / 2f
                                    Text(
                                        text = if (secs == 0f) "0s (instant fade)" else "${secs}s",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Slider(
                                    value = laserSettings.fadeDelaySeconds,
                                    onValueChange = { raw ->
                                        val snapped = (raw * 2f).roundToInt() / 2f
                                        onLaserSettingsChange(laserSettings.copy(fadeDelaySeconds = snapped.coerceIn(0f, 10f)))
                                    },
                                    valueRange = 0f..10f,
                                    steps = 19,
                                )
                            }
                            HorizontalDivider()
                            SharedGridSpectrumColorPicker(
                                selectedColorArgb = laserSettings.colorArgb,
                                onColorSelected = { onLaserSettingsChange(laserSettings.copy(colorArgb = it)) },
                            )
                        }

                        else -> {
                            Text("Select Pen, Highlighter, or Laser to customize.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThicknessControlRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            IconButton(
                onClick = { onValueChange((value - 1f).coerceIn(range.start, range.endInclusive)) },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
            }
            Text(
                text = "${value.toInt()} px",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            IconButton(
                onClick = { onValueChange((value + 1f).coerceIn(range.start, range.endInclusive)) },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
        )
    }
}

@Composable
private fun CompactSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
