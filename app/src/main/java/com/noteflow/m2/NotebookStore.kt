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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class NotebookStore(
    val appContext: Context,
    val notebookId: String = DEFAULT_NOTEBOOK_ID,
) {

    companion object {
        const val DEFAULT_NOTEBOOK_ID = "default_notebook"
    }

    private val rootDir: File = if (notebookId == DEFAULT_NOTEBOOK_ID) {
        File(appContext.filesDir, "notebook_m2").apply { mkdirs() }
    } else {
        File(File(appContext.filesDir, "student_notes_notebooks"), notebookId).apply { mkdirs() }
    }
    val assetsDir: File get() = File(rootDir, "assets").apply { mkdirs() }
    private val strokesDir: File get() = File(rootDir, "strokes").apply { mkdirs() }
    private val overlaysDir: File get() = File(rootDir, "overlays").apply { mkdirs() }
    private val quarantineDir: File get() = File(appContext.filesDir, "corrupt_quarantine").apply { mkdirs() }
    private val manifestFile: File get() = File(rootDir, "notebook.json")
    private val manifestBackupFile: File get() = File(rootDir, "notebook.json.bak")

    private val ioMutex = Mutex()

    // Tracks pages that failed to parse so we NEVER silently overwrite their quarantined originals
    private val quarantinedPages: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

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

    private fun quarantineFile(file: File, tag: String) {
        runCatching {
            if (file.exists()) {
                val dest = File(quarantineDir, "${tag}_${System.currentTimeMillis()}_${file.name}")
                file.copyTo(dest, overwrite = true)
            }
        }
    }

    suspend fun loadManifest(): NotebookManifest = withContext(Dispatchers.IO) {
        if (manifestFile.exists()) {
            val primary = runCatching {
                val loaded = json.decodeFromString<NotebookManifest>(manifestFile.readText())
                if (loaded.pages.isEmpty()) null else loaded
            }.getOrNull()
            if (primary != null) return@withContext primary
            quarantineFile(manifestFile, "manifest")
        }
        // Automatic recovery from rolling .bak if primary notebook.json was corrupted
        if (manifestBackupFile.exists()) {
            val recovered = runCatching {
                val loaded = json.decodeFromString<NotebookManifest>(manifestBackupFile.readText())
                if (loaded.pages.isEmpty()) null else loaded
            }.getOrNull()
            if (recovered != null) return@withContext recovered
        }
        NotebookManifest()
    }

    suspend fun saveManifest(manifest: NotebookManifest) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            if (manifestFile.exists()) {
                runCatching { manifestFile.copyTo(manifestBackupFile, overwrite = true) }
            }
            val tmp = File(rootDir, "notebook_${UUID.randomUUID()}.tmp")
            try {
                tmp.writeText(json.encodeToString(manifest))
                if (!tmp.renameTo(manifestFile)) {
                    tmp.copyTo(manifestFile, overwrite = true)
                    tmp.delete()
                }
            } finally {
                if (tmp.exists()) runCatching { tmp.delete() }
            }
        }
    }

    fun hasPageAnnotations(pageId: String): Boolean {
        val sf = File(strokesDir, "$pageId.json")
        if (sf.exists() && sf.length() > 4L) return true
        val of = File(overlaysDir, "$pageId.json")
        if (of.exists() && of.length() > 28L) return true
        return false
    }

    suspend fun savePageStrokes(pageId: String, strokes: List<Stroke>) = withContext(Dispatchers.IO) {
        val target = File(strokesDir, "$pageId.json")
        if (quarantinedPages.contains("strokes:$pageId") && target.exists()) {
            // Preserve quarantined original before writing user's new strokes
            quarantineFile(target, "presave_strokes_$pageId")
            quarantinedPages.remove("strokes:$pageId")
        }
        if (strokes.isEmpty()) {
            ioMutex.withLock {
                if (target.exists()) target.delete()
            }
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
        ioMutex.withLock {
            val tmp = File(strokesDir, "${pageId}_${UUID.randomUUID()}.tmp")
            try {
                tmp.writeText(json.encodeToString(records))
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            } finally {
                if (tmp.exists()) runCatching { tmp.delete() }
            }
        }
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
                        size = rec.size,
                        epsilon = rec.epsilon,
                    )
                    Stroke(brush = brush, inputs = inputs)
                }.getOrNull()
            }
        }.getOrElse {
            quarantinedPages.add("strokes:$pageId")
            quarantineFile(target, "corrupt_strokes_$pageId")
            emptyList()
        }
    }

    suspend fun savePageOverlays(pageId: String, overlays: PageOverlayData) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val target = File(overlaysDir, "$pageId.json")
            if (quarantinedPages.contains("overlays:$pageId") && target.exists()) {
                quarantineFile(target, "presave_overlays_$pageId")
                quarantinedPages.remove("overlays:$pageId")
            }
            if (overlays.shapes.isEmpty() && overlays.images.isEmpty() && overlays.textItems.isEmpty()) {
                if (target.exists()) target.delete()
                return@withLock
            }
            val tmp = File(overlaysDir, "${pageId}_${UUID.randomUUID()}.tmp")
            try {
                tmp.writeText(json.encodeToString(overlays))
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            } finally {
                if (tmp.exists()) runCatching { tmp.delete() }
            }
        }
    }

    suspend fun loadPageOverlays(pageId: String): PageOverlayData = withContext(Dispatchers.IO) {
        val target = File(overlaysDir, "$pageId.json")
        if (!target.exists()) return@withContext PageOverlayData()
        runCatching {
            json.decodeFromString<PageOverlayData>(target.readText())
        }.getOrElse {
            quarantinedPages.add("overlays:$pageId")
            quarantineFile(target, "corrupt_overlays_$pageId")
            PageOverlayData()
        }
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
        appContext.contentResolver.openOutputStream(destUri)?.use { rawOut ->
            ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
                rootDir.walkTopDown()
                    .filter { it.isFile && !it.name.endsWith(".tmp") && !it.name.endsWith(".bak") }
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

    suspend fun exportBackupZipToFile(destFile: File): Int = withContext(Dispatchers.IO) {
        var fileCount = 0
        FileOutputStream(destFile).use { rawOut ->
            ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
                rootDir.walkTopDown()
                    .filter { it.isFile && !it.name.endsWith(".tmp") && !it.name.endsWith(".bak") }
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

    suspend fun restoreBackupZip(srcUri: Uri): NotebookManifest = withContext(Dispatchers.IO) {
        val tempZip = File(appContext.cacheDir, "restore_uri_${System.currentTimeMillis()}.zip")
        try {
            appContext.contentResolver.openInputStream(srcUri)?.use { input ->
                FileOutputStream(tempZip).use { out -> input.copyTo(out) }
            } ?: error("Unable to read selected backup zip")
            restoreBackupZipFromFile(tempZip)
        } finally {
            tempZip.delete()
        }
    }

    /**
     * Atomic, rollback-safe restore: validates the extracted staging directory FIRST,
     * moves current notes to a safety rollback folder, swaps staging into place, and
     * rolls back cleanly if anything fails — current notes are NEVER wiped mid-restore.
     */
    suspend fun restoreBackupZipFromFile(srcFile: File): NotebookManifest = withContext(Dispatchers.IO) {
        val ts = System.currentTimeMillis()
        val stagingDir = File(appContext.filesDir, "restore_staging_$ts").apply { mkdirs() }
        val rollbackDir = File(appContext.filesDir, "notebook_m2_rollback_$ts")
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

            // Validate manifest BEFORE touching live notes!
            val stagedManifestFile = File(stagingDir, "notebook.json")
            if (!stagedManifestFile.exists()) error("Invalid backup: missing notebook.json")
            val validated = json.decodeFromString<NotebookManifest>(stagedManifestFile.readText())
            if (validated.pages.isEmpty()) error("Invalid backup: notebook has 0 pages")

            // Ensure required subdirectories exist in staging
            File(stagingDir, "assets").mkdirs()
            File(stagingDir, "strokes").mkdirs()
            File(stagingDir, "overlays").mkdirs()

            // Atomic directory swap with rollback protection
            val movedOld = if (rootDir.exists()) rootDir.renameTo(rollbackDir) else true
            if (!movedOld) error("Could not safeguard current notebook before restore")

            if (!stagingDir.renameTo(rootDir)) {
                // Roll back immediately!
                rollbackDir.renameTo(rootDir)
                error("Could not activate restored notebook; previous notes preserved")
            }

            rollbackDir.deleteRecursively()
            quarantinedPages.clear()
            validated
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            if (!rootDir.exists() && rollbackDir.exists()) {
                rollbackDir.renameTo(rootDir)
            }
            throw t
        }
    }
}
