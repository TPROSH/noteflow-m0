package com.noteflow.m2

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Student Notes Google Drive Sync Engine (drive.file scope via Google Identity AuthorizationClient).
 * Guaranteed SINGLE root folder ("Student Notes") via:
 *   1. Persisted folder IDs in SharedPreferences (re-validated before reuse)
 *   2. Process-wide Mutex preventing concurrent auto-sync + manual sync races
 *   3. Exact `'root' in parents` query when locating the root folder
 *
 * Drive layout:
 *   Student Notes/
 *     Exports/<Mirrored Main Menu Folders>/<Title>.pdf   (laptop-readable PDFs)
 *     Notebooks/library.json + <notebookId>.noteflow.zip (flat, fast editable backups)
 */
class DriveSyncManager(private val context: Context) {

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        private const val PREFS_NAME = "noteflow_drive_sync"
        private const val KEY_AUTO_SYNC = "auto_sync_enabled"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
        private const val KEY_CONNECTED = "was_connected"
        private const val KEY_ROOT_FOLDER_ID = "cached_root_folder_id"
        private const val KEY_NOTEBOOKS_FOLDER_ID = "cached_notebooks_folder_id"
        private const val KEY_EXPORTS_FOLDER_ID = "cached_exports_folder_id"
        private const val KEY_KRG_FOLDER_ID = "cached_krg_folder_id"
        private const val ROOT_FOLDER_NAME = "Student Notes"
        private const val NOTEBOOKS_SUBFOLDER = "Notebooks"
        private const val EXPORTS_SUBFOLDER = "Exports"
        private const val KRG_SUBFOLDER = "KnowledgeGraph"
        private const val KRG_FILE_NAME = "knowledge_graph.json"

        // Process-wide lock so overlapping auto-sync and manual sync can NEVER create duplicate folders
        private val syncMutex = Mutex()
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val krgStore = KnowledgeGraphStore(context.applicationContext)

    sealed class AuthOutcome {
        data class Token(val accessToken: String) : AuthOutcome()
        data class NeedsConsent(val pendingIntent: PendingIntent) : AuthOutcome()
        data class Failure(val message: String) : AuthOutcome()
    }

    fun isAutoSyncEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SYNC, true)

    fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }

    fun wasConnected(): Boolean = prefs.getBoolean(KEY_CONNECTED, false)

    fun formatLastSyncTime(): String {
        val ms = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
        if (ms <= 0L) return "Never synced"
        val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        return fmt.format(Date(ms))
    }

    private fun markSyncedNow() {
        prefs.edit()
            .putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis())
            .putBoolean(KEY_CONNECTED, true)
            .apply()
    }

    suspend fun requestDriveAuthorization(): AuthOutcome = suspendCancellableCoroutine { cont ->
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            .build()

        Identity.getAuthorizationClient(context)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pi = result.pendingIntent
                    if (pi != null) {
                        cont.resume(AuthOutcome.NeedsConsent(pi))
                    } else {
                        cont.resume(AuthOutcome.Failure("Google Drive consent intent unavailable"))
                    }
                } else {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        prefs.edit().putBoolean(KEY_CONNECTED, true).apply()
                        cont.resume(AuthOutcome.Token(token))
                    } else {
                        cont.resume(AuthOutcome.Failure("No access token returned from Google"))
                    }
                }
            }
            .addOnFailureListener { e ->
                val raw = e.localizedMessage ?: "Authorization failed"
                val friendly = if (raw.contains("DEVELOPER_ERROR") || raw.contains("10:")) {
                    "OAuth setup needed: register com.noteflow.m2 + permanent SHA-1 in Google Cloud Console."
                } else {
                    raw
                }
                cont.resume(AuthOutcome.Failure(friendly))
            }
    }

    fun extractTokenFromConsentResult(data: Intent?): Result<String> = runCatching {
        val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
        val token = result.accessToken ?: error("Google authorization returned no access token")
        prefs.edit().putBoolean(KEY_CONNECTED, true).apply()
        token
    }

    private fun resolveSingleRootFolders(accessToken: String): Triple<String, String, String> {
        val rootId = resolveCachedOrFindOrCreateFolder(
            accessToken = accessToken,
            prefKey = KEY_ROOT_FOLDER_ID,
            name = ROOT_FOLDER_NAME,
            parentId = null,
        )
        val notebooksId = resolveCachedOrFindOrCreateFolder(
            accessToken = accessToken,
            prefKey = KEY_NOTEBOOKS_FOLDER_ID,
            name = NOTEBOOKS_SUBFOLDER,
            parentId = rootId,
        )
        val exportsId = resolveCachedOrFindOrCreateFolder(
            accessToken = accessToken,
            prefKey = KEY_EXPORTS_FOLDER_ID,
            name = EXPORTS_SUBFOLDER,
            parentId = rootId,
        )
        return Triple(rootId, notebooksId, exportsId)
    }

    private fun resolveKrgFolderId(accessToken: String, rootId: String): String =
        resolveCachedOrFindOrCreateFolder(
            accessToken = accessToken,
            prefKey = KEY_KRG_FOLDER_ID,
            name = KRG_SUBFOLDER,
            parentId = rootId,
        )

    /**
     * Syncs the SQLite Knowledge Representation Graph (`knowledge_graph.json`) to
     * `Drive/Student Notes/KnowledgeGraph/knowledge_graph.json` using Drive REST API v3
     * with timestamp-based node/edge conflict resolution (`updatedAtMs` + `isDeleted` tombstones).
     */
    suspend fun syncKnowledgeGraphToDrive(accessToken: String): String = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val (rootId, _, _) = resolveSingleRootFolders(accessToken)
            syncKnowledgeGraphInternal(accessToken, rootId)
        }
    }

    private suspend fun syncKnowledgeGraphInternal(accessToken: String, rootId: String): String {
        val krgFolderId = resolveKrgFolderId(accessToken, rootId)
        val existingId = findFileOrFolderId(accessToken, KRG_FILE_NAME, isFolder = false, parentId = krgFolderId)

        val mergedJson = if (existingId != null) {
            val tempRemote = File(context.cacheDir, "krg_remote_${System.currentTimeMillis()}.json")
            try {
                downloadFile(accessToken, existingId, tempRemote)
                krgStore.mergeRemoteJson(tempRemote.readText())
            } finally {
                tempRemote.delete()
            }
        } else {
            krgStore.exportToJson()
        }

        val tempOut = File(context.cacheDir, "krg_upload_${System.currentTimeMillis()}.json")
        return try {
            tempOut.writeText(mergedJson)
            val fileId = uploadOrUpdateFile(
                accessToken = accessToken,
                folderId = krgFolderId,
                fileName = KRG_FILE_NAME,
                mimeType = "application/json",
                file = tempOut,
            )
            krgStore.recordDriveSyncState(fileId)
            "Synced knowledge_graph.json to Drive/Student Notes/KnowledgeGraph"
        } finally {
            tempOut.delete()
        }
    }

    private fun resolveCachedOrFindOrCreateFolder(
        accessToken: String,
        prefKey: String,
        name: String,
        parentId: String?,
    ): String {
        val cachedId = prefs.getString(prefKey, null)
        if (!cachedId.isNullOrBlank() && isFolderAlive(accessToken, cachedId)) {
            return cachedId
        }
        val foundOrCreated = findOrCreateFolder(accessToken, name, parentId)
        prefs.edit().putString(prefKey, foundOrCreated).apply()
        return foundOrCreated
    }

    private fun isFolderAlive(accessToken: String, folderId: String): Boolean {
        return runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/files/$folderId?fields=id,trashed,mimeType")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching false
                val body = conn.inputStream.bufferedReader().readText()
                val obj = JSONObject(body)
                !obj.optBoolean("trashed", false) &&
                    obj.optString("mimeType") == "application/vnd.google-apps.folder"
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    suspend fun syncNotebookAndPdfToDrive(
        accessToken: String,
        manifest: NotebookManifest,
        store: NotebookStore,
        bitmapCache: PageBitmapCache,
        alsoExportPdf: Boolean = true,
        folderPathSegments: List<String> = emptyList(),
        notebookTitleOverride: String? = null,
    ): String = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val displayTitle = (notebookTitleOverride ?: manifest.title).ifBlank { "My_Notebook" }
            val safeTitle = sanitizeDriveName(displayTitle)
            val (rootFolderId, notebooksFolderId, exportsRootId) = resolveSingleRootFolders(accessToken)

            val tempZip = File(context.cacheDir, "drive_sync_${System.currentTimeMillis()}.noteflow.zip")
            val tempPdf = File(context.cacheDir, "drive_export_${System.currentTimeMillis()}.pdf")
            try {
                store.exportBackupZipToFile(tempZip)
                val zipFileName = if (store.notebookId == NotebookStore.DEFAULT_NOTEBOOK_ID) {
                    "$safeTitle.noteflow.zip"
                } else {
                    "${store.notebookId}.noteflow.zip"
                }
                uploadOrUpdateFile(
                    accessToken = accessToken,
                    folderId = notebooksFolderId,
                    fileName = zipFileName,
                    mimeType = "application/zip",
                    file = tempZip,
                )

                if (alsoExportPdf) {
                    val targetExportFolderId = ensureNestedFolders(accessToken, exportsRootId, folderPathSegments, mutableMapOf())
                    PdfExporter.exportNotebookToPdfFile(
                        context = context,
                        manifest = manifest,
                        store = store,
                        bitmapCache = bitmapCache,
                        destFile = tempPdf,
                        annotatedOnly = manifest.pages.size > 20,
                    )
                    uploadOrUpdateFile(
                        accessToken = accessToken,
                        folderId = targetExportFolderId,
                        fileName = "$safeTitle.pdf",
                        mimeType = "application/pdf",
                        file = tempPdf,
                    )
                }

                runCatching { syncKnowledgeGraphInternal(accessToken, rootFolderId) }
                markSyncedNow()
                val pathLabel = if (folderPathSegments.isEmpty()) {
                    "Drive/Student Notes/Exports"
                } else {
                    "Drive/Student Notes/Exports/${folderPathSegments.joinToString("/")}"
                }
                if (alsoExportPdf) {
                    "Synced $safeTitle.pdf to $pathLabel"
                } else {
                    "Synced backup to Drive/Student Notes/Notebooks"
                }
            } finally {
                tempZip.delete()
                tempPdf.delete()
            }
        }
    }

    suspend fun syncWholeLibraryToDrive(
        accessToken: String,
        libraryStore: LibraryStore,
        libraryManifest: LibraryManifest,
        onProgress: (String) -> Unit = {},
    ): LibraryManifest = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val (rootFolderId, notebooksFolderId, exportsRootId) = resolveSingleRootFolders(accessToken)
            val folderCache = mutableMapOf<String, String>()

            onProgress("Mirroring ${libraryManifest.folders.size} folder(s) in Exports...")
            libraryManifest.folders.forEach { folder ->
                val segments = libraryStore.folderPathSegments(libraryManifest, folder.id)
                ensureNestedFolders(accessToken, exportsRootId, segments, folderCache)
            }

            val now = System.currentTimeMillis()
            val updatedNotebooks = mutableListOf<LibraryNotebookEntry>()
            libraryManifest.notebooks.forEachIndexed { idx, entry ->
                onProgress("Syncing (${idx + 1}/${libraryManifest.notebooks.size}): ${entry.title}...")
                val nbStore = NotebookStore(context, entry.id)
                val nbCache = PageBitmapCache(nbStore)
                try {
                    val nbManifest = nbStore.loadManifest().copy(title = entry.title)
                    val safeTitle = sanitizeDriveName(entry.title)
                    val segments = libraryStore.folderPathSegments(libraryManifest, entry.folderId)
                    val targetExportFolderId = ensureNestedFolders(accessToken, exportsRootId, segments, folderCache)

                    val tempZip = File(context.cacheDir, "lib_sync_${entry.id}_${System.currentTimeMillis()}.noteflow.zip")
                    val tempPdf = File(context.cacheDir, "lib_pdf_${entry.id}_${System.currentTimeMillis()}.pdf")
                    try {
                        nbStore.exportBackupZipToFile(tempZip)
                        val zipName = if (entry.id == NotebookStore.DEFAULT_NOTEBOOK_ID) {
                            "$safeTitle.noteflow.zip"
                        } else {
                            "${entry.id}.noteflow.zip"
                        }
                        uploadOrUpdateFile(accessToken, notebooksFolderId, zipName, "application/zip", tempZip)

                        PdfExporter.exportNotebookToPdfFile(
                            context = context,
                            manifest = nbManifest,
                            store = nbStore,
                            bitmapCache = nbCache,
                            destFile = tempPdf,
                            annotatedOnly = nbManifest.pages.size > 20,
                        )
                        uploadOrUpdateFile(accessToken, targetExportFolderId, "$safeTitle.pdf", "application/pdf", tempPdf)
                    } finally {
                        tempZip.delete()
                        tempPdf.delete()
                    }
                    updatedNotebooks += entry.copy(lastSyncedAtMs = now)
                } finally {
                    nbCache.closeAll()
                }
            }

            val finalManifest = libraryManifest.copy(notebooks = updatedNotebooks)
            libraryStore.saveLibrary(finalManifest)
            val libFile = libraryStore.libraryJsonFile()
            if (libFile.exists()) {
                uploadOrUpdateFile(accessToken, notebooksFolderId, "library.json", "application/json", libFile)
            }

            onProgress("Merging & syncing Knowledge Graph (knowledge_graph.json)...")
            runCatching { syncKnowledgeGraphInternal(accessToken, rootFolderId) }
            markSyncedNow()
            finalManifest
        }
    }

    suspend fun restoreLatestNotebookFromDrive(
        accessToken: String,
        manifest: NotebookManifest,
        store: NotebookStore,
    ): NotebookManifest = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val safeTitle = sanitizeDriveName(manifest.title.ifBlank { "My_Notebook" })
            val (_, notebooksFolderId, _) = resolveSingleRootFolders(accessToken)
            val preferredZip = if (store.notebookId == NotebookStore.DEFAULT_NOTEBOOK_ID) {
                "$safeTitle.noteflow.zip"
            } else {
                "${store.notebookId}.noteflow.zip"
            }
            val zipFileId = findFileOrFolderId(accessToken, preferredZip, isFolder = false, parentId = notebooksFolderId)
                ?: findFileOrFolderId(accessToken, "$safeTitle.noteflow.zip", isFolder = false, parentId = notebooksFolderId)
                ?: error("No synced backup '$preferredZip' found in Drive/Student Notes/Notebooks")

            val tempZip = File(context.cacheDir, "drive_restore_${System.currentTimeMillis()}.zip")
            try {
                downloadFile(accessToken, zipFileId, tempZip)
                store.restoreBackupZipFromFile(tempZip)
            } finally {
                tempZip.delete()
            }
        }
    }

    suspend fun restoreWholeLibraryFromDrive(
        accessToken: String,
        libraryStore: LibraryStore,
        onProgress: (String) -> Unit = {},
    ): LibraryManifest = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            val (rootFolderId, notebooksFolderId, _) = resolveSingleRootFolders(accessToken)
            val libFileId = findFileOrFolderId(accessToken, "library.json", isFolder = false, parentId = notebooksFolderId)
                ?: error("No library.json found in Drive/Student Notes/Notebooks yet. Run Sync All first.")

            val tempLib = File(context.cacheDir, "restore_library_${System.currentTimeMillis()}.json")
            val restoredManifest = try {
                downloadFile(accessToken, libFileId, tempLib)
                libraryStore.importLibraryJson(tempLib.readText())
            } finally {
                tempLib.delete()
            }

            restoredManifest.notebooks.forEachIndexed { idx, entry ->
                onProgress("Restoring (${idx + 1}/${restoredManifest.notebooks.size}): ${entry.title}...")
                val safeTitle = sanitizeDriveName(entry.title)
                val zipName = if (entry.id == NotebookStore.DEFAULT_NOTEBOOK_ID) {
                    "$safeTitle.noteflow.zip"
                } else {
                    "${entry.id}.noteflow.zip"
                }
                val zipId = findFileOrFolderId(accessToken, zipName, isFolder = false, parentId = notebooksFolderId)
                    ?: findFileOrFolderId(accessToken, "$safeTitle.noteflow.zip", isFolder = false, parentId = notebooksFolderId)
                if (zipId != null) {
                    val tempZip = File(context.cacheDir, "restore_nb_${entry.id}_${System.currentTimeMillis()}.zip")
                    try {
                        downloadFile(accessToken, zipId, tempZip)
                        NotebookStore(context, entry.id).restoreBackupZipFromFile(tempZip)
                    } finally {
                        tempZip.delete()
                    }
                }
            }
            onProgress("Restoring Knowledge Graph from Drive...")
            runCatching { syncKnowledgeGraphInternal(accessToken, rootFolderId) }
            restoredManifest
        }
    }

    private fun ensureNestedFolders(
        accessToken: String,
        rootId: String,
        segments: List<String>,
        cache: MutableMap<String, String>,
    ): String {
        var parentId = rootId
        val pathBuilder = StringBuilder()
        for (rawSeg in segments) {
            val seg = sanitizeDriveFolderName(rawSeg)
            pathBuilder.append('/').append(seg)
            val key = pathBuilder.toString()
            parentId = cache[key] ?: findOrCreateFolder(accessToken, seg, parentId).also { cache[key] = it }
        }
        return parentId
    }

    private fun sanitizeDriveName(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").replace(Regex("\\s+"), "_").ifBlank { "My_Notebook" }

    private fun sanitizeDriveFolderName(raw: String): String =
        raw.trim().replace(Regex("[/\\\\]"), "-").ifBlank { "Folder" }

    private fun findOrCreateFolder(accessToken: String, name: String, parentId: String?): String {
        val existing = findFileOrFolderId(accessToken, name, isFolder = true, parentId = parentId)
        if (existing != null) return existing

        val url = URL("https://www.googleapis.com/drive/v3/files?fields=id")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        try {
            val body = JSONObject().apply {
                put("name", name)
                put("mimeType", "application/vnd.google-apps.folder")
                if (parentId != null) {
                    put("parents", JSONArray().put(parentId))
                }
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val response = readResponseOrThrow(conn, "Create folder $name")
            return JSONObject(response).getString("id")
        } finally {
            conn.disconnect()
        }
    }

    private fun findFileOrFolderId(
        accessToken: String,
        name: String,
        isFolder: Boolean,
        parentId: String?,
    ): String? {
        val escapedName = name.replace("\\", "\\\\").replace("'", "\\'")
        val clauses = mutableListOf(
            "name = '$escapedName'",
            "trashed = false",
        )
        if (isFolder) {
            clauses += "mimeType = 'application/vnd.google-apps.folder'"
        }
        if (parentId != null) {
            clauses += "'$parentId' in parents"
        } else {
            clauses += "'root' in parents"
        }
        val q = URLEncoder.encode(clauses.joinToString(" and "), "UTF-8")
        val url = URL("https://www.googleapis.com/drive/v3/files?q=$q&orderBy=createdTime%20asc&fields=files(id,name,modifiedTime)&pageSize=5")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val response = readResponseOrThrow(conn, "Search $name")
            val files = JSONObject(response).optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            return files.getJSONObject(0).getString("id")
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadOrUpdateFile(
        accessToken: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        file: File,
    ): String {
        val existingId = findFileOrFolderId(accessToken, fileName, isFolder = false, parentId = folderId)
        val boundary = "student_notes_boundary_${System.currentTimeMillis()}"
        val endpoint = if (existingId != null) {
            "https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=multipart&fields=id"
        } else {
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            if (existingId != null) {
                setRequestProperty("X-HTTP-Method-Override", "PATCH")
            }
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 90_000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            setChunkedStreamingMode(64 * 1024)
        }

        try {
            val metadata = JSONObject().apply {
                put("name", fileName)
                put("mimeType", mimeType)
                if (existingId == null) {
                    put("parents", JSONArray().put(folderId))
                }
            }

            BufferedOutputStream(conn.outputStream).use { out ->
                out.write("--$boundary\r\n".toByteArray())
                out.write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray())
                out.write(metadata.toString().toByteArray(Charsets.UTF_8))
                out.write("\r\n--$boundary\r\n".toByteArray())
                out.write("Content-Type: $mimeType\r\n\r\n".toByteArray())
                file.inputStream().use { input -> input.copyTo(out) }
                out.write("\r\n--$boundary--\r\n".toByteArray())
                out.flush()
            }

            val response = readResponseOrThrow(conn, "Upload $fileName")
            return JSONObject(response).getString("id")
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadFile(accessToken: String, fileId: String, destFile: File) {
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 90_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                error("Drive download failed ($code): $err")
            }
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { out -> input.copyTo(out) }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readResponseOrThrow(conn: HttpURLConnection, label: String): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.readText().orEmpty()
        if (code !in 200..299) {
            error("$label failed (HTTP $code): ${text.take(240)}")
        }
        return text
    }
}
