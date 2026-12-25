package com.noteflow.m1

import android.content.Context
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class NotebookStore(context: Context) {

    private val rootDir = File(context.filesDir, "notebook_m1").apply { mkdirs() }
    val assetsDir = File(rootDir, "assets").apply { mkdirs() }
    private val strokesDir = File(rootDir, "strokes").apply { mkdirs() }
    private val manifestFile = File(rootDir, "notebook.json")

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    suspend fun loadManifest(): NotebookManifest = withContext(Dispatchers.IO) {
        if (!manifestFile.exists()) {
            return@withContext NotebookManifest()
        }
        runCatching {
            val loaded = json.decodeFromString<NotebookManifest>(manifestFile.readText())
            if (loaded.pages.isEmpty()) NotebookManifest() else loaded
        }.getOrElse {
            NotebookManifest()
        }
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
                    colorArgb = stroke.brush.colorLong,
                    size = stroke.brush.size,
                    epsilon = stroke.brush.epsilon,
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
                        family = StockBrushes.pressurePen(),
                        color = Color(0xFF1A237E),
                        size = rec.size.coerceIn(1f, 60f),
                        epsilon = rec.epsilon.coerceIn(0.01f, rec.size.coerceAtLeast(0.1f)),
                    )
                    Stroke(brush = brush, inputs = inputs)
                }.getOrNull()
            }
        }.getOrElse { emptyList() }
    }

    suspend fun copyPageStrokes(fromPageId: String, toPageId: String) = withContext(Dispatchers.IO) {
        val src = File(strokesDir, "$fromPageId.json")
        val dst = File(strokesDir, "$toPageId.json")
        if (src.exists()) {
            src.copyTo(dst, overwrite = true)
        }
    }

    suspend fun deletePageStrokes(pageId: String) = withContext(Dispatchers.IO) {
        File(strokesDir, "$pageId.json").delete()
    }

    fun assetFile(assetName: String): File = File(assetsDir, assetName)
}
