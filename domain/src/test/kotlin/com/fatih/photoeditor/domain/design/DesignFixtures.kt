package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.model.BrushKind
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.FontFamily
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.ShapeElement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StickerElement
import com.fatih.photoeditor.domain.model.StrokeElement
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.domain.model.TextOutline
import com.fatih.photoeditor.domain.model.TextShadow

/** A measurer that needs no graphics system: every letter is half a font size wide. */
object FixedMeasurer : TextMeasurer {
    override fun width(text: String, font: FontFamily, bold: Boolean, italic: Boolean, size: Float): Float =
        text.length * size * 0.5f * (if (bold) 1.1f else 1f)

    override fun ascent(font: FontFamily, bold: Boolean, italic: Boolean): Float = 0.8f
    override fun descent(font: FontFamily, bold: Boolean, italic: Boolean): Float = 0.2f
}

object DesignFixtures {
    const val WHITE = 0xFFFFFFFF.toInt()
    const val BLACK = 0xFF000000.toInt()
    const val RED = 0xFFE63946.toInt()
    const val LIME = 0xFFC6F135.toInt()

    fun text(text: String = "Halo", placement: Placement = Placement(size = 0.1f)) =
        TextElement("E0", placement, text)

    fun sticker(id: String = "star") = StickerElement("E0", Placement(size = 0.25f), id)

    fun shape(kind: ShapeKind = ShapeKind.RECTANGLE) =
        if (kind.isLinear) {
            ShapeElement("E0", Placement(size = 0.4f), kind, fill = null, stroke = RED, strokeWidth = 0.01f, aspect = 0.2f)
        } else {
            ShapeElement("E0", Placement(size = 0.3f), kind, fill = LIME)
        }

    fun stroke(vararg points: Float, brush: BrushKind = BrushKind.PEN) =
        StrokeElement("E0", brush, RED, 0.02f, 100, points.toList())

    /** Every kind of element once, with the optional parts of the text switched on. */
    fun rich(): Design {
        var design = Design.None
        design = design.added(
            TextElement(
                "E0", Placement(0.4f, 0.3f, 0.08f, 12.5f, 90), "Halo; dunia ~ ^ , % \n Baris dua é 日本",
                font = FontFamily.CURSIVE, bold = true, italic = true, color = RED,
                shadow = TextShadow(BLACK, 70, 0.05f, 0.07f, 0.1f), outline = TextOutline(WHITE, 0.04f), backdrop = LIME,
            ),
        )
        design = design.added(StickerElement("E0", Placement(0.7f, 0.6f, 0.2f, -30f, 80), "heart", tint = LIME, flipped = true))
        design = design.added(ShapeElement("E0", Placement(0.2f, 0.8f, 0.25f), ShapeKind.STAR, fill = LIME, stroke = BLACK, strokeWidth = 0.01f, aspect = 1.2f))
        design = design.added(stroke(0.1f, 0.1f, 0.2f, 0.15f, 0.3f, 0.2f, brush = BrushKind.NEON))
        return design.copy(
            frame = com.fatih.photoeditor.domain.model.Frame(com.fatih.photoeditor.domain.model.FrameStyle.FILM, BLACK, WHITE, 0.05f),
            border = com.fatih.photoeditor.domain.model.Border(WHITE, 0.02f, 0.03f),
            watermark = com.fatih.photoeditor.domain.model.Watermark("© Fati-X", position = com.fatih.photoeditor.domain.model.WatermarkPosition.BOTTOM_LEFT, tiled = false),
        )
    }
}
