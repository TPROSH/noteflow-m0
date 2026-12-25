package com.noteflow.m0

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

data class RenderedPdfPage(
    val bitmap: Bitmap,
    val pageIndex: Int,
    val pageCount: Int,
    val gotoLinkCount: Int,
)

class PdfPageLoader(private val context: Context) {
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    val pageCount: Int
        get() = renderer?.pageCount ?: 0

    suspend fun open(uri: Uri): Int = withContext(Dispatchers.IO) {
        close()
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: error("Could not open PDF file descriptor")
        val pdfRenderer = PdfRenderer(pfd)
        fileDescriptor = pfd
        renderer = pdfRenderer
        pdfRenderer.pageCount
    }

    suspend fun renderPage(pageIndex: Int, maxLongEdgePx: Int = 2200): RenderedPdfPage? =
        withContext(Dispatchers.IO) {
            val pdfRenderer = renderer ?: return@withContext null
            val safeIndex = pageIndex.coerceIn(0, (pdfRenderer.pageCount - 1).coerceAtLeast(0))
            pdfRenderer.openPage(safeIndex).use { page ->
                val scale = min(
                    maxLongEdgePx.toFloat() / page.width.coerceAtLeast(1),
                    maxLongEdgePx.toFloat() / page.height.coerceAtLeast(1),
                ).coerceIn(0.5f, 3.0f)

                val bmpWidth = (page.width * scale).toInt().coerceAtLeast(1)
                val bmpHeight = (page.height * scale).toInt().coerceAtLeast(1)

                val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                val gotoLinksCount = if (Build.VERSION.SDK_INT >= 35) {
                    runCatching { page.getGotoLinks().size }.getOrDefault(0)
                } else {
                    0
                }

                RenderedPdfPage(
                    bitmap = bitmap,
                    pageIndex = safeIndex,
                    pageCount = pdfRenderer.pageCount,
                    gotoLinkCount = gotoLinksCount,
                )
            }
        }

    fun close() {
        runCatching { renderer?.close() }
        runCatching { fileDescriptor?.close() }
        renderer = null
        fileDescriptor = null
    }
}
