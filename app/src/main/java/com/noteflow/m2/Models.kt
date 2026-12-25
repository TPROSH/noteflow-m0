package com.noteflow.m2

import android.graphics.RectF
import androidx.ink.strokes.Stroke
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class PageKind {
    BLANK_RULED,
    PDF_PAGE,
    IMAGE_PAGE,
    TEMPLATE_PAGE,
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
    val coordWidth: Float = 0f,
    val coordHeight: Float = 0f,
)

@Serializable
data class NotebookManifest(
    val title: String = "My Notebook",
    val activePageIndex: Int = 0,
    val darkMode: Boolean = true,
    val invertPdfInDarkMode: Boolean = true,
    val pages: List<NotebookPage> = listOf(NotebookPage()),
    val defaultTemplateId: String = "ruled_default",
)

enum class InsertPlacement(val label: String) {
    AFTER_CURRENT("After current page"),
    BEFORE_CURRENT("Before current page"),
    FIRST_PAGE("First page"),
    LAST_PAGE("Last page"),
}

enum class ActiveTool(val label: String) {
    PEN("Pen"),
    HIGHLIGHTER("Highlighter"),
    ERASER("Eraser"),
    LASER("Laser"),
    LASSO("Select"),
    HAND_LINK("Links");

    fun nextTool(): ActiveTool {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class PenBrushKind(val label: String, val subtitle: String) {
    FOUNTAIN("Fountain", "Natural subtle pressure variation"),
    BALL("Ball", "Even uniform width regardless of pressure"),
    CALLIGRAPHY("Calligraphy", "Strong pressure & downstroke contrast"),
}

enum class LineStyle(val label: String) {
    SOLID("Solid"),
    DASHED("Dashed"),
}

enum class PageFilter(val label: String) {
    ALL("All pages"),
    BOOKMARKED("Bookmarked"),
}

data class PenSettings(
    val brushKind: PenBrushKind = PenBrushKind.FOUNTAIN,
    val lineStyle: LineStyle = LineStyle.SOLID,
    val colorArgb: Int = 0xFF39FF14.toInt(),
    val thickness: Float = 6f,
    val pressureSensitivity: Float = 0.55f,
    val stabilization: Int = MotoPenProConfig.DEFAULT_STABILIZATION,
    val tipFlatness: Float = MotoPenProConfig.DEFAULT_TIP_FLATNESS,
    val nibAngleDeg: Float = MotoPenProConfig.DEFAULT_NIB_ANGLE_DEG,
    val tipSharpness: Float = MotoPenProConfig.DEFAULT_TIP_SHARPNESS,
    val holdToDrawShape: Boolean = true,
    val scribbleToErase: Boolean = true,
    val circleToLasso: Boolean = false,
)

data class HighlighterSettings(
    val colorArgb: Int = 0xFFFFEB3B.toInt(),
    val thickness: Float = 24f,
)

data class LaserSettings(
    val colorArgb: Int = 0xFFFF1744.toInt(),
    val thickness: Float = 10f,
    val fadeDelaySeconds: Float = 2.0f, // 0s..10s vanish delay starting after pen lifts
)

@Serializable
enum class SerializedStockBrush {
    PRESSURE_PEN,
    MARKER,
    HIGHLIGHTER,
    DASHED_LINE,
}

@Serializable
data class SerializedStrokeRecord(
    val inputsBase64: String,
    val colorLong: Long,
    val size: Float,
    val epsilon: Float,
    val stockBrush: SerializedStockBrush = SerializedStockBrush.PRESSURE_PEN,
)

@Serializable
enum class ShapeKind {
    LINE,
    RECTANGLE,
    TRIANGLE,
    ELLIPSE,
}

@Serializable
data class CanvasShape(
    val id: String = UUID.randomUUID().toString(),
    val kind: ShapeKind,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotationDegrees: Float = 0f,
    val colorIntArgb: Int,
    val strokeWidth: Float = 5f,
    val isDashed: Boolean = false,
    val lineDx: Float = 0f,
    val lineDy: Float = 0f,
)

@Serializable
data class PageImageOverlay(
    val id: String = UUID.randomUUID().toString(),
    val assetName: String,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotationDegrees: Float = 0f,
    val isEmbeddedInBackground: Boolean = false,
)

@Serializable
data class PageTextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isMath: Boolean = false,
    val latexSource: String = "",
    val fontId: String = "hw_neat",
    val centerX: Float,
    val centerY: Float,
    val fontSizePx: Float = 38f,
    val colorIntArgb: Int = 0xFF39FF14.toInt(),
    val boxWidth: Float = 420f,
    val boxHeight: Float = 96f,
)

@Serializable
data class PageOverlayData(
    val shapes: List<CanvasShape> = emptyList(),
    val images: List<PageImageOverlay> = emptyList(),
    val textItems: List<PageTextOverlay> = emptyList(),
)

data class PdfGotoLink(
    val boundsInPdfPoints: List<RectF>,
    val targetPdfPageIndex: Int,
)

data class LaserPoint(
    val x: Float,
    val y: Float,
    val timestampMs: Long,
    val colorArgb: Int,
    val width: Float,
    val strokeId: Long,
    val holdDurationMs: Long,
    val fadeStartMs: Long = Long.MAX_VALUE, // Starts counting ONLY after pen lifts off screen
)

data class SelectionClipboard(
    val strokes: List<Stroke> = emptyList(),
    val shapes: List<CanvasShape> = emptyList(),
) {
    val isNotEmpty: Boolean get() = strokes.isNotEmpty() || shapes.isNotEmpty()
}

data class DriveSyncUiState(
    val isConnected: Boolean = false,
    val autoSyncEnabled: Boolean = true,
    val isSyncing: Boolean = false,
    val lastSyncTimeText: String = "Never synced",
    val statusMessage: String = "Connect Google Drive to auto-sync every 5 min",
    val lastError: String? = null,
)
