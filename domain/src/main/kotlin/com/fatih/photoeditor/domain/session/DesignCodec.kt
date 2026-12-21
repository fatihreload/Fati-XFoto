package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.Border
import com.fatih.photoeditor.domain.model.BrushKind
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.DesignElement
import com.fatih.photoeditor.domain.model.FontFamily
import com.fatih.photoeditor.domain.model.Frame
import com.fatih.photoeditor.domain.model.FrameStyle
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.ShapeElement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StickerElement
import com.fatih.photoeditor.domain.model.StrokeElement
import com.fatih.photoeditor.domain.model.TextAlign
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.domain.model.TextOutline
import com.fatih.photoeditor.domain.model.TextShadow
import com.fatih.photoeditor.domain.model.Watermark
import com.fatih.photoeditor.domain.model.WatermarkPosition
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * The text form of [Design] that goes into one part of a saved edit (v7).
 *
 * The part is "-" for no design, otherwise `nextId~frame~border~watermark~element~element...` (lowest
 * element first), where
 *  - frame: "-" or `style,color,accent,thickness`
 *  - border: "-" or `color,thickness,radius`
 *  - watermark: "-" or `font,bold,color,opacity,size,position,tiled,text`
 *  - an element is `kind^id^...` with the kind T (text), S (sticker), H (shape) or D (drawing):
 *    `T^id^placement^font,bold,italic,align^color^shadow^outline^backdrop^text`,
 *    `S^id^placement^sticker^tint^flipped`,
 *    `H^id^placement^kind^fill^stroke^strokeWidth^aspect^corner`,
 *    `D^id^brush^color^width^opacity^x,y,x,y...`
 *  - placement: `cx,cy,size,rotation,opacity`; colours are six hex digits; flags are 0 or 1; a missing
 *    optional value is "-"
 *
 * Text is percent-encoded, so no character a person types can break the separators. Reading never
 * throws: anything damaged, or against the limits of the model, comes back as null.
 */
internal object DesignCodec {

    fun encode(design: Design): String {
        if (design.isNone) return "-"
        return (
            listOf(
                design.nextId.toString(),
                design.frame?.let { "${it.style.id},${hex(it.color)},${hex(it.accent)},${it.thickness}" } ?: "-",
                design.border?.let { "${hex(it.color)},${it.thickness},${it.radius}" } ?: "-",
                design.watermark?.let(::encodeWatermark) ?: "-",
            ) + design.elements.map(::encodeElement)
            ).joinToString("~")
    }

    fun decode(text: String): Design? {
        if (text == "-") return Design.None
        val pieces = text.split('~')
        if (pieces.size < 4) return null
        val nextId = pieces[0].toIntOrNull() ?: return null
        val frame = when (pieces[1]) {
            "-" -> null
            else -> decodeFrame(pieces[1]) ?: return null
        }
        val border = when (pieces[2]) {
            "-" -> null
            else -> decodeBorder(pieces[2]) ?: return null
        }
        val watermark = when (pieces[3]) {
            "-" -> null
            else -> decodeWatermark(pieces[3]) ?: return null
        }
        val elements = pieces.drop(4).map { decodeElement(it) ?: return null }
        return Design.fromParts(elements, frame, border, watermark, nextId)
    }

    // ---- writing ----------------------------------------------------------------------------

    private fun hex(color: Int): String = String.format("%06X", color and 0xFFFFFF)
    private fun hexOrDash(color: Int?): String = color?.let(::hex) ?: "-"
    private fun flag(value: Boolean) = if (value) "1" else "0"
    private fun escape(text: String): String = URLEncoder.encode(text, "UTF-8")

    private fun placement(p: Placement) = "${p.cx},${p.cy},${p.size},${p.rotation},${p.opacity}"

    private fun encodeWatermark(w: Watermark): String = listOf(
        w.font.id, flag(w.bold), hex(w.color), w.opacity, w.size, w.position.id, flag(w.tiled), escape(w.text),
    ).joinToString(",")

    /** font, bold, italic, align, and, only when something there differs from the default, the later five. */
    private fun textStyle(e: TextElement): String {
        val base = "${e.font.id},${flag(e.bold)},${flag(e.italic)},${e.align.id}"
        val plain = !e.uppercase && !e.underline && !e.strikethrough && e.letterSpacing == 0f &&
            e.lineSpacing == TextElement.DEFAULT_LINE_SPACING
        return if (plain) base else "$base,${flag(e.uppercase)},${flag(e.underline)},${flag(e.strikethrough)},${e.letterSpacing},${e.lineSpacing}"
    }

    private fun encodeElement(element: DesignElement): String = when (element) {
        is TextElement -> listOf(
            "T", element.id, placement(element.placement),
            textStyle(element),
            hex(element.color),
            element.shadow?.let { "${hex(it.color)},${it.opacity},${it.offsetX},${it.offsetY},${it.blur}" } ?: "-",
            element.outline?.let { "${hex(it.color)},${it.width}" } ?: "-",
            hexOrDash(element.backdrop),
            escape(element.text),
        )
        is StickerElement -> listOf(
            "S", element.id, placement(element.placement), element.stickerId, hexOrDash(element.tint), flag(element.flipped),
        )
        is ShapeElement -> listOf(
            "H", element.id, placement(element.placement), element.kind.id, hexOrDash(element.fill),
            hexOrDash(element.stroke), element.strokeWidth.toString(), element.aspect.toString(), element.corner.toString(),
        )
        is StrokeElement -> listOf(
            "D", element.id, element.brush.id, hex(element.color), element.width.toString(), element.opacity.toString(),
            element.points.joinToString(","),
        )
    }.joinToString("^")

    // ---- reading ----------------------------------------------------------------------------

    private fun color(text: String): Int? =
        if (text.length == 6) text.toIntOrNull(16)?.let { (0xFF shl 24) or it } else null

    private fun colorOrNull(text: String): Result = if (text == "-") Result.None else color(text)?.let { Result.Some(it) } ?: Result.Bad

    private sealed interface Result {
        data object None : Result
        data object Bad : Result
        data class Some(val color: Int) : Result
    }

    private fun optional(text: String): Pair<Boolean, Int?> = when (val r = colorOrNull(text)) {
        Result.None -> true to null
        Result.Bad -> false to null
        is Result.Some -> true to r.color
    }

    private fun flag(text: String): Boolean? = when (text) {
        "0" -> false
        "1" -> true
        else -> null
    }

    private fun unescape(text: String): String? = try {
        URLDecoder.decode(text, "UTF-8")
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun decodePlacement(text: String): Placement? {
        val v = text.split(',')
        if (v.size != 5) return null
        return Placement(
            v[0].toFloatOrNull() ?: return null, v[1].toFloatOrNull() ?: return null,
            v[2].toFloatOrNull() ?: return null, v[3].toFloatOrNull() ?: return null, v[4].toIntOrNull() ?: return null,
        )
    }

    private fun decodeFrame(text: String): Frame? {
        val v = text.split(',')
        if (v.size != 4) return null
        return Frame(
            FrameStyle.fromId(v[0]) ?: return null, color(v[1]) ?: return null, color(v[2]) ?: return null,
            v[3].toFloatOrNull() ?: return null,
        )
    }

    private fun decodeBorder(text: String): Border? {
        val v = text.split(',')
        if (v.size != 3) return null
        return Border(color(v[0]) ?: return null, v[1].toFloatOrNull() ?: return null, v[2].toFloatOrNull() ?: return null)
    }

    private fun decodeWatermark(text: String): Watermark? {
        val v = text.split(',')
        if (v.size != 8) return null
        return Watermark(
            text = unescape(v[7]) ?: return null,
            font = FontFamily.fromId(v[0]) ?: return null,
            bold = flag(v[1]) ?: return null,
            color = color(v[2]) ?: return null,
            opacity = v[3].toIntOrNull() ?: return null,
            size = v[4].toFloatOrNull() ?: return null,
            position = WatermarkPosition.fromId(v[5]) ?: return null,
            tiled = flag(v[6]) ?: return null,
        )
    }

    private fun decodeElement(text: String): DesignElement? {
        val v = text.split('^')
        return when (v.firstOrNull()) {
            "T" -> decodeText(v)
            "S" -> decodeSticker(v)
            "H" -> decodeShape(v)
            "D" -> decodeStroke(v)
            else -> null
        }
    }

    private fun decodeText(v: List<String>): TextElement? {
        if (v.size != 9) return null
        val style = v[3].split(',')
        // The first four pieces are the old text style; the five after them were added later.
        if (style.size != 4 && style.size != 9) return null
        val extras = style.size == 9
        val letterSpacing = if (extras) style[7].toFloatOrNull() ?: return null else 0f
        val lineSpacing = if (extras) style[8].toFloatOrNull() ?: return null else TextElement.DEFAULT_LINE_SPACING
        val shadow = when (v[5]) {
            "-" -> null
            else -> {
                val s = v[5].split(',')
                if (s.size != 5) return null
                TextShadow(
                    color(s[0]) ?: return null, s[1].toIntOrNull() ?: return null, s[2].toFloatOrNull() ?: return null,
                    s[3].toFloatOrNull() ?: return null, s[4].toFloatOrNull() ?: return null,
                )
            }
        }
        val outline = when (v[6]) {
            "-" -> null
            else -> {
                val o = v[6].split(',')
                if (o.size != 2) return null
                TextOutline(color(o[0]) ?: return null, o[1].toFloatOrNull() ?: return null)
            }
        }
        val (backdropOk, backdrop) = optional(v[7])
        if (!backdropOk) return null
        return TextElement(
            id = v[1],
            placement = decodePlacement(v[2]) ?: return null,
            text = unescape(v[8]) ?: return null,
            font = FontFamily.fromId(style[0]) ?: return null,
            bold = flag(style[1]) ?: return null,
            italic = flag(style[2]) ?: return null,
            align = TextAlign.fromId(style[3]) ?: return null,
            color = color(v[4]) ?: return null,
            shadow = shadow,
            outline = outline,
            backdrop = backdrop,
            uppercase = if (extras) flag(style[4]) ?: return null else false,
            underline = if (extras) flag(style[5]) ?: return null else false,
            strikethrough = if (extras) flag(style[6]) ?: return null else false,
            letterSpacing = letterSpacing,
            lineSpacing = lineSpacing,
        )
    }

    private fun decodeSticker(v: List<String>): StickerElement? {
        if (v.size != 6) return null
        val (tintOk, tint) = optional(v[4])
        if (!tintOk) return null
        return StickerElement(v[1], decodePlacement(v[2]) ?: return null, v[3], tint, flag(v[5]) ?: return null)
    }

    private fun decodeShape(v: List<String>): ShapeElement? {
        if (v.size != 9) return null
        val (fillOk, fill) = optional(v[4])
        val (strokeOk, stroke) = optional(v[5])
        if (!fillOk || !strokeOk) return null
        return ShapeElement(
            id = v[1],
            placement = decodePlacement(v[2]) ?: return null,
            kind = ShapeKind.fromId(v[3]) ?: return null,
            fill = fill,
            stroke = stroke,
            strokeWidth = v[6].toFloatOrNull() ?: return null,
            aspect = v[7].toFloatOrNull() ?: return null,
            corner = v[8].toFloatOrNull() ?: return null,
        )
    }

    private fun decodeStroke(v: List<String>): StrokeElement? {
        if (v.size != 7) return null
        val points = v[6].split(',').map { it.toFloatOrNull() ?: return null }
        return StrokeElement(
            id = v[1],
            brush = BrushKind.fromId(v[2]) ?: return null,
            color = color(v[3]) ?: return null,
            width = v[4].toFloatOrNull() ?: return null,
            opacity = v[5].toIntOrNull() ?: return null,
            points = points,
        )
    }
}
