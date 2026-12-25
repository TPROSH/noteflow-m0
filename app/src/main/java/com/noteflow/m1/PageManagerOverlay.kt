package com.noteflow.m1

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

@Composable
fun PageManagerOverlay(
    visible: Boolean,
    pages: List<NotebookPage>,
    activePageIndex: Int,
    bitmapCache: PageBitmapCache,
    insertPlacement: InsertPlacement,
    canUndo: Boolean,
    canRedo: Boolean,
    onPlacementChange: (InsertPlacement) -> Unit,
    onSelectPage: (Int) -> Unit,
    onAddBlankPage: () -> Unit,
    onImportPdf: () -> Unit,
    onImportImages: () -> Unit,
    onDuplicatePage: (Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onToggleBookmark: (Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClose: () -> Unit,
) {
    var filter by remember { mutableStateOf(PageFilter.ALL) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }

    val indexedPages = remember(pages, filter) {
        pages.mapIndexed { idx, page -> idx to page }.filter { (_, p) ->
            filter == PageFilter.ALL || p.bookmarked
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.94f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.96f, animationSpec = tween(160)),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Bar
                Surface(tonalElevation = 2.dp, shadowElevation = 2.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Box {
                            TextButton(onClick = { showFilterMenu = true }) {
                                AnimatedContent(targetState = filter, label = "filterLabel") { f ->
                                    Text(
                                        text = "${f.label} (${indexedPages.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = showFilterMenu,
                                onDismissRequest = { showFilterMenu = false },
                            ) {
                                PageFilter.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        trailingIcon = {
                                            if (filter == option) {
                                                Icon(Icons.Default.Check, contentDescription = null)
                                            }
                                        },
                                        onClick = {
                                            filter = option
                                            showFilterMenu = false
                                        },
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Multi-Position Add / Import Menu (+)
                        Box {
                            IconButton(onClick = { showAddMenu = true }) {
                                Icon(Icons.Default.Add, contentDescription = "Add or import pages")
                            }
                            DropdownMenu(
                                expanded = showAddMenu,
                                onDismissRequest = { showAddMenu = false },
                                modifier = Modifier.animateContentSize(),
                            ) {
                                DropdownMenuItem(
                                    text = { Text("New ruled page") },
                                    leadingIcon = { Icon(Icons.Default.NoteAdd, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        onAddBlankPage()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Import PDF") },
                                    leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        onImportPdf()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Import images") },
                                    leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        onImportImages()
                                    },
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    text = "Insert position",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                )
                                InsertPlacement.entries.forEach { placement ->
                                    DropdownMenuItem(
                                        text = { Text(placement.label) },
                                        trailingIcon = {
                                            if (insertPlacement == placement) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        },
                                        onClick = { onPlacementChange(placement) },
                                    )
                                }
                            }
                        }

                        val undoTint by animateColorAsState(
                            if (canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                            label = "pmUndo",
                        )
                        val redoTint by animateColorAsState(
                            if (canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                            label = "pmRedo",
                        )

                        IconButton(onClick = onUndo, enabled = canUndo) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = undoTint)
                        }
                        IconButton(onClick = onRedo, enabled = canRedo) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = redoTint)
                        }
                        IconButton(onClick = onClose) {
                            Icon(Icons.Default.Close, contentDescription = "Close Page Manager")
                        }
                    }
                }

                // Thumbnail Grid
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 180.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = indexedPages,
                        key = { (_, page) -> page.id },
                    ) { (realIndex, page) ->
                        PageThumbnailCard(
                            page = page,
                            pageNumber = realIndex + 1,
                            isActive = realIndex == activePageIndex,
                            canDelete = pages.size > 1,
                            bitmapCache = bitmapCache,
                            onSelect = {
                                onSelectPage(realIndex)
                                onClose()
                            },
                            onDuplicate = { onDuplicatePage(realIndex) },
                            onDelete = { onDeletePage(realIndex) },
                            onRotate = { onRotatePage(realIndex) },
                            onToggleBookmark = { onToggleBookmark(realIndex) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(200),
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                                fadeOutSpec = tween(160),
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PageThumbnailCard(
    page: NotebookPage,
    pageNumber: Int,
    isActive: Boolean,
    canDelete: Boolean,
    bitmapCache: PageBitmapCache,
    onSelect: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onRotate: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var thumbnail by remember(page.id, page.sourceAssetName, page.sourcePageIndex) {
        mutableStateOf<Bitmap?>(null)
    }
    var showMenu by remember { mutableStateOf(false) }

    LaunchedEffect(page.id, page.sourceAssetName, page.sourcePageIndex) {
        thumbnail = bitmapCache.renderThumbnail(page)
    }

    val borderWidth by animateDpAsState(
        targetValue = if (isActive) 3.dp else 1.dp,
        animationSpec = tween(180),
        label = "borderW",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isActive) Color(0xFF1E88E5) else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(180),
        label = "borderC",
    )
    val animatedRotation by animateFloatAsState(
        targetValue = page.rotationDegrees.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rotZ",
    )
    val bookmarkTint by animateColorAsState(
        targetValue = if (page.bookmarked) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "bmTint",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        Card(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(borderWidth, borderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 6.dp else 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clickable(onClick = onSelect),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White),
            ) {
                val bmp = thumbnail
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Page $pageNumber thumbnail",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = animatedRotation },
                    )
                } else {
                    // Ruled blank page preview
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = animatedRotation },
                    ) {
                        var y = 26f
                        while (y < size.height) {
                            drawLine(
                                color = Color(0xFFE3F2FD),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.5f,
                            )
                            y += 26f
                        }
                    }
                }

                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(32.dp),
                ) {
                    Icon(
                        imageVector = if (page.bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Bookmark page",
                        tint = bookmarkTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable { showMenu = true }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "$pageNumber",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isActive) Color(0xFF1E88E5) else MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Page actions",
                    modifier = Modifier.size(18.dp),
                )
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Duplicate") },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        onDuplicate()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Rotate 90°") },
                    leadingIcon = { Icon(Icons.Default.RotateRight, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        onRotate()
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (page.bookmarked) "Remove bookmark" else "Bookmark") },
                    leadingIcon = { Icon(Icons.Default.Bookmark, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        onToggleBookmark()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Delete") },
                    enabled = canDelete,
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        onDelete()
                    },
                )
            }
        }
    }
}
