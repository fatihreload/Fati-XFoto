package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.layers.PointSimplifier
import com.fatih.photoeditor.domain.model.BrushKind
import com.fatih.photoeditor.domain.model.Border
import com.fatih.photoeditor.domain.model.Frame
import com.fatih.photoeditor.domain.model.FrameStyle
import com.fatih.photoeditor.domain.model.MaskPoint
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.ShapeElement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StickerElement
import com.fatih.photoeditor.domain.model.StrokeElement
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.domain.model.Watermark

/** The starting values for new elements, and the colours on offer. Ids are set by [com.fatih.photoeditor.domain.model.Design.added]. */
object DesignDefaults {

    /** Opaque RGB colours: white and black first, then the rest from warm to cool. */
    val PALETTE: List<Int> = listOf(
        0xFFFFFF, 0x000000, 0x8E8E93, 0xE63946, 0xFF9F1C, 0xFFD60A, 0xC6F135, 0x2EC27E,
        0x2EC4B6, 0x4CC9F0, 0x3A86FF, 0x9B5DE5, 0xFF6FA5, 0xF2E3C2, 0x8D5A3B,
    ).map { (0xFF shl 24) or it }

    const val WHITE: Int = 0xFFFFFFFF.toInt()
    const val BLACK: Int = 0xFF000000.toInt()

    const val MIN_BRUSH_SIZE = 1
    const val MAX_BRUSH_SIZE = 100
    const val DEFAULT_BRUSH_SIZE = 25

    /** Stroke width (fraction of the shorter side) for a brush and a 1..100 size slider. */
    fun brushWidth(brush: BrushKind, size: Int): Float {
        val s = size.coerceIn(MIN_BRUSH_SIZE, MAX_BRUSH_SIZE) / 100f
        val factor = when (brush) {
            BrushKind.PEN -> 1f
            BrushKind.MARKER -> 1.6f
            BrushKind.HIGHLIGHTER -> 3f
            BrushKind.NEON -> 0.9f
        }
        return ((0.002f + s * 0.04f) * factor).coerceIn(StrokeElement.MIN_WIDTH, StrokeElement.MAX_WIDTH)
    }

    /** A frame in colours that suit its style. */
    fun frame(style: FrameStyle): Frame {
        fun rgb(value: Int) = (0xFF shl 24) or value
        val (color, accent) = when (style) {
            FrameStyle.POLAROID -> 0xF7F4EC to 0x000000
            FrameStyle.FILM -> 0x111111 to 0xF2F2F2
            FrameStyle.DOUBLE -> 0xFFFFFF to 0x222222
            FrameStyle.MAT -> 0xEFE7D8 to 0x8A7650
            FrameStyle.ROUNDED -> 0xFFFFFF to 0x000000
            FrameStyle.CORNERS -> 0xFFFFFF to 0xFFFFFF
            FrameStyle.VINTAGE -> 0xF2E3C2 to 0x7A4B2A
            FrameStyle.NEON -> 0xFF2BD6 to 0xFFFFFF
        }
        return Frame(style, rgb(color), rgb(accent), if (style == FrameStyle.NEON) 0.06f else 0.07f)
    }

    fun border(): Border = Border(WHITE, 0.03f, 0f)

    fun watermark(text: String): Watermark = Watermark(text)

    fun text(text: String, color: Int = WHITE): TextElement =
        TextElement("E0", Placement(0.5f, 0.5f, 0.09f), text, color = color)

    fun sticker(stickerId: String): StickerElement =
        StickerElement("E0", Placement(0.5f, 0.5f, 0.3f), stickerId)

    fun shape(kind: ShapeKind, color: Int): ShapeElement =
        if (kind.isLinear) {
            ShapeElement("E0", Placement(0.5f, 0.5f, 0.45f), kind, fill = null, stroke = color, strokeWidth = 0.012f, aspect = 0.2f)
        } else {
            ShapeElement("E0", Placement(0.5f, 0.5f, 0.3f), kind, fill = color, aspect = if (kind == ShapeKind.RECTANGLE || kind == ShapeKind.ROUNDED) 0.7f else 1f)
        }

    /**
     * A finished freehand line from the points a finger went through ([xs], [ys] as fractions of the picture, same
     * length). The points are cut down to the few that keep the shape (a line cannot have more than
     * [StrokeElement.MAX_POINTS]). Null when there is nothing to draw.
     */
    fun stroke(brush: BrushKind, color: Int, size: Int, opacity: Int, xs: FloatArray, ys: FloatArray, width: Int, height: Int): StrokeElement? {
        if (xs.isEmpty() || xs.size != ys.size || width <= 0 || height <= 0) return null
        val limit = Placement.MAX_CENTRE
        val low = Placement.MIN_CENTRE
        val points = xs.indices
            .filter { xs[it].isFinite() && ys[it].isFinite() }
            .map { MaskPoint(xs[it].coerceIn(low, limit), ys[it].coerceIn(low, limit)) }
        if (points.isEmpty()) return null
        val kept = PointSimplifier.simplify(
            points, width.toFloat(), height.toFloat(), tolerance = SIMPLIFY_TOLERANCE, maxPoints = StrokeElement.MAX_POINTS,
        )
        val flat = ArrayList<Float>(kept.size * 2)
        for (p in kept) { flat += p.x; flat += p.y }
        return StrokeElement("E0", brush, color, brushWidth(brush, size), opacity.coerceIn(StrokeElement.MIN_OPACITY, 100), flat)
    }

    private const val SIMPLIFY_TOLERANCE = 0.0012f
}
