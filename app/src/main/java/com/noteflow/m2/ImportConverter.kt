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
import kotlin.math.min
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

    suspend fun importImagesAsPages(uris: List<Uri>, maxEdgePx: Int = 1800): List<NotebookPage> =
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
        maxEdgePx: Int = 1400,
    ): PageImageOverlay = withContext(Dispatchers.IO) {
        val (assetName, bmpW, bmpH) = decodeAndStoreImage(uri, maxEdgePx)
        val safeW = canvasWidth.coerceAtLeast(600f)
        val safeH = canvasHeight.coerceAtLeast(800f)
        val targetW = (safeW * 0.45f).coerceIn(220f, 620f)
        val aspect = (bmpH.toFloat() / bmpW.coerceAtLeast(1)).coerceIn(0.25f, 2.8f)
        val targetH = (targetW * aspect).coerceIn(140f, safeH * 0.6f)
        PageImageOverlay(
            assetName = assetName,
            centerX = safeW / 2f,
            centerY = safeH / 2f,
            width = targetW,
            height = targetH,
            rotationDegrees = 0f,
            isEmbeddedInBackground = false,
        )
    }

    suspend fun cropOverlayAsset(
        sourceAssetName: String,
        leftFrac: Float,
        topFrac: Float,
        rightFrac: Float,
        bottomFrac: Float,
    ): Pair<String, Float> = withContext(Dispatchers.IO) {
        val srcFile = store.assetFile(sourceAssetName)
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = BitmapFactory.decodeFile(srcFile.absolutePath, opts) ?: error("Cannot decode image")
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

    /**
     * Crash-safe image importer: copies SAF URI once to cache so Android 16 photo picker
     * streams are never re-opened multiple times, downscales strictly within GPU/RAM limits,
     * and applies EXIF orientation safely.
     */
    private fun decodeAndStoreImage(uri: Uri, maxEdgePx: Int): Triple<String, Int, Int> {
        val tempFile = File(context.cacheDir, "tmp_import_${UUID.randomUUID()}.bin")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            } ?: error("Cannot open selected image")

            val orientation = runCatching {
                ExifInterface(tempFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, boundsOpts)
            val rawW = boundsOpts.outWidth.coerceAtLeast(1)
            val rawH = boundsOpts.outHeight.coerceAtLeast(1)
            val maxDim = max(rawW, rawH)

            var sampleSize = 1
            while (maxDim / (sampleSize * 2) >= maxEdgePx) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
                ?: error("Unable to decode image format")

            val rotated = applyExifOrientation(decoded, orientation)
            if (rotated !== decoded) decoded.recycle()

            val finalBmp = if (max(rotated.width, rotated.height) > maxEdgePx) {
                val scale = min(maxEdgePx.toFloat() / rotated.width, maxEdgePx.toFloat() / rotated.height)
                val sw = (rotated.width * scale).roundToInt().coerceAtLeast(1)
                val sh = (rotated.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(rotated, sw, sh, true)
                if (scaled !== rotated) rotated.recycle()
                scaled
            } else {
                rotated
            }

            val w = finalBmp.width
            val h = finalBmp.height
            val assetName = "img_${UUID.randomUUID()}.jpg"
            val destFile: File = store.assetFile(assetName)
            FileOutputStream(destFile).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            finalBmp.recycle()
            return Triple(assetName, w, h)
        } finally {
            runCatching { tempFile.delete() }
        }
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
