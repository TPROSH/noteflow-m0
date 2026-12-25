package com.noteflow.m2

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

data class LoadedPageRender(
    val bitmap: Bitmap?,
    val pdfWidthPts: Int,
    val pdfHeightPts: Int,
    val gotoLinks: List<PdfGotoLink>,
)

class PageBitmapCache(private val store: NotebookStore) {

    private val mainCache = object : LruCache<String, Bitmap>(48 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val thumbCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val overlayCache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val rendererMutex = Mutex()
    private val openRenderers = mutableMapOf<String, Pair<ParcelFileDescriptor, PdfRenderer>>()

    private fun getOrOpenRendererLocked(assetName: String): PdfRenderer? {
        openRenderers[assetName]?.let { return it.second }
        val file: File = store.assetFile(assetName)
        if (!file.exists()) return null
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        openRenderers[assetName] = pfd to renderer
        return renderer
    }

    suspend fun loadOverlayBitmap(assetName: String): Bitmap? = withContext(Dispatchers.IO) {
        overlayCache.get(assetName)?.let { if (!it.isRecycled) return@withContext it }
        val file = store.assetFile(assetName)
        if (!file.exists()) return@withContext null
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
        if (bmp != null) overlayCache.put(assetName, bmp)
        bmp
    }

    suspend fun renderFullPage(
        page: NotebookPage,
        maxLongEdgePx: Int = 2000,
    ): LoadedPageRender = withContext(Dispatchers.IO) {
        when (page.kind) {
            PageKind.BLANK_RULED -> LoadedPageRender(null, 0, 0, emptyList())

            PageKind.TEMPLATE_PAGE -> {
                val assetPath = page.sourceAssetName ?: return@withContext LoadedPageRender(null, 0, 0, emptyList())
                val key = "tpl:$assetPath:$maxLongEdgePx"
                mainCache.get(key)?.let { cached ->
                    if (!cached.isRecycled) {
                        return@withContext LoadedPageRender(cached, cached.width, cached.height, emptyList())
                    }
                }
                val bmp = PageTemplateCatalog.decodeAssetBitmap(store.appContext, assetPath, sampleSize = 1)
                if (bmp != null) mainCache.put(key, bmp)
                LoadedPageRender(bmp, bmp?.width ?: 0, bmp?.height ?: 0, emptyList())
            }

            PageKind.IMAGE_PAGE -> {
                val asset = page.sourceAssetName ?: return@withContext LoadedPageRender(null, 0, 0, emptyList())
                val key = "img:$asset:$maxLongEdgePx"
                mainCache.get(key)?.let { cached ->
                    if (!cached.isRecycled) {
                        return@withContext LoadedPageRender(cached, cached.width, cached.height, emptyList())
                    }
                }
                val file = store.assetFile(asset)
                val bmp = if (file.exists()) runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() else null
                if (bmp != null) mainCache.put(key, bmp)
                LoadedPageRender(bmp, bmp?.width ?: 0, bmp?.height ?: 0, emptyList())
            }

            PageKind.PDF_PAGE -> {
                val asset = page.sourceAssetName ?: return@withContext LoadedPageRender(null, 0, 0, emptyList())
                val key = "pdf:$asset:${page.sourcePageIndex}:$maxLongEdgePx"
                rendererMutex.withLock {
                    val renderer = getOrOpenRendererLocked(asset)
                        ?: return@withContext LoadedPageRender(null, 0, 0, emptyList())
                    val safeIndex = page.sourcePageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                    renderer.openPage(safeIndex).use { pdfPage ->
                        val wPts = pdfPage.width.coerceAtLeast(1)
                        val hPts = pdfPage.height.coerceAtLeast(1)
                        val links = if (Build.VERSION.SDK_INT >= 35) {
                            runCatching {
                                pdfPage.getGotoLinks().map { link ->
                                    PdfGotoLink(
                                        boundsInPdfPoints = link.bounds,
                                        targetPdfPageIndex = link.destination.pageNumber,
                                    )
                                }
                            }.getOrDefault(emptyList())
                        } else {
                            emptyList()
                        }

                        mainCache.get(key)?.let { cached ->
                            if (!cached.isRecycled) {
                                return@withContext LoadedPageRender(cached, wPts, hPts, links)
                            }
                        }

                        val scale = min(
                            maxLongEdgePx.toFloat() / wPts,
                            maxLongEdgePx.toFloat() / hPts,
                        ).coerceIn(0.5f, 3.0f)

                        val bmp = Bitmap.createBitmap(
                            (wPts * scale).toInt().coerceAtLeast(1),
                            (hPts * scale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888,
                        )
                        bmp.eraseColor(Color.WHITE)
                        pdfPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        mainCache.put(key, bmp)
                        LoadedPageRender(bmp, wPts, hPts, links)
                    }
                }
            }
        }
    }

    suspend fun prefetchNearby(pages: List<NotebookPage>, centerIndex: Int) {
        val indices = listOf(centerIndex - 1, centerIndex + 1, centerIndex - 2, centerIndex + 2)
        for (idx in indices) {
            if (idx in pages.indices) {
                runCatching { renderFullPage(pages[idx]) }
            }
        }
    }

    suspend fun renderThumbnail(page: NotebookPage, maxEdgePx: Int = 340): Bitmap? =
        withContext(Dispatchers.IO) {
            when (page.kind) {
                PageKind.BLANK_RULED -> null
                PageKind.TEMPLATE_PAGE -> {
                    val assetPath = page.sourceAssetName ?: return@withContext null
                    val key = "thumb_tpl:$assetPath"
                    thumbCache.get(key)?.let { if (!it.isRecycled) return@withContext it }
                    val bmp = PageTemplateCatalog.decodeAssetBitmap(store.appContext, assetPath, sampleSize = 4)
                    if (bmp != null) thumbCache.put(key, bmp)
                    bmp
                }
                PageKind.IMAGE_PAGE -> {
                    val asset = page.sourceAssetName ?: return@withContext null
                    val key = "thumb_img:$asset"
                    thumbCache.get(key)?.let { if (!it.isRecycled) return@withContext it }
                    val file = store.assetFile(asset)
                    if (!file.exists()) return@withContext null
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
                    if (bmp != null) thumbCache.put(key, bmp)
                    bmp
                }
                PageKind.PDF_PAGE -> {
                    val asset = page.sourceAssetName ?: return@withContext null
                    val key = "thumb_pdf:$asset:${page.sourcePageIndex}"
                    thumbCache.get(key)?.let { if (!it.isRecycled) return@withContext it }
                    rendererMutex.withLock {
                        val renderer = getOrOpenRendererLocked(asset) ?: return@withContext null
                        val safeIdx = page.sourcePageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                        renderer.openPage(safeIdx).use { pdfPage ->
                            val w = pdfPage.width.coerceAtLeast(1)
                            val h = pdfPage.height.coerceAtLeast(1)
                            val scale = min(maxEdgePx.toFloat() / w, maxEdgePx.toFloat() / h)
                                .coerceIn(0.15f, 1.0f)
                            val bmp = Bitmap.createBitmap(
                                (w * scale).toInt().coerceAtLeast(1),
                                (h * scale).toInt().coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888,
                            )
                            bmp.eraseColor(Color.WHITE)
                            pdfPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            thumbCache.put(key, bmp)
                            bmp
                        }
                    }
                }
            }
        }

    fun closeAll() {
        mainCache.evictAll()
        thumbCache.evictAll()
        overlayCache.evictAll()
        CoroutineScope(Dispatchers.IO).launch {
            rendererMutex.withLock {
                openRenderers.values.forEach { (pfd, renderer) ->
                    runCatching { renderer.close() }
                    runCatching { pfd.close() }
                }
                openRenderers.clear()
            }
        }
    }
}
