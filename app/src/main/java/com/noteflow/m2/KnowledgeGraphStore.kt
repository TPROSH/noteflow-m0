package com.noteflow.m2

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
enum class KrgNodeType {
    NOTE,
    CONCEPT,
    ENTITY,
    FORMULA,
    TAG,
}

@Serializable
enum class KrgRelationType {
    IS_A,
    PART_OF,
    CAUSES,
    DEPENDS_ON,
    RELATES_TO,
    MENTIONED_IN,
    DERIVED_FROM,
}

@Serializable
data class KrgNodeRecord(
    val id: String,
    val label: String,
    val type: KrgNodeType,
    val aliases: List<String> = emptyList(),
    val summary: String = "",
    val sourceNoteId: String = "",
    val sourcePageId: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)

@Serializable
data class KrgEdgeRecord(
    val id: String,
    val sourceNodeId: String,
    val targetNodeId: String,
    val relationType: KrgRelationType,
    val weight: Float = 0.8f,
    val evidenceSnippet: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)

@Serializable
data class KrgExportDocument(
    val schemaVersion: Int = 1,
    val lastModifiedMs: Long = System.currentTimeMillis(),
    val nodes: List<KrgNodeRecord> = emptyList(),
    val edges: List<KrgEdgeRecord> = emptyList(),
)

/**
 * Persistent SQLite Knowledge Representation Graph (KRG) Store & Offline Triple Extractor.
 * Stores typed property-graph nodes (`kg_nodes`), semantic edges (`kg_edges` with indices),
 * and Drive sync metadata (`kg_sync_state`). Supports deterministic `knowledge_graph.json`
 * serialization and timestamp-based conflict-resolution merges with soft-delete tombstones.
 */
class KnowledgeGraphStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION,
) {
    companion object {
        private const val DB_NAME = "student_notes_krg_v1.db"
        private const val DB_VERSION = 1

        private val json = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            encodeDefaults = true
        }

        private val STOP_WORDS = setOf(
            "the", "and", "for", "with", "that", "this", "from", "into", "when", "then",
            "page", "note", "notes", "ruled", "blank", "using", "where", "which", "have",
            "been", "will", "would", "could", "should", "about", "there", "their", "these",
            "those", "over", "under", "between", "through", "during", "before", "after",
        )

        private val TRIPLE_PATTERNS: List<Pair<Regex, KrgRelationType>> = listOf(
            Regex("""([A-Za-z][A-Za-z0-9\s\-]{2,32})\s+(?:is\s+a|is\s+an|are)\s+([A-Za-z][A-Za-z0-9\s\-]{2,32})""", RegexOption.IGNORE_CASE) to KrgRelationType.IS_A,
            Regex("""([A-Za-z][A-Za-z0-9\s\-]{2,32})\s+(?:causes|leads\s+to|produces|->|=>)\s+([A-Za-z][A-Za-z0-9\s\-]{2,32})""", RegexOption.IGNORE_CASE) to KrgRelationType.CAUSES,
            Regex("""([A-Za-z][A-Za-z0-9\s\-]{2,32})\s+(?:depends\s+on|requires|needs)\s+([A-Za-z][A-Za-z0-9\s\-]{2,32})""", RegexOption.IGNORE_CASE) to KrgRelationType.DEPENDS_ON,
            Regex("""([A-Za-z][A-Za-z0-9\s\-]{2,32})\s+(?:is\s+part\s+of|belongs\s+to|contains)\s+([A-Za-z][A-Za-z0-9\s\-]{2,32})""", RegexOption.IGNORE_CASE) to KrgRelationType.PART_OF,
            Regex("""([A-Za-z][A-Za-z0-9\s\-]{2,32})\s+(?:derived\s+from|follows\s+from)\s+([A-Za-z][A-Za-z0-9\s\-]{2,32})""", RegexOption.IGNORE_CASE) to KrgRelationType.DERIVED_FROM,
        )

        fun canonicalSlug(raw: String): String =
            raw.trim()
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(48)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS kg_nodes (
                id TEXT PRIMARY KEY,
                label TEXT NOT NULL,
                type TEXT NOT NULL,
                aliases_json TEXT NOT NULL,
                summary TEXT NOT NULL,
                source_note_id TEXT NOT NULL,
                source_page_id TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL,
                is_deleted INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS kg_edges (
                id TEXT PRIMARY KEY,
                source_node_id TEXT NOT NULL,
                target_node_id TEXT NOT NULL,
                relation_type TEXT NOT NULL,
                weight REAL NOT NULL,
                evidence_snippet TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL,
                is_deleted INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_kg_edges_src ON kg_edges(source_node_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_kg_edges_dst ON kg_edges(target_node_id)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS kg_sync_state (
                sync_key TEXT PRIMARY KEY,
                drive_file_id TEXT NOT NULL,
                last_synced_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    /**
     * Extracts canonical NOTE, TAG, FORMULA, and CONCEPT nodes plus typed semantic triples
     * from a recognized handwritten/typed page and upserts them into SQLite.
     */
    suspend fun indexPageIntoGraph(
        record: PageIndexRecord,
        notebookId: String = "",
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val now = if (record.updatedAtMs > 0L) record.updatedAtMs else System.currentTimeMillis()
            val noteNodeId = "page:${record.pageId}"
            val nodesToUpsert = mutableListOf<KrgNodeRecord>()
            val edgesToUpsert = mutableListOf<KrgEdgeRecord>()

            nodesToUpsert += KrgNodeRecord(
                id = noteNodeId,
                label = record.title.ifBlank { "Page ${record.pageNumber}" },
                type = KrgNodeType.NOTE,
                summary = record.recognizedText.take(220),
                sourceNoteId = notebookId,
                sourcePageId = record.pageId,
                updatedAtMs = now,
                isDeleted = false,
            )

            // 1. Explicit #tags -> TAG nodes + MENTIONED_IN edges
            record.tags.forEach { rawTag ->
                val clean = rawTag.trim().removePrefix("#")
                val slug = canonicalSlug(clean)
                if (slug.isNotEmpty()) {
                    val tagId = "tag:$slug"
                    nodesToUpsert += KrgNodeRecord(
                        id = tagId,
                        label = "#$clean",
                        type = KrgNodeType.TAG,
                        aliases = listOf(clean.lowercase(Locale.US)),
                        summary = "Topic tag #$clean",
                        sourceNoteId = notebookId,
                        sourcePageId = record.pageId,
                        updatedAtMs = now,
                    )
                    edgesToUpsert += KrgEdgeRecord(
                        id = "edge:$noteNodeId:MENTIONED_IN:$tagId",
                        sourceNodeId = noteNodeId,
                        targetNodeId = tagId,
                        relationType = KrgRelationType.MENTIONED_IN,
                        weight = 0.85f,
                        evidenceSnippet = "#$clean",
                        updatedAtMs = now,
                    )
                }
            }

            // 2. LaTeX formulas -> FORMULA nodes + DERIVED_FROM edges
            record.latexEquations
                .lines()
                .map { it.trim() }
                .filter { it.length >= 3 }
                .distinct()
                .take(6)
                .forEach { eq ->
                    val slug = canonicalSlug(eq).ifBlank { eq.hashCode().toUInt().toString(16) }
                    val formulaId = "formula:$slug"
                    nodesToUpsert += KrgNodeRecord(
                        id = formulaId,
                        label = eq.take(26),
                        type = KrgNodeType.FORMULA,
                        summary = eq,
                        sourceNoteId = notebookId,
                        sourcePageId = record.pageId,
                        updatedAtMs = now,
                    )
                    edgesToUpsert += KrgEdgeRecord(
                        id = "edge:$formulaId:DERIVED_FROM:$noteNodeId",
                        sourceNodeId = formulaId,
                        targetNodeId = noteNodeId,
                        relationType = KrgRelationType.DERIVED_FROM,
                        weight = 0.9f,
                        evidenceSnippet = eq.take(80),
                        updatedAtMs = now,
                    )
                }

            // 3. Explicit [[Wiki-Links]] -> CONCEPT nodes + RELATES_TO edges
            record.backlinks.forEach { rawLink ->
                val clean = rawLink.trim()
                val slug = canonicalSlug(clean)
                if (slug.isNotEmpty() && !slug.startsWith("page_") && !Regex("^p\\d+$").matches(slug)) {
                    val conceptId = "concept:$slug"
                    nodesToUpsert += KrgNodeRecord(
                        id = conceptId,
                        label = clean.take(28),
                        type = KrgNodeType.CONCEPT,
                        aliases = listOf(clean.lowercase(Locale.US)),
                        summary = "Concept linked from ${record.title}",
                        sourceNoteId = notebookId,
                        sourcePageId = record.pageId,
                        updatedAtMs = now,
                    )
                    edgesToUpsert += KrgEdgeRecord(
                        id = "edge:$noteNodeId:RELATES_TO:$conceptId",
                        sourceNodeId = noteNodeId,
                        targetNodeId = conceptId,
                        relationType = KrgRelationType.RELATES_TO,
                        weight = 0.95f,
                        evidenceSnippet = "[[$clean]]",
                        updatedAtMs = now,
                    )
                }
            }

            // 4. Lightweight offline semantic triple extraction from handwritten/typed sentences
            val sentences = record.recognizedText
                .split(Regex("[.\n;]+"))
                .map { it.trim() }
                .filter { it.length in 8..160 }
                .take(24)

            for (sentence in sentences) {
                for ((pattern, relType) in TRIPLE_PATTERNS) {
                    val m = pattern.find(sentence) ?: continue
                    val subjRaw = m.groupValues[1].trim()
                    val objRaw = m.groupValues[2].trim()
                    val subjSlug = canonicalSlug(subjRaw)
                    val objSlug = canonicalSlug(objRaw)
                    if (subjSlug.length >= 3 && objSlug.length >= 3 &&
                        subjSlug != objSlug &&
                        subjSlug !in STOP_WORDS && objSlug !in STOP_WORDS
                    ) {
                        val subjId = "concept:$subjSlug"
                        val objId = "concept:$objSlug"
                        nodesToUpsert += KrgNodeRecord(
                            id = subjId,
                            label = subjRaw.take(26),
                            type = KrgNodeType.CONCEPT,
                            aliases = listOf(subjRaw.lowercase(Locale.US)),
                            summary = sentence.take(140),
                            sourceNoteId = notebookId,
                            sourcePageId = record.pageId,
                            updatedAtMs = now,
                        )
                        nodesToUpsert += KrgNodeRecord(
                            id = objId,
                            label = objRaw.take(26),
                            type = KrgNodeType.CONCEPT,
                            aliases = listOf(objRaw.lowercase(Locale.US)),
                            summary = sentence.take(140),
                            sourceNoteId = notebookId,
                            sourcePageId = record.pageId,
                            updatedAtMs = now,
                        )
                        edgesToUpsert += KrgEdgeRecord(
                            id = "edge:$subjId:${relType.name}:$objId",
                            sourceNodeId = subjId,
                            targetNodeId = objId,
                            relationType = relType,
                            weight = 0.9f,
                            evidenceSnippet = sentence.take(120),
                            updatedAtMs = now,
                        )
                        edgesToUpsert += KrgEdgeRecord(
                            id = "edge:$subjId:MENTIONED_IN:$noteNodeId",
                            sourceNodeId = subjId,
                            targetNodeId = noteNodeId,
                            relationType = KrgRelationType.MENTIONED_IN,
                            weight = 0.72f,
                            evidenceSnippet = sentence.take(90),
                            updatedAtMs = now,
                        )
                    }
                }
            }

            upsertBatch(nodesToUpsert, edgesToUpsert)
        }
    }

    /**
     * Marks a deleted page's NOTE node and incident edges with tombstones (`is_deleted = 1`)
     * so Drive sync propagates deletions cleanly instead of resurrecting stale nodes.
     */
    suspend fun markPageDeleted(pageId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val noteNodeId = "page:$pageId"
            val db = writableDatabase
            db.beginTransaction()
            try {
                val nodeCv = ContentValues().apply {
                    put("is_deleted", 1)
                    put("updated_at_ms", now)
                }
                db.update("kg_nodes", nodeCv, "id = ?", arrayOf(noteNodeId))
                val edgeCv = ContentValues().apply {
                    put("is_deleted", 1)
                    put("updated_at_ms", now)
                }
                db.update(
                    "kg_edges",
                    edgeCv,
                    "source_node_id = ? OR target_node_id = ?",
                    arrayOf(noteNodeId, noteNodeId),
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    suspend fun getActiveNodes(limit: Int = 200): List<KrgNodeRecord> = withContext(Dispatchers.IO) {
        getAllNodesInternal(includeDeleted = false, limit = limit)
    }

    suspend fun getActiveEdges(limit: Int = 400): List<KrgEdgeRecord> = withContext(Dispatchers.IO) {
        getAllEdgesInternal(includeDeleted = false, limit = limit)
    }

    suspend fun exportToJson(): String = withContext(Dispatchers.IO) {
        val doc = KrgExportDocument(
            schemaVersion = 1,
            lastModifiedMs = System.currentTimeMillis(),
            nodes = getAllNodesInternal(includeDeleted = true, limit = 5000),
            edges = getAllEdgesInternal(includeDeleted = true, limit = 10000),
        )
        json.encodeToString(doc)
    }

    /**
     * Node- and edge-level conflict resolution using `updatedAtMs` timestamps and
     * `isDeleted` tombstones: keeps the newer record per `id`, persists the merged
     * graph into SQLite, and returns the deterministic merged JSON for Drive upload.
     */
    suspend fun mergeRemoteJson(remoteJson: String): String = withContext(Dispatchers.IO) {
        val remote = runCatching { json.decodeFromString<KrgExportDocument>(remoteJson) }.getOrNull()
        if (remote == null) {
            return@withContext exportToJson()
        }

        val localNodes = getAllNodesInternal(includeDeleted = true, limit = 5000).associateBy { it.id }.toMutableMap()
        val localEdges = getAllEdgesInternal(includeDeleted = true, limit = 10000).associateBy { it.id }.toMutableMap()

        for (rNode in remote.nodes) {
            val existing = localNodes[rNode.id]
            if (existing == null || rNode.updatedAtMs > existing.updatedAtMs) {
                localNodes[rNode.id] = rNode
            } else if (rNode.updatedAtMs == existing.updatedAtMs && rNode.aliases.isNotEmpty()) {
                localNodes[rNode.id] = existing.copy(aliases = (existing.aliases + rNode.aliases).distinct())
            }
        }

        for (rEdge in remote.edges) {
            val existing = localEdges[rEdge.id]
            if (existing == null || rEdge.updatedAtMs > existing.updatedAtMs) {
                localEdges[rEdge.id] = rEdge
            }
        }

        val mergedNodes = localNodes.values.sortedBy { it.id }
        val mergedEdges = localEdges.values.sortedBy { it.id }
        upsertBatch(mergedNodes, mergedEdges)

        json.encodeToString(
            KrgExportDocument(
                schemaVersion = 1,
                lastModifiedMs = System.currentTimeMillis(),
                nodes = mergedNodes,
                edges = mergedEdges,
            ),
        )
    }

    suspend fun recordDriveSyncState(driveFileId: String, syncedAtMs: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            runCatching {
                val cv = ContentValues().apply {
                    put("sync_key", "primary_krg")
                    put("drive_file_id", driveFileId)
                    put("last_synced_ms", syncedAtMs)
                }
                writableDatabase.insertWithOnConflict("kg_sync_state", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }

    private fun upsertBatch(nodes: List<KrgNodeRecord>, edges: List<KrgEdgeRecord>) {
        if (nodes.isEmpty() && edges.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (node in nodes) {
                val cv = ContentValues().apply {
                    put("id", node.id)
                    put("label", node.label)
                    put("type", node.type.name)
                    put("aliases_json", json.encodeToString(node.aliases))
                    put("summary", node.summary)
                    put("source_note_id", node.sourceNoteId)
                    put("source_page_id", node.sourcePageId)
                    put("updated_at_ms", node.updatedAtMs)
                    put("is_deleted", if (node.isDeleted) 1 else 0)
                }
                db.insertWithOnConflict("kg_nodes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            for (edge in edges) {
                val cv = ContentValues().apply {
                    put("id", edge.id)
                    put("source_node_id", edge.sourceNodeId)
                    put("target_node_id", edge.targetNodeId)
                    put("relation_type", edge.relationType.name)
                    put("weight", edge.weight)
                    put("evidence_snippet", edge.evidenceSnippet)
                    put("updated_at_ms", edge.updatedAtMs)
                    put("is_deleted", if (edge.isDeleted) 1 else 0)
                }
                db.insertWithOnConflict("kg_edges", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun getAllNodesInternal(includeDeleted: Boolean, limit: Int): List<KrgNodeRecord> = runCatching {
        val out = mutableListOf<KrgNodeRecord>()
        val where = if (includeDeleted) "" else "WHERE is_deleted = 0"
        readableDatabase.rawQuery(
            "SELECT id, label, type, aliases_json, summary, source_note_id, source_page_id, updated_at_ms, is_deleted FROM kg_nodes $where ORDER BY updated_at_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val aliases = runCatching { json.decodeFromString<List<String>>(c.getString(3).orEmpty()) }
                    .getOrDefault(emptyList())
                val type = runCatching { KrgNodeType.valueOf(c.getString(2)) }.getOrDefault(KrgNodeType.CONCEPT)
                out += KrgNodeRecord(
                    id = c.getString(0),
                    label = c.getString(1),
                    type = type,
                    aliases = aliases,
                    summary = c.getString(4).orEmpty(),
                    sourceNoteId = c.getString(5).orEmpty(),
                    sourcePageId = c.getString(6).orEmpty(),
                    updatedAtMs = c.getLong(7),
                    isDeleted = c.getInt(8) != 0,
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun getAllEdgesInternal(includeDeleted: Boolean, limit: Int): List<KrgEdgeRecord> = runCatching {
        val out = mutableListOf<KrgEdgeRecord>()
        val where = if (includeDeleted) "" else "WHERE is_deleted = 0"
        readableDatabase.rawQuery(
            "SELECT id, source_node_id, target_node_id, relation_type, weight, evidence_snippet, updated_at_ms, is_deleted FROM kg_edges $where ORDER BY updated_at_ms DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val rel = runCatching { KrgRelationType.valueOf(c.getString(3)) }.getOrDefault(KrgRelationType.RELATES_TO)
                out += KrgEdgeRecord(
                    id = c.getString(0),
                    sourceNodeId = c.getString(1),
                    targetNodeId = c.getString(2),
                    relationType = rel,
                    weight = c.getFloat(4),
                    evidenceSnippet = c.getString(5).orEmpty(),
                    updatedAtMs = c.getLong(6),
                    isDeleted = c.getInt(7) != 0,
                )
            }
        }
        out
    }.getOrDefault(emptyList())
}
