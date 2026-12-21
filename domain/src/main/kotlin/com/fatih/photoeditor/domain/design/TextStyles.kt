package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.model.FontFamily
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.domain.model.TextOutline
import com.fatih.photoeditor.domain.model.TextShadow

/**
 * A ready-made look for text: the font, colours and effects, without the words, the place on the photo or
 * the size. One tap applies it, and every setting can be changed after.
 */
class TextStyle(
    val id: String,
    val font: FontFamily,
    val color: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val shadow: TextShadow? = null,
    val outline: TextOutline? = null,
    val backdrop: Int? = null,
    val uppercase: Boolean = false,
    val underline: Boolean = false,
    val letterSpacing: Float = 0f,
) {
    /** [text] looks like this style; its words, place, size, alignment and strike-through stay as they are. */
    fun applyTo(text: TextElement): TextElement = text.copy(
        font = font, color = color, bold = bold, italic = italic, shadow = shadow, outline = outline,
        backdrop = backdrop, uppercase = uppercase, underline = underline, letterSpacing = letterSpacing,
        lineSpacing = TextElement.DEFAULT_LINE_SPACING,
    )
}

/** The styles of the text tab, in the order the screen shows them. */
object TextStyles {

    private fun rgb(value: Int): Int = (0xFF shl 24) or value

    val all: List<TextStyle> = listOf(
        TextStyle(
            "headline", FontFamily.BLACK, rgb(0xFFFFFF),
            shadow = TextShadow(rgb(0x000000), 55, 0.05f, 0.05f, 0.06f),
        ),
        TextStyle(
            "neon", FontFamily.MEDIUM, rgb(0xFFFFFF), bold = true,
            shadow = TextShadow(rgb(0x00E5FF), 100, 0f, 0f, 0.35f),
            outline = TextOutline(rgb(0x00B8D4), 0.02f),
        ),
        TextStyle(
            "retro", FontFamily.CURSIVE, rgb(0xFFD54F), bold = true,
            shadow = TextShadow(rgb(0x7A1F1F), 100, 0.07f, 0.07f, 0f),
            outline = TextOutline(rgb(0xB23A2E), 0.05f),
        ),
        TextStyle(
            "comic", FontFamily.CASUAL, rgb(0xFFFFFF), bold = true,
            outline = TextOutline(rgb(0x000000), 0.1f),
        ),
        TextStyle(
            "minimal", FontFamily.LIGHT, rgb(0xFFFFFF),
            uppercase = true, letterSpacing = 0.3f,
        ),
        TextStyle(
            "elegant", FontFamily.SERIF, rgb(0xFFE08A), italic = true,
            shadow = TextShadow(rgb(0x000000), 45, 0.03f, 0.03f, 0.08f),
        ),
        TextStyle(
            "cinema", FontFamily.CONDENSED, rgb(0xFFFFFF),
            uppercase = true, letterSpacing = 0.2f, backdrop = rgb(0x000000),
        ),
        TextStyle(
            "sticker", FontFamily.BLACK, rgb(0x000000),
            outline = TextOutline(rgb(0xFFFFFF), 0.14f),
            shadow = TextShadow(rgb(0x000000), 40, 0.04f, 0.05f, 0.05f),
        ),
        TextStyle(
            "handwriting", FontFamily.CURSIVE, rgb(0xFFFFFF),
            shadow = TextShadow(rgb(0x000000), 50, 0.04f, 0.04f, 0.1f),
        ),
        TextStyle(
            "warning", FontFamily.BLACK, rgb(0xE53935),
            uppercase = true, outline = TextOutline(rgb(0xFFFFFF), 0.08f),
        ),
        TextStyle(
            "label", FontFamily.MEDIUM, rgb(0x000000), bold = true,
            backdrop = rgb(0xFFD54F),
        ),
        TextStyle(
            "underline", FontFamily.SANS, rgb(0xFFFFFF), bold = true,
            underline = true, shadow = TextShadow(rgb(0x000000), 45, 0.03f, 0.03f, 0.06f),
        ),
        TextStyle(
            "soft", FontFamily.SANS, rgb(0xFFFFFF),
            shadow = TextShadow(rgb(0x000000), 35, 0f, 0.04f, 0.2f),
        ),
        TextStyle(
            "code", FontFamily.MONO, rgb(0x69F0AE),
            backdrop = rgb(0x000000),
        ),
    )

    fun byId(id: String): TextStyle? = all.firstOrNull { it.id == id }
}
