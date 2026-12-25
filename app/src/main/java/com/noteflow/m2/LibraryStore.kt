package com.noteflow.m2

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class LibraryFolder(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val parentFolderId: String? = null,
    val colorArgb: Int = 0xFF1E88E5.toInt(),
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class LibraryNotebookEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val folderId: String? = null,
    val isPdfNotebook: Boolean = false,
    val coverColorArgb: Int = 0xFF39FF14.toInt(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val lastSyncedAtMs: Long = 0L,
)

@Serializable
data class LibraryManifest(
    val folders: List<LibraryFolder> = emptyList(),
    val notebooks: List<LibraryNotebookEntry> = listOf(
        LibraryNotebookEntry(
            id = NotebookStore.DEFAULT_NOTEBOOK_ID,
            title = "My Notebook",
            folderId = null,
            isPdfNotebook = false,
        ),
    ),
)

class LibraryStore(private val context: Context) {

    private val file = File(context.filesDir, "student_notes_library.json")
    private val backupFile = File(context.filesDir, "student_notes_library.json.bak")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun libraryJsonFile(): File = file

    suspend fun loadLibrary(): LibraryManifest = withContext(Dispatchers.IO) {
        if (file.exists()) {
            val loaded = runCatching { json.decodeFromString<LibraryManifest>(file.readText()) }.getOrNull()
            if (loaded != null) return@withContext ensureDefaultNotebook(loaded)
        }
        if (backupFile.exists()) {
            val recovered = runCatching { json.decodeFromString<LibraryManifest>(backupFile.readText()) }.getOrNull()
            if (recovered != null) return@withContext ensureDefaultNotebook(recovered)
        }
        val initial = LibraryManifest()
        saveLibrary(initial)
        initial
    }

    suspend fun saveLibrary(manifest: LibraryManifest) = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = json.encodeToString(manifest)
            val tmp = File(context.filesDir, "student_notes_library.json.tmp")
            tmp.writeText(encoded)
            if (file.exists()) {
                runCatching { file.copyTo(backupFile, overwrite = true) }
            }
            if (!tmp.renameTo(file)) {
                file.writeText(encoded)
                tmp.delete()
            }
        }
    }

    suspend fun importLibraryJson(rawJson: String): LibraryManifest = withContext(Dispatchers.IO) {
        val parsed = json.decodeFromString<LibraryManifest>(rawJson)
        val merged = ensureDefaultNotebook(parsed)
        saveLibrary(merged)
        merged
    }

    fun folderPathSegments(manifest: LibraryManifest, folderId: String?): List<String> {
        if (folderId == null) return emptyList()
        val byId = manifest.folders.associateBy { it.id }
        val segments = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        var cur: String? = folderId
        while (cur != null && cur !in visited) {
            visited += cur
            val folder = byId[cur] ?: break
            segments += folder.name
            cur = folder.parentFolderId
        }
        return segments.reversed()
    }

    fun breadcrumbFolders(manifest: LibraryManifest, currentFolderId: String?): List<LibraryFolder> {
        if (currentFolderId == null) return emptyList()
        val byId = manifest.folders.associateBy { it.id }
        val chain = mutableListOf<LibraryFolder>()
        val visited = mutableSetOf<String>()
        var cur: String? = currentFolderId
        while (cur != null && cur !in visited) {
            visited += cur
            val folder = byId[cur] ?: break
            chain += folder
            cur = folder.parentFolderId
        }
        return chain.reversed()
    }

    fun deleteNotebookFiles(notebookId: String) {
        if (notebookId == NotebookStore.DEFAULT_NOTEBOOK_ID) return
        runCatching {
            File(File(context.filesDir, "student_notes_notebooks"), notebookId).deleteRecursively()
        }
    }

    private fun ensureDefaultNotebook(m: LibraryManifest): LibraryManifest {
        return if (m.notebooks.isEmpty() && m.folders.isEmpty()) {
            LibraryManifest()
        } else {
            m
        }
    }
}
