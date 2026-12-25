package com.noteflow.m2

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class GraphNodeKind {
    PAGE,
    TAG,
    CONCEPT,
    FORMULA,
}

enum class GraphEdgeKind {
    BACKLINK,
    SHARED_TAG,
    SEMANTIC,
    CONCEPT_TRIPLE,
}

data class KnowledgeNode(
    val id: String,
    val label: String,
    val kind: GraphNodeKind,
    val pageIndex: Int? = null,
    val pageId: String? = null,
    val preview: String = "",
    val latexEquations: String = "",
    val tags: List<String> = emptyList(),
    val x: Float = 0f,
    val y: Float = 0f,
)

data class KnowledgeEdge(
    val fromId: String,
    val toId: String,
    val kind: GraphEdgeKind,
    val weight: Float = 1f,
)

data class KnowledgeGraphData(
    val nodes: List<KnowledgeNode>,
    val edges: List<KnowledgeEdge>,
)

/**
 * 100% Offline Knowledge Graph Builder & Force-Directed Layout Engine (M5).
 * Connects pages via:
 *  1. Explicit [[Page N]] / [[Title]] backlinks
 *  2. Shared #tags (with #tag hub nodes)
 *  3. Local TF-IDF + char 3-gram cosine similarity (100% offline semantic linking)
 */
object KnowledgeGraphEngine {

    fun buildGraph(
        manifest: NotebookManifest,
        indexedRecords: List<PageIndexRecord>,
        persistedNodes: List<KrgNodeRecord> = emptyList(),
        persistedEdges: List<KrgEdgeRecord> = emptyList(),
    ): KnowledgeGraphData {
        val byPageId = indexedRecords.associateBy { it.pageId }
        val nodes = mutableListOf<KnowledgeNode>()
        val edges = mutableListOf<KnowledgeEdge>()

        val activePage = manifest.pages.getOrNull(manifest.activePageIndex)
        val pageNodes = mutableListOf<Pair<Int, PageIndexRecord>>()
        manifest.pages.forEachIndexed { idx, page ->
            val rec = byPageId[page.id]
            if (rec != null || page.id == activePage?.id || idx < 60) {
                val effective = rec ?: PageIndexRecord(
                    pageId = page.id,
                    pageNumber = idx + 1,
                    title = page.label.ifBlank { "Page ${idx + 1}" },
                    recognizedText = "",
                    latexEquations = "",
                    tags = emptyList(),
                    backlinks = emptyList(),
                    updatedAtMs = 0L,
                )
                pageNodes += idx to effective
                nodes += KnowledgeNode(
                    id = "page:${page.id}",
                    label = "P${idx + 1}: ${effective.title.take(18)}",
                    kind = GraphNodeKind.PAGE,
                    pageIndex = idx,
                    pageId = page.id,
                    preview = effective.recognizedText,
                    latexEquations = effective.latexEquations,
                    tags = effective.tags,
                )
            }
        }

        val tagSet = linkedSetOf<String>()
        pageNodes.forEach { (_, rec) ->
            rec.tags.forEach { tag ->
                val clean = tag.trim().lowercase()
                if (clean.isNotEmpty()) {
                    tagSet += clean
                    edges += KnowledgeEdge(
                        fromId = "page:${rec.pageId}",
                        toId = "tag:$clean",
                        kind = GraphEdgeKind.SHARED_TAG,
                        weight = 0.85f,
                    )
                }
            }
        }
        tagSet.forEach { tag ->
            nodes += KnowledgeNode(
                id = "tag:$tag",
                label = "#$tag",
                kind = GraphNodeKind.TAG,
                preview = "Pages tagged #$tag",
            )
        }

        pageNodes.forEach { (_, rec) ->
            rec.backlinks.forEach { target ->
                val norm = target.lowercase().trim()
                val targetPair = pageNodes.firstOrNull { (idx, candidate) ->
                    candidate.pageId != rec.pageId && (
                        norm == "page ${idx + 1}" ||
                            norm == "p${idx + 1}" ||
                            candidate.title.lowercase().contains(norm)
                        )
                }
                if (targetPair != null) {
                    edges += KnowledgeEdge(
                        fromId = "page:${rec.pageId}",
                        toId = "page:${targetPair.second.pageId}",
                        kind = GraphEdgeKind.BACKLINK,
                        weight = 1.0f,
                    )
                }
            }
        }

        val vectors = pageNodes.associate { (_, rec) ->
            val combined = "${rec.title} ${rec.recognizedText} ${rec.latexEquations} ${rec.tags.joinToString(" ")}"
            rec.pageId to buildTermVector(combined)
        }
        for (i in pageNodes.indices) {
            for (j in (i + 1) until pageNodes.size) {
                val idA = pageNodes[i].second.pageId
                val idB = pageNodes[j].second.pageId
                val sim = cosineSimilarity(vectors[idA].orEmpty(), vectors[idB].orEmpty())
                if (sim >= 0.14f) {
                    edges += KnowledgeEdge(
                        fromId = "page:$idA",
                        toId = "page:$idB",
                        kind = GraphEdgeKind.SEMANTIC,
                        weight = sim.coerceIn(0.14f, 1f),
                    )
                }
            }
        }

        // Merge persisted SQLite KRG CONCEPT & FORMULA nodes + typed semantic triples
        val pageIdSet = pageNodes.map { it.second.pageId }.toSet()
        val existingNodeIds = nodes.map { it.id }.toMutableSet()
        persistedNodes.forEach { kn ->
            if (kn.isDeleted || kn.id in existingNodeIds) return@forEach
            if (kn.sourcePageId.isNotBlank() && kn.sourcePageId !in pageIdSet) return@forEach
            val mappedKind = when (kn.type) {
                KrgNodeType.CONCEPT, KrgNodeType.ENTITY -> GraphNodeKind.CONCEPT
                KrgNodeType.FORMULA -> GraphNodeKind.FORMULA
                KrgNodeType.TAG -> GraphNodeKind.TAG
                KrgNodeType.NOTE -> return@forEach
            }
            val srcPageIdx = pageNodes.firstOrNull { it.second.pageId == kn.sourcePageId }?.first
            nodes += KnowledgeNode(
                id = kn.id,
                label = kn.label.take(22),
                kind = mappedKind,
                pageIndex = srcPageIdx,
                pageId = kn.sourcePageId.takeIf { it.isNotBlank() },
                preview = kn.summary,
                latexEquations = if (kn.type == KrgNodeType.FORMULA) kn.summary else "",
            )
            existingNodeIds += kn.id
        }
        val existingEdgeKeys = edges.map { "${it.fromId}->${it.toId}:${it.kind}" }.toMutableSet()
        persistedEdges.forEach { ke ->
            if (ke.isDeleted) return@forEach
            if (ke.sourceNodeId !in existingNodeIds || ke.targetNodeId !in existingNodeIds) return@forEach
            val edgeKind = when (ke.relationType) {
                KrgRelationType.MENTIONED_IN -> GraphEdgeKind.SHARED_TAG
                KrgRelationType.RELATES_TO -> GraphEdgeKind.BACKLINK
                else -> GraphEdgeKind.CONCEPT_TRIPLE
            }
            val key = "${ke.sourceNodeId}->${ke.targetNodeId}:$edgeKind"
            if (existingEdgeKeys.add(key)) {
                edges += KnowledgeEdge(
                    fromId = ke.sourceNodeId,
                    toId = ke.targetNodeId,
                    kind = edgeKind,
                    weight = ke.weight.coerceIn(0.3f, 1.0f),
                )
            }
        }

        val laidOut = computeForceLayout(nodes, edges)
        return KnowledgeGraphData(nodes = laidOut, edges = edges)
    }

    private fun buildTermVector(text: String): Map<String, Float> {
        val cleaned = text.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").trim()
        if (cleaned.isBlank()) return emptyMap()
        val counts = HashMap<String, Float>()
        val words = cleaned.split(Regex("\\s+")).filter { it.length >= 3 }
        for (w in words) {
            counts[w] = (counts[w] ?: 0f) + 2.0f
            if (w.length >= 4) {
                for (k in 0..(w.length - 3)) {
                    val tri = "3g_${w.substring(k, k + 3)}"
                    counts[tri] = (counts[tri] ?: 0f) + 0.5f
                }
            }
        }
        return counts
    }

    private fun cosineSimilarity(a: Map<String, Float>, b: Map<String, Float>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for ((k, v) in a) {
            normA += v * v
            b[k]?.let { dot += v * it }
        }
        for ((_, v) in b) normB += v * v
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom <= 1e-6f) 0f else dot / denom
    }

    private fun computeForceLayout(
        nodes: List<KnowledgeNode>,
        edges: List<KnowledgeEdge>,
    ): List<KnowledgeNode> {
        if (nodes.isEmpty()) return emptyList()
        val n = nodes.size
        val radius = max(180f, n * 32f)
        val xs = FloatArray(n) { i ->
            val angle = (2.0 * PI * i / n.coerceAtLeast(1)).toFloat()
            cos(angle) * radius
        }
        val ys = FloatArray(n) { i ->
            val angle = (2.0 * PI * i / n.coerceAtLeast(1)).toFloat()
            sin(angle) * radius
        }
        val indexById = nodes.mapIndexed { idx, node -> node.id to idx }.toMap()
        val dx = FloatArray(n)
        val dy = FloatArray(n)
        val k = 175f

        repeat(48) { iter ->
            dx.fill(0f)
            dy.fill(0f)
            for (i in 0 until n) {
                for (j in (i + 1) until n) {
                    val vx = xs[i] - xs[j]
                    val vy = ys[i] - ys[j]
                    val dist = sqrt(vx * vx + vy * vy).coerceAtLeast(12f)
                    val force = (k * k) / dist
                    val fx = (vx / dist) * force
                    val fy = (vy / dist) * force
                    dx[i] += fx
                    dy[i] += fy
                    dx[j] -= fx
                    dy[j] -= fy
                }
            }
            for (e in edges) {
                val u = indexById[e.fromId] ?: continue
                val v = indexById[e.toId] ?: continue
                val vx = xs[u] - xs[v]
                val vy = ys[u] - ys[v]
                val dist = sqrt(vx * vx + vy * vy).coerceAtLeast(12f)
                val force = ((dist * dist) / k) * (0.45f + 0.55f * e.weight)
                val fx = (vx / dist) * force
                val fy = (vy / dist) * force
                dx[u] -= fx
                dy[u] -= fy
                dx[v] += fx
                dy[v] += fy
            }
            val temp = 28f * (1f - iter / 52f)
            for (i in 0 until n) {
                dx[i] -= xs[i] * 0.04f
                dy[i] -= ys[i] * 0.04f
                val stepLen = sqrt(dx[i] * dx[i] + dy[i] * dy[i]).coerceAtLeast(0.01f)
                val clamped = stepLen.coerceAtMost(temp)
                xs[i] += (dx[i] / stepLen) * clamped
                ys[i] += (dy[i] / stepLen) * clamped
            }
        }

        return nodes.mapIndexed { i, node -> node.copy(x = xs[i], y = ys[i]) }
    }
}
