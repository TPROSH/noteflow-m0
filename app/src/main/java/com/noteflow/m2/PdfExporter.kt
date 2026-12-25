package com.noteflow.m2

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Aspect-preserving, coordinate-accurate Laptop PDF Exporter.
 * - Preserves each page's exact recorded canvas coordinate space (coordWidth x coordHeight)
 *   and uses ContentScale.Fit centering for background PDF/images so ink NEVER shifts or clips.
 * - Supports annotatedOnly mode so 454-page planners export fast without OOM crashes.
 */
object PdfExporter {

    private const val DEFAULT_W = 1200f
    private const val DEFAULT_H = 1600f

    suspend fun exportNotebookToPdfFile(
        context: Context,
        manifest: NotebookManifest,
        store: NotebookStore,
        bitmapCache: PageBitmapCache,
        destFile: File,
        annotatedOnly: Boolean = manifest.pages.size > 20,
    ): Int = withContext(Dispatchers.IO) {
        val pagesToExport = if (annotatedOnly) {
            val annotated = manifest.pages.filter { store.hasPageAnnotations(it.id) }
            if (annotated.isNotEmpty()) {
                annotated
            } else {
                listOfNotNull(manifest.pages.getOrNull(manifest.activePageIndex) ?: manifest.pages.firstOrNull())
            }
        } else {
            manifest.pages
        }

        val pdfDocument = PdfDocument()
        val strokeRenderer = CanvasStrokeRenderer.create()

        try {
            pagesToExport.forEachIndexed { exportIndex, page ->
                val rendered = runCatching {
                    bitmapCache.renderFullPage(page, maxLongEdgePx = 1600)
                }.getOrNull()
                val bmp = rendered?.bitmap

                // Determine exact page coordinate space matching how the user wrote on screen
                val logicalW = when {
                    page.coordWidth > 100f -> page.coordWidth
                    bmp != null && !bmp.isRecycled -> bmp.width.toFloat()
                    else -> DEFAULT_W
                }
                val logicalH = when {
                    page.coordHeight > 100f -> page.coordHeight
                    bmp != null && !bmp.isRecycled -> bmp.height.toFloat()
                    else -> DEFAULT_H
                }

                // Scale cleanly to standard laptop PDF resolution (long edge <= 1400pt) preserving exact aspect ratio
                val exportScale = min(1f, 1400f / maxOf(logicalW, logicalH))
                val pdfW = (logicalW * exportScale).roundToInt().coerceAtLeast(300)
                val pdfH = (logicalH * exportScale).roundToInt().coerceAtLeast(300)

                val pageInfo = PdfDocument.PageInfo.Builder(pdfW, pdfH, exportIndex + 1).create()
                val pdfPage = pdfDocument.startPage(pageInfo)
                val canvas = pdfPage.canvas

                // 1. White paper base
                val bgPaint = Paint().apply { color = android.graphics.Color.WHITE }
                canvas.drawRect(0f, 0f, pdfW.toFloat(), pdfH.toFloat(), bgPaint)

                // Apply uniform coordinate-to-PDF transform so background + ink + shapes + images align 1:1
                canvas.save()
                canvas.scale(exportScale, exportScale)

                // 2. Background PDF / Image rendered with ContentScale.Fit (zero stretching!)
                if (bmp != null && !bmp.isRecycled) {
                    val fitScale = min(logicalW / bmp.width.toFloat(), logicalH / bmp.height.toFloat())
                    val drawW = bmp.width * fitScale
                    val drawH = bmp.height * fitScale
                    val offsetX = (logicalW - drawW) / 2f
                    val offsetY = (logicalH - drawH) / 2f
                    val srcRect = Rect(0, 0, bmp.width, bmp.height)
                    val dstRect = RectF(offsetX, offsetY, offsetX + drawW, offsetY + drawH)
                    canvas.drawBitmap(bmp, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
                } else if (page.kind == PageKind.BLANK_RULED) {
                    val linePaint = Paint().apply {
                        color = android.graphics.Color.rgb(215, 224, 234)
                        strokeWidth = 1.5f
                    }
                    var y = 110f
                    while (y < logicalH - 60f) {
                        canvas.drawLine(60f, y, logicalW - 60f, y, linePaint)
                        y += 48f
                    }
                }

                val overlays = store.loadPageOverlays(page.id)
                val strokes = store.loadPageStrokes(page.id)
                val identityMatrix = Matrix()

                // 3. Embedded background images
                overlays.images.filter { it.isEmbeddedInBackground }.forEach { img ->
                    drawOverlayImage(canvas, store, img)
                }

                // 4. Continuous Uniform-Alpha Highlighters first (under ink, zero overlap build-up)
                val (highlighterStrokes, inkStrokes) = strokes.partition { HighlighterLayerRenderer.isHighlighterStroke(it) }
                if (highlighterStrokes.isNotEmpty()) {
                    HighlighterLayerRenderer.drawHighlighterGroup(
                        canvas = canvas,
                        highlighterStrokes = highlighterStrokes,
                        darkMode = false,
                    )
                }

                // 4b. Finalized Jetpack Ink strokes + Chiseled Calligraphy Nib strokes on top
                inkStrokes.forEach { stroke ->
                    canvas.save()
                    if (CalligraphyNibRenderer.isCalligraphyStroke(stroke)) {
                        CalligraphyNibRenderer.draw(canvas, stroke)
                    } else {
                        strokeRenderer.draw(
                            canvas = canvas,
                            stroke = stroke,
                            strokeToScreenTransform = identityMatrix,
                        )
                    }
                    canvas.restore()
                }

                // 5. Vector shapes
                overlays.shapes.forEach { shape ->
                    drawCanvasShape(canvas, shape)
                }

                // 6. Floating foreground images
                overlays.images.filterNot { it.isEmbeddedInBackground }.forEach { img ->
                    drawOverlayImage(canvas, store, img)
                }

                // 7. Converted Text & Math overlays (with exact 20-font styling)
                overlays.textItems.forEach { textItem ->
                    FontCatalog.drawTextOverlay(
                        canvas = canvas,
                        item = textItem,
                        colorArgb = textItem.colorIntArgb,
                        isSelected = false,
                    )
                }

                canvas.restore()
                pdfDocument.finishPage(pdfPage)
            }

            FileOutputStream(destFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
            pagesToExport.size
        } finally {
            pdfDocument.close()
        }
    }

    suspend fun exportNotebookToUri(
        context: Context,
        manifest: NotebookManifest,
        store: NotebookStore,
        bitmapCache: PageBitmapCache,
        destUri: Uri,
        annotatedOnly: Boolean = false,
    ): Int = withContext(Dispatchers.IO) {
        val tempPdf = File(context.cacheDir, "export_${System.currentTimeMillis()}.pdf")
        try {
            val pages = exportNotebookToPdfFile(context, manifest, store, bitmapCache, tempPdf, annotatedOnly)
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                tempPdf.inputStream().use { input -> input.copyTo(out) }
            } ?: error("Unable to open PDF export destination")
            pages
        } finally {
            tempPdf.delete()
        }
    }

    private fun drawOverlayImage(canvas: Canvas, store: NotebookStore, img: PageImageOverlay) {
        val file = store.assetFile(img.assetName)
        if (!file.exists()) return
        val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return
        try {
            canvas.save()
            canvas.rotate(img.rotationDegrees, img.centerX, img.centerY)
            val dst = RectF(
                img.centerX - img.width / 2f,
                img.centerY - img.height / 2f,
                img.centerX + img.width / 2f,
                img.centerY + img.height / 2f,
            )
            canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } finally {
            bmp.recycle()
        }
    }

    private fun drawCanvasShape(canvas: Canvas, shape: CanvasShape) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = shape.colorIntArgb
            style = Paint.Style.STROKE
            strokeWidth = shape.strokeWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            if (shape.isDashed) {
                pathEffect = DashPathEffect(floatArrayOf(18f, 14f), 0f)
            }
        }
        canvas.save()
        canvas.rotate(shape.rotationDegrees, shape.centerX, shape.centerY)
        val left = shape.centerX - shape.width / 2f
        val top = shape.centerY - shape.height / 2f
        val right = shape.centerX + shape.width / 2f
        val bottom = shape.centerY + shape.height / 2f

        when (shape.kind) {
            ShapeKind.LINE -> {
                canvas.drawLine(
                    shape.centerX - shape.lineDx,
                    shape.centerY - shape.lineDy,
                    shape.centerX + shape.lineDx,
                    shape.centerY + shape.lineDy,
                    paint,
                )
            }
            ShapeKind.RECTANGLE -> {
                canvas.drawRect(left, top, right, bottom, paint)
            }
            ShapeKind.ELLIPSE -> {
                canvas.drawOval(RectF(left, top, right, bottom), paint)
            }
            ShapeKind.TRIANGLE -> {
                val path = Path().apply {
                    moveTo(shape.centerX, top)
                    lineTo(right, bottom)
                    lineTo(left, bottom)
                    close()
                }
                canvas.drawPath(path, paint)
            }
        }
        canvas.restore()
    }
}
