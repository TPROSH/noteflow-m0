package com.noteflow.m2

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

class ImportConverter(
    private val context: Context,
    private val store: NotebookStore,
) {

    suspend fun importPdf(uri: Uri): List<NotebookPage> = withContext(Dispatchers.IO) {
        val assetName = "pdf_${UUID.randomUUID()}.pdf"
        val destFile = store.assetFile(assetName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output -> input.copyTo(output) }
        } ?: error("Cannot read selected PDF")

        val pageCount = ParcelFileDescriptor.open(destFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer -> renderer.pageCount }
        }
        if (pageCount <= 0) error("Selected PDF has no pages")

        List(pageCount) { index ->
            NotebookPage(
                kind = PageKind.PDF_PAGE,
                sourceAssetName = assetName,
                sourcePageIndex = index,
                label = "PDF p.${index + 1}",
            )
        }
    }

    suspend fun importImagesAsPages(uris: List<Uri>, maxEdgePx: Int = 2200): List<NotebookPage> =
        withContext(Dispatchers.IO) {
            uris.mapNotNull { uri ->
                runCatching {
                    val (assetName, _, _) = decodeAndStoreImage(uri, maxEdgePx)
                    NotebookPage(
                        kind = PageKind.IMAGE_PAGE,
                        sourceAssetName = assetName,
                        label = "Imported Image",
                    )
                }.getOrNull()
            }
        }

    suspend fun importOverlayImage(
        uri: Uri,
        canvasWidth: Float,
        canvasHeight: Float,
        maxEdgePx: Int = 1800,
    ): PageImageOverlay = withContext(Dispatchers.IO) {
        val (assetName, bmpW, bmpH) = decodeAndStoreImage(uri, maxEdgePx)
        val targetW = (canvasWidth * 0.45f).coerceIn(220f, 640f)
        val aspect = (bmpH.toFloat() / bmpW.coerceAtLeast(1)).coerceIn(0.25f, 3.0f)
        val targetH = (targetW * aspect).coerceIn(140f, canvasHeight * 0.65f)
        PageImageOverlay(
            assetName = assetName,
            centerX = canvasWidth / 2f,
            centerY = canvasHeight / 2f,
            width = targetW,
            height = targetH,
            rotationDegrees = 0f,
            isEmbeddedInBackground = false,
        )
    }

    /**
     * Crops an existing overlay image asset using normalized [left, top, right, bottom] in 0f..1f
     * and returns the new cropped asset name plus its new aspect ratio.
     */
    suspend fun cropOverlayAsset(
        sourceAssetName: String,
        leftFrac: Float,
        topFrac: Float,
        rightFrac: Float,
        bottomFrac: Float,
    ): Pair<String, Float> = withContext(Dispatchers.IO) {
        val srcFile = store.assetFile(sourceAssetName)
        val bmp = BitmapFactory.decodeFile(srcFile.absolutePath) ?: error("Cannot decode image")
        try {
            val l = (leftFrac.coerceIn(0f, 0.9f) * bmp.width).roundToInt()
            val t = (topFrac.coerceIn(0f, 0.9f) * bmp.height).roundToInt()
            val r = (rightFrac.coerceIn(0.1f, 1f) * bmp.width).roundToInt().coerceAtLeast(l + 16)
            val b = (bottomFrac.coerceIn(0.1f, 1f) * bmp.height).roundToInt().coerceAtLeast(t + 16)
            val w = (r - l).coerceAtMost(bmp.width - l).coerceAtLeast(16)
            val h = (b - t).coerceAtMost(bmp.height - t).coerceAtLeast(16)
            val cropped = Bitmap.createBitmap(bmp, l, t, w, h)
            val newAsset = "crop_${UUID.randomUUID()}.png"
            FileOutputStream(store.assetFile(newAsset)).use { out ->
                cropped.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val aspect = h.toFloat() / w.toFloat()
            cropped.recycle()
            newAsset to aspect
        } finally {
            bmp.recycle()
        }
    }

    private fun decodeAndStoreImage(uri: Uri, maxEdgePx: Int): Triple<String, Int, Int> {
        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }

        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sampleSize = 1
        while (maxDim / (sampleSize * 2) >= maxEdgePx) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: error("Unable to decode image")

        val rotated = applyExifOrientation(rawBitmap, orientation)
        if (rotated !== rawBitmap) rawBitmap.recycle()

        val w = rotated.width
        val h = rotated.height
        val assetName = "img_${UUID.randomUUID()}.jpg"
        val destFile: File = store.assetFile(assetName)
        FileOutputStream(destFile).use { out ->
            rotated.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        rotated.recycle()
        return Triple(assetName, w, h)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
