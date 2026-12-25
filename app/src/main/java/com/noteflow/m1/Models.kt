package com.noteflow.m1

import android.graphics.RectF
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class PageKind {
    BLANK_RULED,
    PDF_PAGE,
    IMAGE_PAGE,
}

@Serializable
data class NotebookPage(
    val id: String = UUID.randomUUID().toString(),
    val kind: PageKind = PageKind.BLANK_RULED,
    val sourceAssetName: String? = null,
    val sourcePageIndex: Int = 0,
    val rotationDegrees: Int = 0,
    val bookmarked: Boolean = false,
    val label: String = "Ruled Page",
)

@Serializable
data class NotebookManifest(
    val title: String = "My Notebook",
    val activePageIndex: Int = 0,
    val pages: List<NotebookPage> = listOf(NotebookPage()),
)

enum class InsertPlacement(val label: String) {
    AFTER_CURRENT("After current page"),
    BEFORE_CURRENT("Before current page"),
    FIRST_PAGE("First page"),
    LAST_PAGE("Last page"),
}

enum class ActiveTool {
    PEN,
    ERASER,
    HAND_LINK,
}

enum class PageFilter(val label: String) {
    ALL("All pages"),
    BOOKMARKED("Bookmarked"),
}

data class PdfGotoLink(
    val boundsInPdfPoints: List<RectF>,
    val targetPdfPageIndex: Int,
)

@Serializable
data class SerializedStrokeRecord(
    val inputsBase64: String,
    val colorArgb: Long,
    val size: Float,
    val epsilon: Float,
)
