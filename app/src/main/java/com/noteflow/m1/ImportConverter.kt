package com.noteflow.m1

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

class ImportConverter(
    private val context: Context,
    private val store: NotebookStore,
) {

    /**
     * Copies an external PDF into private notebook storage and creates one NotebookPage
     * per PDF page while preserving internal PDF hyperlinks.
     */
    suspend fun importPdf(uri: Uri): List<NotebookPage> = withContext(Dispatchers.IO) {
        val assetName = "pdf_${UUID.randomUUID()}.pdf"
        val destFile = store.assetFile(assetName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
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

    /**
     * Converts one or more imported images (PNG/JPG/WebP) into normalized, EXIF-rotated
     * high-clarity page assets stored in the notebook.
     */
    suspend fun importImages(uris: List<Uri>, maxEdgePx: Int = 2200): List<NotebookPage> =
        withContext(Dispatchers.IO) {
            uris.mapNotNull { uri ->
                runCatching { convertSingleImage(uri, maxEdgePx) }.getOrNull()
            }
        }

    private fun convertSingleImage(uri: Uri, maxEdgePx: Int): NotebookPage {
        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        // First pass: measure bounds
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

        val assetName = "img_${UUID.randomUUID()}.jpg"
        val destFile: File = store.assetFile(assetName)
        FileOutputStream(destFile).use { out ->
            rotated.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        rotated.recycle()

        return NotebookPage(
            kind = PageKind.IMAGE_PAGE,
            sourceAssetName = assetName,
            label = "Imported Image",
        )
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
