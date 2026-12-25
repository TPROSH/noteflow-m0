package com.noteflow.m2

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

@Composable
fun ImageCropDialog(
    bitmap: Bitmap,
    onConfirmCrop: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var left by remember { mutableFloatStateOf(0.05f) }
    var right by remember { mutableFloatStateOf(0.95f) }
    var top by remember { mutableFloatStateOf(0.05f) }
    var bottom by remember { mutableFloatStateOf(0.95f) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Crop Image", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio((bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)).coerceIn(0.6f, 1.8f))
                        .background(Color.Black),
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Crop preview",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val lPx = left * size.width
                        val rPx = right * size.width
                        val tPx = top * size.height
                        val bPx = bottom * size.height
                        val scrim = Color.Black.copy(alpha = 0.55f)
                        drawRect(scrim, Offset.Zero, Size(size.width, tPx))
                        drawRect(scrim, Offset(0f, bPx), Size(size.width, size.height - bPx))
                        drawRect(scrim, Offset(0f, tPx), Size(lPx, bPx - tPx))
                        drawRect(scrim, Offset(rPx, tPx), Size(size.width - rPx, bPx - tPx))
                        drawRect(
                            color = Color(0xFF39FF14),
                            topLeft = Offset(lPx, tPx),
                            size = Size((rPx - lPx).coerceAtLeast(1f), (bPx - tPx).coerceAtLeast(1f)),
                            style = Stroke(width = 3f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Left / Right edges", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Slider(
                        value = left,
                        onValueChange = { left = it.coerceAtMost(right - 0.1f) },
                        valueRange = 0f..0.85f,
                        modifier = Modifier.weight(1f),
                    )
                    Slider(
                        value = right,
                        onValueChange = { right = it.coerceAtLeast(left + 0.1f) },
                        valueRange = 0.15f..1f,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text("Top / Bottom edges", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Slider(
                        value = top,
                        onValueChange = { top = it.coerceAtMost(bottom - 0.1f) },
                        valueRange = 0f..0.85f,
                        modifier = Modifier.weight(1f),
                    )
                    Slider(
                        value = bottom,
                        onValueChange = { bottom = it.coerceAtLeast(top + 0.1f) },
                        valueRange = 0.15f..1f,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { onConfirmCrop(left, top, right, bottom) }) { Text("Apply Crop") }
                }
            }
        }
    }
}
