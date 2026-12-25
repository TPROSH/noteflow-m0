package com.noteflow.m2

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PageTemplateSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val assetPath: String?, // null = built-in Ruled Paper
)

object PageTemplateCatalog {

    const val DEFAULT_RULED_ID = "ruled_default"

    val allTemplates: List<PageTemplateSpec> = listOf(
        PageTemplateSpec(
            id = DEFAULT_RULED_ID,
            name = "Classic Ruled",
            subtitle = "Built-in lined paper",
            assetPath = null,
        ),
        PageTemplateSpec(
            id = "lecture_notes_lines",
            name = "Lecture Notes",
            subtitle = "Subject, Important & lines",
            assetPath = "page_templates/lecture_notes_lines.webp",
        ),
        PageTemplateSpec(
            id = "two_col_lines",
            name = "2-Column Lines",
            subtitle = "Equations box + split lines",
            assetPath = "page_templates/two_col_lines.webp",
        ),
        PageTemplateSpec(
            id = "old_school_grid",
            name = "Old School Grid",
            subtitle = "Equations box + 2-col grid",
            assetPath = "page_templates/old_school_grid.webp",
        ),
        PageTemplateSpec(
            id = "study_guide_goals",
            name = "Study Guide Goals",
            subtitle = "SMART goals + Key Terms",
            assetPath = "page_templates/study_guide_goals.webp",
        ),
        PageTemplateSpec(
            id = "daily_tasks",
            name = "Weekly Daily Tasks",
            subtitle = "Mon-Sun checklist cards",
            assetPath = "page_templates/daily_tasks.webp",
        ),
        PageTemplateSpec(
            id = "spiral_ruled",
            name = "Spiral Notebook",
            subtitle = "Spiral college-ruled paper",
            assetPath = "page_templates/spiral_ruled.webp",
        ),
        PageTemplateSpec(
            id = "loose_leaf",
            name = "3-Hole Loose Leaf",
            subtitle = "Classic red-margin sheet",
            assetPath = "page_templates/loose_leaf.webp",
        ),
        PageTemplateSpec(
            id = "six_card_pastel",
            name = "6-Card Pastel",
            subtitle = "6 lined summary cards",
            assetPath = "page_templates/six_card_pastel.webp",
        ),
        PageTemplateSpec(
            id = "sage_green",
            name = "Sage Green Notes",
            subtitle = "Botanical frame blank",
            assetPath = "page_templates/sage_green.webp",
        ),
        PageTemplateSpec(
            id = "warm_cream",
            name = "Warm Cream Paper",
            subtitle = "Clean textured blank",
            assetPath = "page_templates/warm_cream.webp",
        ),
    )

    private val thumbCache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun byId(id: String): PageTemplateSpec =
        allTemplates.firstOrNull { it.id == id } ?: allTemplates.first()

    fun createPageForTemplate(templateId: String): NotebookPage {
        val spec = byId(templateId)
        return if (spec.assetPath == null) {
            NotebookPage(
                kind = PageKind.BLANK_RULED,
                label = "Ruled Page",
            )
        } else {
            NotebookPage(
                kind = PageKind.TEMPLATE_PAGE,
                sourceAssetName = spec.assetPath,
                label = spec.name,
            )
        }
    }

    fun decodeAssetBitmap(context: Context, assetPath: String, sampleSize: Int = 1): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.assets.open(assetPath).use { input ->
                BitmapFactory.decodeStream(input, null, opts)
            }
        }.getOrNull()
    }

    suspend fun loadThumbnail(context: Context, assetPath: String): Bitmap? = withContext(Dispatchers.IO) {
        thumbCache.get(assetPath)?.let { if (!it.isRecycled) return@withContext it }
        val bmp = decodeAssetBitmap(context, assetPath, sampleSize = 4)
        if (bmp != null) thumbCache.put(assetPath, bmp)
        bmp
    }
}

@Composable
fun TemplatePickerGrid(
    selectedTemplateId: String,
    onSelectTemplate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        items(PageTemplateCatalog.allTemplates, key = { it.id }) { spec ->
            val isSelected = spec.id == selectedTemplateId
            var thumb by remember(spec.assetPath) { mutableStateOf<Bitmap?>(null) }

            LaunchedEffect(spec.assetPath) {
                val path = spec.assetPath
                if (path != null) {
                    thumb = PageTemplateCatalog.loadThumbnail(context, path)
                }
            }

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) Color(0xFF1C2D22) else Color(0xFF151C2B),
                ),
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) Color(0xFF39FF14) else Color(0xFF2D3A52),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTemplate(spec.id) },
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.76f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF8FAFC)),
                    ) {
                        val bmp = thumb
                        if (bmp != null && !bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = spec.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    Icons.Default.Description,
                                    contentDescription = null,
                                    tint = Color(0xFF64748B),
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    text = "Ruled",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF475569),
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Selected",
                                tint = Color(0xFF39FF14),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(20.dp),
                            )
                        }
                    }
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = spec.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun DefaultTemplatePickerDialog(
    currentTemplateId: String,
    showApplyToCurrentPageOption: Boolean = true,
    onConfirm: (templateId: String, applyToCurrentPage: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickedId by remember(currentTemplateId) { mutableStateOf(currentTemplateId) }
    var applyToCurrent by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Default Page Template",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Tapping '+' in this notebook will automatically add this page template.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                TemplatePickerGrid(
                    selectedTemplateId = pickedId,
                    onSelectTemplate = { pickedId = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                )

                if (showApplyToCurrentPageOption) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { applyToCurrent = !applyToCurrent },
                    ) {
                        Checkbox(
                            checked = applyToCurrent,
                            onCheckedChange = { applyToCurrent = it },
                        )
                        Text(
                            text = "Also switch the current page background to this template",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onConfirm(pickedId, applyToCurrent) }) {
                        Text("Set as Default")
                    }
                }
            }
        }
    }
}
