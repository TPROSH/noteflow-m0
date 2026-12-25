package com.noteflow.m2

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PageIndexRecord(
    val pageId: String,
    val pageNumber: Int,
    val title: String,
    val recognizedText: String,
    val latexEquations: String,
    val tags: List<String>,
    val backlinks: List<String>,
    val updatedAtMs: Long,
)

data class SearchHit(
    val pageId: String,
    val pageNumber: Int,
    val title: String,
    val snippet: String,
    val latexEquations: String,
    val tags: List<String>,
)

/**
 * 100% Offline SQLite FTS4 full-text search index & metadata database for Student Notes.
 * Uses FTS4 (universal across all Android/MediaTek SQLite builds, avoiding FTS5 crashes)
 * with automatic runCatching fallback to indexed LIKE queries on pages_meta.
 */
class SearchIndexDb(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    val krgStore: KnowledgeGraphStore = KnowledgeGraphStore(context.applicationContext)

    companion object {
        private const val DB_NAME = "student_notes_index_v2.db"
        private const val DB_VERSION = 2
    }

    @Volatile
    private var ftsAvailable: Boolean = true

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS pages_meta (
                page_id TEXT PRIMARY KEY,
                page_number INTEGER NOT NULL,
                title TEXT NOT NULL,
                recognized_text TEXT NOT NULL,
                latex_equations TEXT NOT NULL,
                tags_csv TEXT NOT NULL,
                backlinks_csv TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        ftsAvailable = runCatching {
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS pages_fts USING fts4(
                    page_id,
                    title,
                    recognized_text,
                    latex_equations,
                    tags_csv
                )
                """.trimIndent(),
            )
            true
        }.getOrDefault(false)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        runCatching { db.execSQL("DROP TABLE IF EXISTS pages_fts") }
        runCatching { db.execSQL("DROP TABLE IF EXISTS pages_meta") }
        onCreate(db)
    }

    suspend fun upsertPage(record: PageIndexRecord) = withContext(Dispatchers.IO) {
        runCatching {
            val db = writableDatabase
            val tagsCsv = record.tags.map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }.distinct().joinToString(",")
            val linksCsv = record.backlinks.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(",")

            db.beginTransaction()
            try {
                val cv = ContentValues().apply {
                    put("page_id", record.pageId)
                    put("page_number", record.pageNumber)
                    put("title", record.title)
                    put("recognized_text", record.recognizedText)
                    put("latex_equations", record.latexEquations)
                    put("tags_csv", tagsCsv)
                    put("backlinks_csv", linksCsv)
                    put("updated_at_ms", record.updatedAtMs)
                }
                db.insertWithOnConflict("pages_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

                if (ftsAvailable) {
                    runCatching {
                        db.delete("pages_fts", "page_id = ?", arrayOf(record.pageId))
                        val ftsCv = ContentValues().apply {
                            put("page_id", record.pageId)
                            put("title", record.title)
                            put("recognized_text", record.recognizedText)
                            put("latex_equations", record.latexEquations)
                            put("tags_csv", tagsCsv.replace(",", " "))
                        }
                        db.insert("pages_fts", null, ftsCv)
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        krgStore.indexPageIntoGraph(record)
    }

    suspend fun getPage(pageId: String): PageIndexRecord? = withContext(Dispatchers.IO) {
        runCatching {
            readableDatabase.rawQuery(
                "SELECT page_id, page_number, title, recognized_text, latex_equations, tags_csv, backlinks_csv, updated_at_ms FROM pages_meta WHERE page_id = ?",
                arrayOf(pageId),
            ).use { c ->
                if (!c.moveToFirst()) return@runCatching null
                cursorToRecord(c)
            }
        }.getOrNull()
    }

    suspend fun getAllPages(): List<PageIndexRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val out = mutableListOf<PageIndexRecord>()
            readableDatabase.rawQuery(
                "SELECT page_id, page_number, title, recognized_text, latex_equations, tags_csv, backlinks_csv, updated_at_ms FROM pages_meta ORDER BY page_number ASC",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    out += cursorToRecord(c)
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    suspend fun deletePage(pageId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val db = writableDatabase
            db.delete("pages_meta", "page_id = ?", arrayOf(pageId))
            if (ftsAvailable) {
                runCatching { db.delete("pages_fts", "page_id = ?", arrayOf(pageId)) }
            }
        }
        krgStore.markPageDeleted(pageId)
    }

    suspend fun search(rawQuery: String): List<SearchHit> = withContext(Dispatchers.IO) {
        val cleaned = rawQuery.trim()
        if (cleaned.isEmpty()) {
            return@withContext getAllPages().map { rec ->
                SearchHit(
                    pageId = rec.pageId,
                    pageNumber = rec.pageNumber,
                    title = rec.title,
                    snippet = rec.recognizedText.take(120).ifBlank { rec.latexEquations.take(120) },
                    latexEquations = rec.latexEquations,
                    tags = rec.tags,
                )
            }
        }

        val tokens = cleaned
            .replace("#", "")
            .split(Regex("\\s+"))
            .map { it.replace(Regex("[^a-zA-Z0-9_]"), "") }
            .filter { it.isNotBlank() }

        val results = mutableListOf<SearchHit>()
        val ftsMatched = if (ftsAvailable && tokens.isNotEmpty()) {
            val ftsQuery = tokens.joinToString(" ") { "$it*" }
            runCatching {
                readableDatabase.rawQuery(
                    """
                    SELECT m.page_id, m.page_number, m.title,
                           m.recognized_text, m.latex_equations, m.tags_csv
                    FROM pages_fts
                    JOIN pages_meta m ON m.page_id = pages_fts.page_id
                    WHERE pages_fts MATCH ?
                    ORDER BY m.page_number ASC
                    LIMIT 50
                    """.trimIndent(),
                    arrayOf(ftsQuery),
                ).use { c ->
                    while (c.moveToNext()) {
                        val recText = c.getString(3).orEmpty()
                        val latex = c.getString(4).orEmpty()
                        val tags = c.getString(5).orEmpty().split(",").filter { it.isNotBlank() }
                        results += SearchHit(
                            pageId = c.getString(0),
                            pageNumber = c.getInt(1),
                            title = c.getString(2),
                            snippet = recText.take(120).ifBlank { latex.take(120) },
                            latexEquations = latex,
                            tags = tags,
                        )
                    }
                }
                results.isNotEmpty()
            }.getOrDefault(false)
        } else {
            false
        }

        if (!ftsMatched) {
            runCatching {
                val likeArg = "%$cleaned%"
                readableDatabase.rawQuery(
                    """
                    SELECT page_id, page_number, title, recognized_text, latex_equations, tags_csv
                    FROM pages_meta
                    WHERE title LIKE ? OR recognized_text LIKE ? OR latex_equations LIKE ? OR tags_csv LIKE ?
                    ORDER BY page_number ASC
                    LIMIT 50
                    """.trimIndent(),
                    arrayOf(likeArg, likeArg, likeArg, likeArg),
                ).use { c ->
                    while (c.moveToNext()) {
                        val recText = c.getString(3).orEmpty()
                        val latex = c.getString(4).orEmpty()
                        val tags = c.getString(5).orEmpty().split(",").filter { it.isNotBlank() }
                        results += SearchHit(
                            pageId = c.getString(0),
                            pageNumber = c.getInt(1),
                            title = c.getString(2),
                            snippet = recText.take(120).ifBlank { latex.take(120) },
                            latexEquations = latex,
                            tags = tags,
                        )
                    }
                }
            }
        }
        results.distinctBy { it.pageId }
    }

    private fun cursorToRecord(c: android.database.Cursor): PageIndexRecord {
        val tags = c.getString(5).orEmpty().split(",").filter { it.isNotBlank() }
        val links = c.getString(6).orEmpty().split(",").filter { it.isNotBlank() }
        return PageIndexRecord(
            pageId = c.getString(0),
            pageNumber = c.getInt(1),
            title = c.getString(2),
            recognizedText = c.getString(3),
            latexEquations = c.getString(4),
            tags = tags,
            backlinks = links,
            updatedAtMs = c.getLong(7),
        )
    }
}
