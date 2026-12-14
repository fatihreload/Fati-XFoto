package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerMask
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.LayerTransform
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.MaskPoint

/**
 * The text form of [Layers] that goes into one part of a saved edit (v6).
 *
 * The part is "-" for no layers, otherwise `nextId~layer~layer...` (lowest layer first). A layer is
 * `id^source^transform^opacity^blend^visible^mask`:
 *  - source: `i:assetId:width:height` for a picture, `b` for a copy of the photo
 *  - transform: `cx,cy,scale,rotation,flipH,flipV` (the flips as 0 or 1)
 *  - mask: "-" for none, else `hideAll` (0 or 1) followed by "/" and the steps joined by "/"
 *    (a mask without steps is just `hideAll`)
 *
 * A step is one of
 *  - `S,mode,radius,hardness,strength,x:y+x:y...` (brush or eraser stroke)
 *  - `R,mode,feather,invert,x:y+x:y...` (selection)
 *  - `C,mode,invert,red,green,blue,tolerance,softness` (colour range)
 *  - `I` (invert)
 *
 * None of the separators can appear in a number, an id or a file key. Reading never throws: anything
 * damaged, or against the limits of the model, comes back as null.
 */
internal object LayersCodec {

    fun encode(layers: Layers): String =
        if (layers.isNone) "-" else (listOf(layers.nextId.toString()) + layers.items.map(::encodeLayer)).joinToString("~")

    fun decode(text: String): Layers? {
        if (text == "-") return Layers.None
        val pieces = text.split('~')
        if (pieces.size < 2) return null
        val nextId = pieces[0].toIntOrNull() ?: return null
        val items = pieces.drop(1).map { decodeLayer(it) ?: return null }
        return Layers.fromParts(items, nextId)
    }

    // ---- writing ----------------------------------------------------------------------

    private fun flag(value: Boolean) = if (value) "1" else "0"

    private fun encodeLayer(layer: Layer): String = listOf(
        layer.id,
        when (val s = layer.source) {
            is LayerSource.Image -> "i:${s.assetId}:${s.width}:${s.height}"
            LayerSource.BaseCopy -> "b"
        },
        with(layer.transform) { "$cx,$cy,$scale,$rotation,${flag(flipH)},${flag(flipV)}" },
        layer.opacity.toString(),
        layer.blend.id,
        flag(layer.visible),
        layer.mask?.let(::encodeMask) ?: "-",
    ).joinToString("^")

    private fun encodeMask(mask: LayerMask): String =
        (listOf(flag(mask.hideAll)) + mask.ops.map(::encodeOp)).joinToString("/")

    private fun encodePoints(points: List<MaskPoint>): String = points.joinToString("+") { "${it.x}:${it.y}" }

    private fun encodeOp(op: MaskOp): String = when (op) {
        is MaskOp.Stroke ->
            "S,${op.mode.id},${op.radius},${op.hardness},${op.strength},${encodePoints(op.points)}"
        is MaskOp.Region ->
            "R,${op.mode.id},${op.feather},${flag(op.invert)},${encodePoints(op.polygon)}"
        is MaskOp.ColorRange ->
            "C,${op.mode.id},${flag(op.invert)},${op.red},${op.green},${op.blue},${op.tolerance},${op.softness}"
        MaskOp.Invert -> "I"
    }

    // ---- reading ----------------------------------------------------------------------

    private fun decodeFlag(text: String): Boolean? = when (text) {
        "0" -> false
        "1" -> true
        else -> null
    }

    private fun decodeLayer(text: String): Layer? {
        val f = text.split('^')
        if (f.size != 7) return null
        val source = decodeSource(f[1]) ?: return null
        val transform = decodeTransform(f[2]) ?: return null
        val opacity = f[3].toIntOrNull() ?: return null
        val blend = BlendMode.fromId(f[4]) ?: return null
        val visible = decodeFlag(f[5]) ?: return null
        val mask = if (f[6] == "-") null else decodeMask(f[6]) ?: return null
        return Layer(f[0], source, transform, opacity, blend, visible, mask)
    }

    private fun decodeSource(text: String): LayerSource? {
        if (text == "b") return LayerSource.BaseCopy
        val f = text.split(':')
        if (f.size != 4 || f[0] != "i") return null
        return LayerSource.Image(f[1], f[2].toIntOrNull() ?: return null, f[3].toIntOrNull() ?: return null)
    }

    private fun decodeTransform(text: String): LayerTransform? {
        val f = text.split(',')
        if (f.size != 6) return null
        return LayerTransform(
            cx = f[0].toFloatOrNull() ?: return null,
            cy = f[1].toFloatOrNull() ?: return null,
            scale = f[2].toFloatOrNull() ?: return null,
            rotation = f[3].toFloatOrNull() ?: return null,
            flipH = decodeFlag(f[4]) ?: return null,
            flipV = decodeFlag(f[5]) ?: return null,
        )
    }

    private fun decodeMask(text: String): LayerMask? {
        val f = text.split('/')
        val hideAll = decodeFlag(f[0]) ?: return null
        val ops = f.drop(1).map { decodeOp(it) ?: return null }
        return LayerMask.fromParts(hideAll, ops)
    }

    private fun decodePoints(text: String): List<MaskPoint>? =
        text.split('+').map { pair ->
            val xy = pair.split(':')
            if (xy.size != 2) return null
            MaskPoint(xy[0].toFloatOrNull() ?: return null, xy[1].toFloatOrNull() ?: return null)
        }

    private fun decodeOp(text: String): MaskOp? {
        val f = text.split(',')
        return when (f[0]) {
            "I" -> if (f.size == 1) MaskOp.Invert else null
            "S" -> {
                if (f.size != 6) return null
                MaskOp.Stroke(
                    mode = MaskMode.fromId(f[1]) ?: return null,
                    points = decodePoints(f[5]) ?: return null,
                    radius = f[2].toFloatOrNull() ?: return null,
                    hardness = f[3].toIntOrNull() ?: return null,
                    strength = f[4].toIntOrNull() ?: return null,
                ).takeIf { it.isValid }
            }
            "R" -> {
                if (f.size != 5) return null
                MaskOp.Region(
                    mode = MaskMode.fromId(f[1]) ?: return null,
                    polygon = decodePoints(f[4]) ?: return null,
                    feather = f[2].toFloatOrNull() ?: return null,
                    invert = decodeFlag(f[3]) ?: return null,
                ).takeIf { it.isValid }
            }
            "C" -> {
                if (f.size != 8) return null
                MaskOp.ColorRange(
                    mode = MaskMode.fromId(f[1]) ?: return null,
                    invert = decodeFlag(f[2]) ?: return null,
                    red = f[3].toIntOrNull() ?: return null,
                    green = f[4].toIntOrNull() ?: return null,
                    blue = f[5].toIntOrNull() ?: return null,
                    tolerance = f[6].toIntOrNull() ?: return null,
                    softness = f[7].toIntOrNull() ?: return null,
                ).takeIf { it.isValid }
            }
            else -> null
        }
    }
}
