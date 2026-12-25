package com.noteflow.m2

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.max
import kotlin.math.roundToInt

enum class FontCategory(val label: String) {
    HANDWRITING("Handwriting"),
    CLEAN_MATH("Clean & Math"),
}

data class NoteFontSpec(
    val id: String,
    val displayName: String,
    val category: FontCategory,
    val samplePreview: String,
    val familyName: String,
    val style: Int,
    val skewX: Float = 0f,
    val letterSpacing: Float = 0f,
    val scaleX: Float = 1f,
    val fakeBold: Boolean = false,
) {
    fun toAndroidTypeface(): Typeface {
        val base = runCatching { Typeface.create(familyName, style) }.getOrElse { Typeface.DEFAULT }
        return base ?: Typeface.DEFAULT
    }

    fun toComposeFontFamily(): FontFamily = when {
        familyName.contains("serif") -> FontFamily.Serif
        familyName.contains("monospace") -> FontFamily.Monospace
        familyName.contains("cursive") -> FontFamily.Cursive
        else -> FontFamily.SansSerif
    }

    fun toComposeWeight(): FontWeight = when {
        fakeBold || style == Typeface.BOLD || style == Typeface.BOLD_ITALIC -> FontWeight.Bold
        familyName.contains("thin") || familyName.contains("light") -> FontWeight.Light
        familyName.contains("medium") -> FontWeight.Medium
        else -> FontWeight.Normal
    }

    fun toComposeStyle(): FontStyle =
        if (style == Typeface.ITALIC || style == Typeface.BOLD_ITALIC || skewX <= -0.12f) {
            FontStyle.Italic
        } else {
            FontStyle.Normal
        }
}

/**
 * 20 distinct offline fonts (10 Human Handwriting styles + 10 Clean/Academic/Math/Mono styles).
 * Built for English, Math symbols, ASCII characters, and $ currency (no Hindi).
 */
object FontCatalog {

    val allFonts: List<NoteFontSpec> = listOf(
        // --- 10 Human Handwriting Styles ---
        NoteFontSpec(
            id = "hw_neat",
            displayName = "1. Student Print",
            category = FontCategory.HANDWRITING,
            samplePreview = "Notes: x^2 + $50",
            familyName = "casual",
            style = Typeface.NORMAL,
            skewX = -0.05f,
            letterSpacing = 0.02f,
        ),
        NoteFontSpec(
            id = "hw_cursive",
            displayName = "2. Flowing Cursive",
            category = FontCategory.HANDWRITING,
            samplePreview = "Energy = mc^2",
            familyName = "cursive",
            style = Typeface.NORMAL,
            skewX = -0.08f,
            letterSpacing = 0.03f,
        ),
        NoteFontSpec(
            id = "hw_quick",
            displayName = "3. Quick Lecture",
            category = FontCategory.HANDWRITING,
            samplePreview = "v = u + at (m/s)",
            familyName = "casual",
            style = Typeface.ITALIC,
            skewX = -0.18f,
            letterSpacing = 0.01f,
            scaleX = 0.96f,
        ),
        NoteFontSpec(
            id = "hw_bold_marker",
            displayName = "4. Marker Hand",
            category = FontCategory.HANDWRITING,
            samplePreview = "Chapter 4: $120",
            familyName = "casual",
            style = Typeface.BOLD,
            skewX = -0.04f,
            letterSpacing = 0.03f,
            fakeBold = true,
        ),
        NoteFontSpec(
            id = "hw_slim",
            displayName = "5. Slim Notebook",
            category = FontCategory.HANDWRITING,
            samplePreview = "f(x) = sin(x)/x",
            familyName = "sans-serif-condensed",
            style = Typeface.ITALIC,
            skewX = -0.14f,
            letterSpacing = 0.02f,
            scaleX = 0.88f,
        ),
        NoteFontSpec(
            id = "hw_gel",
            displayName = "6. Fine Gel Pen",
            category = FontCategory.HANDWRITING,
            samplePreview = "a/b <= 0.75 ($)",
            familyName = "sans-serif-light",
            style = Typeface.ITALIC,
            skewX = -0.16f,
            letterSpacing = 0.04f,
        ),
        NoteFontSpec(
            id = "hw_script_bold",
            displayName = "7. Bold Script",
            category = FontCategory.HANDWRITING,
            samplePreview = "Proof & Summary",
            familyName = "cursive",
            style = Typeface.BOLD,
            skewX = -0.10f,
            letterSpacing = 0.02f,
            fakeBold = true,
        ),
        NoteFontSpec(
            id = "hw_chalk",
            displayName = "8. Study Board",
            category = FontCategory.HANDWRITING,
            samplePreview = "F = ma, W = Fd",
            familyName = "casual",
            style = Typeface.NORMAL,
            skewX = 0.0f,
            letterSpacing = 0.06f,
            scaleX = 1.08f,
        ),
        NoteFontSpec(
            id = "hw_sketch",
            displayName = "9. Architect Hand",
            category = FontCategory.HANDWRITING,
            samplePreview = "DIM: 12.5mm @ 90°",
            familyName = "sans-serif-thin",
            style = Typeface.NORMAL,
            skewX = -0.10f,
            letterSpacing = 0.08f,
            scaleX = 0.94f,
        ),
        NoteFontSpec(
            id = "hw_margin",
            displayName = "10. Margin Note",
            category = FontCategory.HANDWRITING,
            samplePreview = "TODO: check #2",
            familyName = "serif",
            style = Typeface.ITALIC,
            skewX = -0.16f,
            letterSpacing = 0.01f,
            scaleX = 0.92f,
        ),

        // --- 10 Clean, Academic, Math & Monospace Styles ---
        NoteFontSpec(
            id = "clean_sans",
            displayName = "11. Clean Sans",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "Clean English & $",
            familyName = "sans-serif",
            style = Typeface.NORMAL,
        ),
        NoteFontSpec(
            id = "medium_sans",
            displayName = "12. Medium Sans",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "Section 2.1 Overview",
            familyName = "sans-serif-medium",
            style = Typeface.NORMAL,
        ),
        NoteFontSpec(
            id = "bold_sans",
            displayName = "13. Bold Heading",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "KEY FORMULA #1",
            familyName = "sans-serif",
            style = Typeface.BOLD,
            fakeBold = true,
        ),
        NoteFontSpec(
            id = "condensed_sans",
            displayName = "14. Compact Sans",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "Table: $19.99 / yr",
            familyName = "sans-serif-condensed",
            style = Typeface.NORMAL,
            scaleX = 0.92f,
        ),
        NoteFontSpec(
            id = "classic_serif",
            displayName = "15. Classic Serif",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "Theorem 1.2 (Proof)",
            familyName = "serif",
            style = Typeface.NORMAL,
        ),
        NoteFontSpec(
            id = "math_serif_italic",
            displayName = "16. Math Italic",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "∫ f(x) dx = F(x) + C",
            familyName = "serif",
            style = Typeface.ITALIC,
            skewX = -0.06f,
        ),
        NoteFontSpec(
            id = "textbook_serif_bold",
            displayName = "17. Textbook Bold",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "Definition & Lemma",
            familyName = "serif",
            style = Typeface.BOLD,
            fakeBold = true,
        ),
        NoteFontSpec(
            id = "math_mono",
            displayName = "18. Math & ASCII Mono",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "sum(i=1..n) = $99",
            familyName = "monospace",
            style = Typeface.NORMAL,
        ),
        NoteFontSpec(
            id = "engineer_mono_bold",
            displayName = "19. Engineer Mono Bold",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "V = I*R [Ohm]",
            familyName = "monospace",
            style = Typeface.BOLD,
            fakeBold = true,
        ),
        NoteFontSpec(
            id = "formula_mono_italic",
            displayName = "20. Formula Slant Mono",
            category = FontCategory.CLEAN_MATH,
            samplePreview = "dy/dx -> 2x + 1",
            familyName = "monospace",
            style = Typeface.ITALIC,
            skewX = -0.10f,
        ),
    )

    fun byId(id: String): NoteFontSpec =
        allFonts.firstOrNull { it.id == id } ?: allFonts.first()

    fun buildTextPaint(
        fontId: String,
        fontSizePx: Float,
        colorArgb: Int,
    ): TextPaint {
        val spec = byId(fontId)
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = colorArgb
            textSize = fontSizePx.coerceIn(14f, 160f)
            typeface = spec.toAndroidTypeface()
            textSkewX = spec.skewX
            letterSpacing = spec.letterSpacing
            textScaleX = spec.scaleX
            isFakeBoldText = spec.fakeBold
        }
    }

    /**
     * Converts plain math / ASCII expressions into clean display math symbols while preserving
     * English text, numbers, $, and standard ASCII operators. Strictly English/Math/ASCII (no Hindi).
     */
    fun formatPrettyMathDisplay(raw: String): String {
        var out = raw.trim()
        if (out.isEmpty()) return ""
        val symbolMap = listOf(
            "\\frac{" to "(",
            "<=" to "≤",
            ">=" to "≥",
            "!=" to "≠",
            "+-" to "±",
            "->" to "→",
            "=>" to "⇒",
            "\\le" to "≤",
            "\\ge" to "≥",
            "\\ne" to "≠",
            "\\pm" to "±",
            "\\times" to "×",
            "\\div" to "÷",
            "\\rightarrow" to "→",
            "\\Rightarrow" to "⇒",
            "\\int" to "∫",
            "\\sum" to "∑",
            "\\sqrt" to "√",
            "\\pi" to "π",
            "\\theta" to "θ",
            "\\alpha" to "α",
            "\\beta" to "β",
            "\\omega" to "ω",
            "\\Delta" to "Δ",
            "\\infty" to "∞",
        )
        // Pretty format \frac{a}{b} -> (a)/(b)
        out = Regex("\\\\frac\\{([^{}]+)\\}\\{([^{}]+)\\}").replace(out) { m ->
            "(${m.groupValues[1]})/(${m.groupValues[2]})"
        }
        out = Regex("\\\\sqrt\\{([^{}]+)\\}").replace(out) { m ->
            "√(${m.groupValues[1]})"
        }
        out = Regex("sqrt\\(([^()]+)\\)").replace(out) { m ->
            "√(${m.groupValues[1]})"
        }
        for ((k, v) in symbolMap) {
            if (k != "\\frac{" && k != "\\sqrt") {
                out = out.replace(k, v)
            }
        }
        val wordSymbols = listOf(
            "\\bint\\b" to "∫",
            "\\bsum\\b" to "∑",
            "\\bpi\\b" to "π",
            "\\btheta\\b" to "θ",
            "\\balpha\\b" to "α",
            "\\bbeta\\b" to "β",
            "\\bomega\\b" to "ω",
            "\\bdelta\\b" to "Δ",
            "\\binfty\\b" to "∞",
        )
        for ((pat, rep) in wordSymbols) {
            out = Regex(pat).replace(out) { rep }
        }
        // Superscript single digits like ^2, ^3, ^n
        out = out
            .replace("^0", "⁰")
            .replace("^1", "¹")
            .replace("^2", "²")
            .replace("^3", "³")
            .replace("^4", "⁴")
            .replace("^5", "⁵")
            .replace("^6", "⁶")
            .replace("^7", "⁷")
            .replace("^8", "⁸")
            .replace("^9", "⁹")
        return out
    }

    /**
     * Renders a PageTextOverlay cleanly onto an Android Canvas (used by both live Compose Canvas
     * and PdfExporter.kt so screen and exported PDF match 1:1).
     */
    fun drawTextOverlay(
        canvas: Canvas,
        item: PageTextOverlay,
        colorArgb: Int,
        isSelected: Boolean = false,
    ) {
        if (item.text.isBlank()) return
        val paint = buildTextPaint(item.fontId, item.fontSizePx, colorArgb)
        val maxWidthPx = item.boxWidth.coerceIn(140f, 1100f).roundToInt()
        val layout = StaticLayout.Builder
            .obtain(item.text, 0, item.text.length, paint, maxWidthPx)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(6f, 1.08f)
            .setIncludePad(false)
            .build()

        val actualW = max(80f, (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: item.boxWidth)
        val actualH = max(40f, layout.height.toFloat())
        val left = item.centerX - actualW / 2f
        val top = item.centerY - actualH / 2f

        canvas.save()
        if (item.isMath) {
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (colorArgb and 0x00FFFFFF) or 0x16000000
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (colorArgb and 0x00FFFFFF) or 0x55000000
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
            }
            val padX = 14f
            val padY = 10f
            canvas.drawRoundRect(
                left - padX,
                top - padY,
                left + actualW + padX,
                top + actualH + padY,
                12f,
                12f,
                badgePaint,
            )
            canvas.drawRoundRect(
                left - padX,
                top - padY,
                left + actualW + padX,
                top + actualH + padY,
                12f,
                12f,
                borderPaint,
            )
        }
        if (isSelected) {
            val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(0, 229, 255)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawRoundRect(
                left - 18f,
                top - 14f,
                left + actualW + 18f,
                top + actualH + 14f,
                12f,
                12f,
                selPaint,
            )
        }
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restore()
    }
}
