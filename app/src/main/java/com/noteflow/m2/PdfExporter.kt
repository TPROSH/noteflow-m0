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

/**
 * Flattens every page of the notebook (background PDF/image/ruled paper + embedded images +
 * Jetpack Ink strokes + vector shapes + floating images) into a standard laptop-readable PDF.
 */
object PdfExporter {

    private const val PAGE_W = 1200
    private const val PAGE_H = 1600

    suspend fun exportNotebookToPdfFile(
        context: Context,
        manifest: NotebookManifest,
        store: NotebookStore,
        bitmapCache: PageBitmapCache,
        destFile: File,
    ): Int = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        val strokeRenderer = CanvasStrokeRenderer.create()
        val identityMatrix = Matrix()

        try {
            manifest.pages.forEachIndexed { index, page ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, index + 1).create()
                val pdfPage = pdfDocument.startPage(pageInfo)
                val canvas = pdfPage.canvas

                // 1. Background (light laptop-readable paper / PDF / image page)
                val bgPaint = Paint().apply { color = android.graphics.Color.WHITE }
                canvas.drawRect(0f, 0f, PAGE_W.toFloat(), PAGE_H.toFloat(), bgPaint)

                val rendered = runCatching {
                    bitmapCache.renderFullPage(page)
                }.getOrNull()
                val bmp = rendered?.bitmap

                if (bmp != null && !bmp.isRecycled) {
                    val srcRect = Rect(0, 0, bmp.width, bmp.height)
                    val dstRect = RectF(0f, 0f, PAGE_W.toFloat(), PAGE_H.toFloat())
                    canvas.drawBitmap(bmp, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
                } else if (page.kind == PageKind.BLANK_RULED) {
                    val linePaint = Paint().apply {
                        color = android.graphics.Color.rgb(215, 224, 234)
                        strokeWidth = 1.5f
                    }
                    var y = 110f
                    while (y < PAGE_H - 60f) {
                        canvas.drawLine(60f, y, PAGE_W - 60f, y, linePaint)
                        y += 48f
                    }
                }

                val overlays = store.loadPageOverlays(page.id)
                val strokes = store.loadPageStrokes(page.id)

                // 2. Embedded background images
                overlays.images.filter { it.isEmbeddedInBackground }.forEach { img ->
                    drawOverlayImage(canvas, store, img)
                }

                // 3. Finalized Jetpack Ink strokes + Chiseled Calligraphy Nib strokes
                strokes.forEach { stroke ->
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

                // 4. Vector shapes
                overlays.shapes.forEach { shape ->
                    drawCanvasShape(canvas, shape)
                }

                // 5. Floating foreground images
                overlays.images.filterNot { it.isEmbeddedInBackground }.forEach { img ->
                    drawOverlayImage(canvas, store, img)
                }

                pdfDocument.finishPage(pdfPage)
            }

            FileOutputStream(destFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
            manifest.pages.size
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
    ): Int = withContext(Dispatchers.IO) {
        val tempPdf = File(context.cacheDir, "export_${System.currentTimeMillis()}.pdf")
        try {
            val pages = exportNotebookToPdfFile(context, manifest, store, bitmapCache, tempPdf)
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
