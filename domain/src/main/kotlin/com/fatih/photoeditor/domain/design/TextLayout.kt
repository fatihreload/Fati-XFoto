package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.model.FontFamily
import com.fatih.photoeditor.domain.model.TextAlign

/**
 * Text set out in lines, in pixels, with the middle of the block at the origin.
 *
 * @property baselines the y of each line's baseline
 * @property lefts the x where each line starts
 */
class TextBlock(
    val lines: List<String>,
    val lineWidths: List<Float>,
    val width: Float,
    val height: Float,
    val baselines: List<Float>,
    val lefts: List<Float>,
)

object TextLayout {
    const val LINE_SPACING = 1.18f

    /** Space round the text that boxes and the picking area add, in font sizes. */
    const val PADDING = 0.3f

    fun measure(
        text: String,
        font: FontFamily,
        bold: Boolean,
        italic: Boolean,
        align: TextAlign,
        size: Float,
        measurer: TextMeasurer,
        letterSpacing: Float = 0f,
        lineSpacing: Float = LINE_SPACING,
    ): TextBlock {
        val lines = text.lines()
        // Every letter gets the extra space after it, the last one too, as the graphics system adds it.
        val widths = lines.map {
            if (it.isEmpty()) 0f else (measurer.width(it, font, bold, italic, size) + letterSpacing * size * it.length).coerceAtLeast(0f)
        }
        val width = (widths.maxOrNull() ?: 0f).coerceAtLeast(size * 0.3f)
        val lineHeight = size * lineSpacing
        val height = lineHeight * lines.size
        val ascent = measurer.ascent(font, bold, italic) * size
        val descent = measurer.descent(font, bold, italic) * size
        val top = -height / 2f
        val baselines = lines.indices.map { i -> top + i * lineHeight + (lineHeight - (ascent + descent)) / 2f + ascent }
        val lefts = widths.map { w ->
            when (align) {
                TextAlign.LEFT -> -width / 2f
                TextAlign.CENTER -> -w / 2f
                TextAlign.RIGHT -> width / 2f - w
            }
        }
        return TextBlock(lines, widths, width, height, baselines, lefts)
    }
}
