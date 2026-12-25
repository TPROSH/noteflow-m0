package com.noteflow.m2

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.Color
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInputBatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class NotebookStore(private val context: Context) {

    private val rootDir = File(context.filesDir, "notebook_m2").apply { mkdirs() }
    val assetsDir = File(rootDir, "assets").apply { mkdirs() }
    private val strokesDir = File(rootDir, "strokes").apply { mkdirs() }
    private val overlaysDir = File(rootDir, "overlays").apply { mkdirs() }
    private val manifestFile = File(rootDir, "notebook.json")

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private fun stockBrushToEnum(brush: Brush): SerializedStockBrush = when (brush.family) {
        StockBrushes.marker() -> SerializedStockBrush.MARKER
        StockBrushes.highlighter() -> SerializedStockBrush.HIGHLIGHTER
        StockBrushes.dashedLine() -> SerializedStockBrush.DASHED_LINE
        else -> SerializedStockBrush.PRESSURE_PEN
    }

    private fun enumToStockBrush(kind: SerializedStockBrush) = when (kind) {
        SerializedStockBrush.MARKER -> StockBrushes.marker()
        SerializedStockBrush.HIGHLIGHTER -> StockBrushes.highlighter()
        SerializedStockBrush.DASHED_LINE -> StockBrushes.dashedLine()
        SerializedStockBrush.PRESSURE_PEN -> StockBrushes.pressurePen()
    }

    suspend fun loadManifest(): NotebookManifest = withContext(Dispatchers.IO) {
        if (!manifestFile.exists()) return@withContext NotebookManifest()
        runCatching {
            val loaded = json.decodeFromString<NotebookManifest>(manifestFile.readText())
            if (loaded.pages.isEmpty()) NotebookManifest() else loaded
        }.getOrElse { NotebookManifest() }
    }

    suspend fun saveManifest(manifest: NotebookManifest) = withContext(Dispatchers.IO) {
        val tmp = File(rootDir, "notebook.json.tmp")
        tmp.writeText(json.encodeToString(manifest))
        tmp.renameTo(manifestFile)
    }

    suspend fun savePageStrokes(pageId: String, strokes: List<Stroke>) = withContext(Dispatchers.IO) {
        val target = File(strokesDir, "$pageId.json")
        if (strokes.isEmpty()) {
            if (target.exists()) target.delete()
            return@withContext
        }
        val records = strokes.mapNotNull { stroke ->
            runCatching {
                val bytes = ByteArrayOutputStream().use { out ->
                    stroke.inputs.encode(out)
                    out.toByteArray()
                }
                SerializedStrokeRecord(
                    inputsBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                    colorLong = stroke.brush.colorLong,
                    size = stroke.brush.size,
                    epsilon = stroke.brush.epsilon,
                    stockBrush = stockBrushToEnum(stroke.brush),
                )
            }.getOrNull()
        }
        val tmp = File(strokesDir, "$pageId.json.tmp")
        tmp.writeText(json.encodeToString(records))
        tmp.renameTo(target)
    }

    suspend fun loadPageStrokes(pageId: String): List<Stroke> = withContext(Dispatchers.IO) {
        val target = File(strokesDir, "$pageId.json")
        if (!target.exists()) return@withContext emptyList()
        runCatching {
            val records = json.decodeFromString<List<SerializedStrokeRecord>>(target.readText())
            records.mapNotNull { rec ->
                runCatching {
                    val bytes = Base64.decode(rec.inputsBase64, Base64.DEFAULT)
                    val inputs = ByteArrayInputStream(bytes).use { input ->
                        StrokeInputBatch.decode(input)
                    }
                    val brush = Brush.createWithComposeColor(
                        family = enumToStockBrush(rec.stockBrush),
                        color = Color(android.graphics.Color.toArgb(rec.colorLong)),
                        size = rec.size.coerceIn(1f, 80f),
                        epsilon = rec.epsilon.coerceIn(0.01f, rec.size.coerceAtLeast(0.1f)),
                    )
                    Stroke(brush = brush, inputs = inputs)
                }.getOrNull()
            }
        }.getOrElse { emptyList() }
    }

    suspend fun savePageOverlays(pageId: String, data: PageOverlayData) = withContext(Dispatchers.IO) {
        val target = File(overlaysDir, "$pageId.json")
        if (data.shapes.isEmpty() && data.images.isEmpty()) {
            if (target.exists()) target.delete()
            return@withContext
        }
        val tmp = File(overlaysDir, "$pageId.json.tmp")
        tmp.writeText(json.encodeToString(data))
        tmp.renameTo(target)
    }

    suspend fun loadPageOverlays(pageId: String): PageOverlayData = withContext(Dispatchers.IO) {
        val target = File(overlaysDir, "$pageId.json")
        if (!target.exists()) return@withContext PageOverlayData()
        runCatching {
            json.decodeFromString<PageOverlayData>(target.readText())
        }.getOrElse { PageOverlayData() }
    }

    suspend fun copyPageData(fromPageId: String, toPageId: String) = withContext(Dispatchers.IO) {
        val srcStroke = File(strokesDir, "$fromPageId.json")
        if (srcStroke.exists()) srcStroke.copyTo(File(strokesDir, "$toPageId.json"), overwrite = true)
        val srcOverlay = File(overlaysDir, "$fromPageId.json")
        if (srcOverlay.exists()) srcOverlay.copyTo(File(overlaysDir, "$toPageId.json"), overwrite = true)
    }

    suspend fun deletePageData(pageId: String) = withContext(Dispatchers.IO) {
        File(strokesDir, "$pageId.json").delete()
        File(overlaysDir, "$pageId.json").delete()
    }

    fun assetFile(assetName: String): File = File(assetsDir, assetName)

    suspend fun exportBackupZip(destUri: Uri): Int = withContext(Dispatchers.IO) {
        var fileCount = 0
        context.contentResolver.openOutputStream(destUri)?.use { rawOut ->
            ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
                rootDir.walkTopDown()
                    .filter { it.isFile && !it.name.endsWith(".tmp") }
                    .forEach { file ->
                        val relPath = file.relativeTo(rootDir).path.replace(File.separatorChar, '/')
                        zos.putNextEntry(ZipEntry(relPath))
                        FileInputStream(file).use { fis -> fis.copyTo(zos) }
                        zos.closeEntry()
                        fileCount++
                    }
            }
        } ?: error("Unable to open backup destination")
        fileCount
    }

    suspend fun restoreBackupZip(srcUri: Uri): NotebookManifest = withContext(Dispatchers.IO) {
        val stagingDir = File(context.cacheDir, "restore_staging_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val canonicalStaging = stagingDir.canonicalPath + File.separator
            context.contentResolver.openInputStream(srcUri)?.use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val outFile = File(stagingDir, entry.name)
                            if (!outFile.canonicalPath.startsWith(canonicalStaging)) {
                                error("Unsafe zip entry: ${entry.name}")
                            }
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: error("Unable to read selected backup zip")

            val restoredManifestFile = File(stagingDir, "notebook.json")
            if (!restoredManifestFile.exists()) error("Invalid backup: missing notebook.json")

            rootDir.listFiles()?.forEach { it.deleteRecursively() }
            stagingDir.copyRecursively(rootDir, overwrite = true)
            assetsDir.mkdirs()
            strokesDir.mkdirs()
            overlaysDir.mkdirs()
            loadManifest()
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    suspend fun exportBackupZipToFile(destFile: File): Int = withContext(Dispatchers.IO) {
        var fileCount = 0
        FileOutputStream(destFile).use { rawOut ->
            ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
                rootDir.walkTopDown()
                    .filter { it.isFile && !it.name.endsWith(".tmp") }
                    .forEach { file ->
                        val relPath = file.relativeTo(rootDir).path.replace(File.separatorChar, '/')
                        zos.putNextEntry(ZipEntry(relPath))
                        FileInputStream(file).use { fis -> fis.copyTo(zos) }
                        zos.closeEntry()
                        fileCount++
                    }
            }
        }
        fileCount
    }

    suspend fun restoreBackupZipFromFile(srcFile: File): NotebookManifest = withContext(Dispatchers.IO) {
        val stagingDir = File(context.cacheDir, "restore_drive_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val canonicalStaging = stagingDir.canonicalPath + File.separator
            FileInputStream(srcFile).use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val outFile = File(stagingDir, entry.name)
                            if (!outFile.canonicalPath.startsWith(canonicalStaging)) {
                                error("Unsafe zip entry: ${entry.name}")
                            }
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            val restoredManifestFile = File(stagingDir, "notebook.json")
            if (!restoredManifestFile.exists()) error("Invalid Drive backup: missing notebook.json")

            rootDir.listFiles()?.forEach { it.deleteRecursively() }
            stagingDir.copyRecursively(rootDir, overwrite = true)
            assetsDir.mkdirs()
            strokesDir.mkdirs()
            overlaysDir.mkdirs()
            loadManifest()
        } finally {
            stagingDir.deleteRecursively()
        }
    }
}
