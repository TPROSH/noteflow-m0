package com.noteflow.m2

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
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
 * M3 Google Drive Sync Engine (drive.file scope via Google Identity AuthorizationClient).
 * Zero bloated SDK dependencies: uses pure Android HttpURLConnection against Drive REST API v3.
 * Folder layout inside user's Google Drive:
 *   Noteflow/
 *     Notebooks/<Title>.noteflow.zip   (editable sync bundle, debounced 5-min auto-sync)
 *     Exports/<Title>.pdf              (laptop-readable flattened PDF)
 */
class DriveSyncManager(private val context: Context) {

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        private const val PREFS_NAME = "noteflow_drive_sync"
        private const val KEY_AUTO_SYNC = "auto_sync_enabled"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
        private const val KEY_CONNECTED = "was_connected"
        private const val ROOT_FOLDER_NAME = "Noteflow"
        private const val NOTEBOOKS_SUBFOLDER = "Notebooks"
        private const val EXPORTS_SUBFOLDER = "Exports"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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
                    "OAuth setup needed: register com.noteflow.m2 + GitHub Actions SHA-1 in Google Cloud Console."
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

    suspend fun syncNotebookAndPdfToDrive(
        accessToken: String,
        manifest: NotebookManifest,
        store: NotebookStore,
        bitmapCache: PageBitmapCache,
        alsoExportPdf: Boolean = true,
    ): String = withContext(Dispatchers.IO) {
        val safeTitle = manifest.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "My_Notebook" }
        val rootFolderId = findOrCreateFolder(accessToken, ROOT_FOLDER_NAME, parentId = null)
        val notebooksFolderId = findOrCreateFolder(accessToken, NOTEBOOKS_SUBFOLDER, parentId = rootFolderId)

        // 1. Export editable notebook bundle (.noteflow.zip) and upload/update in Noteflow/Notebooks/
        val tempZip = File(context.cacheDir, "drive_sync_${System.currentTimeMillis()}.noteflow.zip")
        val tempPdf = File(context.cacheDir, "drive_export_${System.currentTimeMillis()}.pdf")
        try {
            store.exportBackupZipToFile(tempZip)
            val zipFileName = "$safeTitle.noteflow.zip"
            uploadOrUpdateFile(
                accessToken = accessToken,
                folderId = notebooksFolderId,
                fileName = zipFileName,
                mimeType = "application/zip",
                file = tempZip,
            )

            // 2. Optionally flatten and upload laptop-readable PDF to Noteflow/Exports/
            if (alsoExportPdf) {
                val exportsFolderId = findOrCreateFolder(accessToken, EXPORTS_SUBFOLDER, parentId = rootFolderId)
                PdfExporter.exportNotebookToPdfFile(context, manifest, store, bitmapCache, tempPdf, annotatedOnly = manifest.pages.size > 20)
                uploadOrUpdateFile(
                    accessToken = accessToken,
                    folderId = exportsFolderId,
                    fileName = "$safeTitle.pdf",
                    mimeType = "application/pdf",
                    file = tempPdf,
                )
            }

            markSyncedNow()
            if (alsoExportPdf) {
                "Synced $zipFileName + laptop PDF to Drive/Noteflow"
            } else {
                "Synced $zipFileName to Drive/Noteflow/Notebooks"
            }
        } finally {
            tempZip.delete()
            tempPdf.delete()
        }
    }

    suspend fun restoreLatestNotebookFromDrive(
        accessToken: String,
        manifest: NotebookManifest,
        store: NotebookStore,
    ): NotebookManifest = withContext(Dispatchers.IO) {
        val safeTitle = manifest.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "My_Notebook" }
        val rootFolderId = findFileOrFolderId(accessToken, ROOT_FOLDER_NAME, isFolder = true, parentId = null)
            ?: error("No Noteflow folder found in Google Drive yet")
        val notebooksFolderId = findFileOrFolderId(accessToken, NOTEBOOKS_SUBFOLDER, isFolder = true, parentId = rootFolderId)
            ?: error("No Notebooks subfolder found in Drive/Noteflow")
        val zipFileId = findFileOrFolderId(accessToken, "$safeTitle.noteflow.zip", isFolder = false, parentId = notebooksFolderId)
            ?: error("No synced backup '$safeTitle.noteflow.zip' found in Drive")

        val tempZip = File(context.cacheDir, "drive_restore_${System.currentTimeMillis()}.zip")
        try {
            downloadFile(accessToken, zipFileId, tempZip)
            store.restoreBackupZipFromFile(tempZip)
        } finally {
            tempZip.delete()
        }
    }

    private fun findOrCreateFolder(accessToken: String, name: String, parentId: String?): String {
        val existing = findFileOrFolderId(accessToken, name, isFolder = true, parentId = parentId)
        if (existing != null) return existing

        val url = URL("https://www.googleapis.com/drive/v3/files?fields=id")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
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
    }

    private fun findFileOrFolderId(
        accessToken: String,
        name: String,
        isFolder: Boolean,
        parentId: String?,
    ): String? {
        val escapedName = name.replace("'", "\'")
        val clauses = mutableListOf(
            "name = '$escapedName'",
            "trashed = false",
        )
        if (isFolder) {
            clauses += "mimeType = 'application/vnd.google-apps.folder'"
        }
        if (parentId != null) {
            clauses += "'$parentId' in parents"
        }
        val q = URLEncoder.encode(clauses.joinToString(" and "), "UTF-8")
        val url = URL("https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,name,modifiedTime)&pageSize=5")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        val response = readResponseOrThrow(conn, "Search $name")
        val files = JSONObject(response).optJSONArray("files") ?: return null
        if (files.length() == 0) return null
        return files.getJSONObject(0).getString("id")
    }

    private fun uploadOrUpdateFile(
        accessToken: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        file: File,
    ): String {
        val existingId = findFileOrFolderId(accessToken, fileName, isFolder = false, parentId = folderId)
        val boundary = "noteflow_boundary_${System.currentTimeMillis()}"
        val endpoint = if (existingId != null) {
            "https://www.googleapis.com/upload/drive/v3/files/$existingId?uploadType=multipart&fields=id"
        } else {
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = if (existingId != null) "PATCH" else "POST"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            setChunkedStreamingMode(64 * 1024)
        }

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
    }

    private fun downloadFile(accessToken: String, fileId: String, destFile: File) {
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            val err = conn.errorStream?.bufferedReader()?.readText().orEmpty()
            error("Drive download failed ($code): $err")
        }
        conn.inputStream.use { input ->
            FileOutputStream(destFile).use { out -> input.copyTo(out) }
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
