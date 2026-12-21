package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.geometry.Affine
import com.fatih.photoeditor.domain.model.Border
import com.fatih.photoeditor.domain.model.BrushKind
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.DesignElement
import com.fatih.photoeditor.domain.model.Frame
import com.fatih.photoeditor.domain.model.FrameStyle
import com.fatih.photoeditor.domain.model.ShapeElement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StickerElement
import com.fatih.photoeditor.domain.model.StrokeElement
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.domain.model.Watermark
import com.fatih.photoeditor.domain.model.WatermarkPosition
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Turns a [Design] into the list of things to draw on a picture of [width] x [height] pixels. The same
 * function feeds the on-screen preview (at the size of the preview) and the export (at full size); all
 * sizes in the design are fractions of the shorter side, so both come out the same.
 */
object DesignScene {

    fun build(design: Design, width: Int, height: Int, measurer: TextMeasurer): List<DrawOp> {
        if (width <= 0 || height <= 0) return emptyList()
        val ops = ArrayList<DrawOp>()
        design.frame?.let { ops += FrameScene.frame(it, width.toFloat(), height.toFloat()) }
        design.border?.let { ops += FrameScene.border(it, width.toFloat(), height.toFloat()) }
        for (element in design.elements) ops += element(element, width, height, measurer)
        design.watermark?.let { ops += FrameScene.watermark(it, width.toFloat(), height.toFloat(), measurer) }
        return ops
    }

    /** The operations of one element on a picture of [width] x [height] pixels. */
    fun element(element: DesignElement, width: Int, height: Int, measurer: TextMeasurer): List<DrawOp> {
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = min(w, h)
        return when (element) {
            is TextElement -> text(element, w, h, unit, measurer)
            is StickerElement -> sticker(element, w, h, unit)
            is ShapeElement -> shape(element, w, h, unit)
            is StrokeElement -> stroke(element, w, h, unit)
        }
    }

    // ---- text -------------------------------------------------------------------------------

    private fun text(e: TextElement, w: Float, h: Float, unit: Float, measurer: TextMeasurer): List<DrawOp> {
        val p = e.placement
        val size = p.size * unit
        val alpha = p.opacity / 100f
        val transform = Transforms.placed(p.cx * w, p.cy * h, p.rotation)
        val block = TextLayout.measure(e.shown, e.font, e.bold, e.italic, e.align, size, measurer, e.letterSpacing, e.lineSpacing)
        val ops = ArrayList<DrawOp>()

        e.backdrop?.let { color ->
            val pad = size * TextLayout.PADDING
            ops += PathOp(
                transform, alpha,
                PathBuilder().roundRect(
                    -block.width / 2 - pad, -block.height / 2 - pad * 0.4f,
                    block.width / 2 + pad, block.height / 2 + pad * 0.4f, size * 0.25f,
                ).build(),
                fill = color,
            )
        }

        e.shadow?.let { shadow ->
            val dx = shadow.offsetX * size
            val dy = shadow.offsetY * size
            val core = shadow.opacity / 100f * alpha
            val layers = if (shadow.blur <= 0f) 1 else SHADOW_LAYERS + 1
            // Layers stack up, so each one gets the share that adds up to the wanted opacity at the core.
            val each = 1f - (1f - core).coerceIn(0f, 1f).toDouble().pow(1.0 / layers).toFloat()
            val blurPx = shadow.blur * size
            for (layer in 0 until layers) {
                val strokeWidth = if (layer == 0) 0f else 2f * blurPx * layer / SHADOW_LAYERS
                val layerOpacity = if (layers == 1) core else each
                for (i in block.lines.indices) {
                    if (block.lines[i].isEmpty()) continue
                    ops += TextOp(
                        transform, layerOpacity, block.lines[i], block.lefts[i] + dx, block.baselines[i] + dy,
                        e.font, e.bold, e.italic, size,
                        fill = shadow.color,
                        stroke = if (strokeWidth > 0f) shadow.color else null,
                        strokeWidth = strokeWidth,
                        letterSpacing = e.letterSpacing, underline = e.underline, strikethrough = e.strikethrough,
                    )
                }
            }
        }

        for (i in block.lines.indices) {
            if (block.lines[i].isEmpty()) continue
            ops += TextOp(
                transform, alpha, block.lines[i], block.lefts[i], block.baselines[i],
                e.font, e.bold, e.italic, size,
                fill = e.color,
                stroke = e.outline?.color,
                strokeWidth = e.outline?.let { it.width * size * 2f } ?: 0f,
                letterSpacing = e.letterSpacing, underline = e.underline, strikethrough = e.strikethrough,
            )
        }
        return ops
    }

    // ---- stickers ---------------------------------------------------------------------------

    private fun sticker(e: StickerElement, w: Float, h: Float, unit: Float): List<DrawOp> {
        val art = StickerCatalog.find(e.stickerId) ?: return emptyList()
        val p = e.placement
        val scale = p.size * unit / StickerCatalog.BOX
        val flip = if (e.flipped) -1f else 1f
        val transform = Transforms.placed(p.cx * w, p.cy * h, p.rotation)
        val centre = StickerCatalog.BOX / 2f
        return art.parts.map { part ->
            PathOp(
                transform, p.opacity / 100f,
                part.path.transformed(scale * flip, scale, -centre * scale * flip, -centre * scale),
                fill = part.colorFor(e.tint),
            )
        }
    }

    // ---- shapes -----------------------------------------------------------------------------

    private fun shape(e: ShapeElement, w: Float, h: Float, unit: Float): List<DrawOp> {
        val p = e.placement
        val width = p.size * unit
        val height = width * e.aspect
        val strokeWidth = e.strokeWidth * unit
        val alpha = p.opacity / 100f
        val transform = Transforms.placed(p.cx * w, p.cy * h, p.rotation)
        if (e.kind == ShapeKind.LINE) {
            return listOf(PathOp(transform, alpha, ShapePaths.outline(e.kind, width, height, e.corner), null, e.stroke, strokeWidth))
        }
        if (e.kind == ShapeKind.ARROW) {
            val color = e.stroke ?: return emptyList()
            return listOf(
                PathOp(transform, alpha, ShapePaths.arrowShaft(width, strokeWidth), null, color, strokeWidth),
                PathOp(transform, alpha, ShapePaths.arrowHead(width, strokeWidth), color, color, 0f),
            )
        }
        return listOf(
            PathOp(
                transform, alpha, ShapePaths.outline(e.kind, width, height, e.corner),
                fill = e.fill, stroke = e.stroke, strokeWidth = if (e.stroke != null) strokeWidth else 0f,
                join = if (e.kind == ShapeKind.ROUNDED || e.kind == ShapeKind.ELLIPSE || e.kind == ShapeKind.HEART) LineJoin.ROUND else LineJoin.MITER,
            ),
        )
    }

    // ---- freehand lines ---------------------------------------------------------------------

    private fun stroke(e: StrokeElement, w: Float, h: Float, unit: Float): List<DrawOp> {
        val width = e.width * unit
        val alpha = e.opacity / 100f
        val count = e.points.size / 2
        val x = FloatArray(count) { e.points[it * 2] * w }
        val y = FloatArray(count) { e.points[it * 2 + 1] * h }

        if (count == 1) {
            // A tap makes a dot.
            val dot = PathBuilder().oval(x[0], y[0], width / 2f, width / 2f).build()
            return when (e.brush) {
                BrushKind.NEON -> neon(dot, null, e.color, width, alpha, dot = true)
                else -> listOf(PathOp(Transforms.Identity, alpha * factor(e.brush), dot, fill = e.color))
            }
        }
        val path = smooth(x, y)
        return when (e.brush) {
            BrushKind.PEN -> listOf(PathOp(Transforms.Identity, alpha, path, null, e.color, width))
            BrushKind.MARKER -> listOf(PathOp(Transforms.Identity, alpha * factor(e.brush), path, null, e.color, width))
            BrushKind.HIGHLIGHTER ->
                listOf(PathOp(Transforms.Identity, alpha * factor(e.brush), path, null, e.color, width, LineCap.SQUARE, LineJoin.BEVEL))
            BrushKind.NEON -> neon(path, path, e.color, width, alpha, dot = false)
        }
    }

    private fun factor(brush: BrushKind): Float = when (brush) {
        BrushKind.MARKER -> 0.85f
        BrushKind.HIGHLIGHTER -> 0.4f
        else -> 1f
    }

    /** Wide soft strokes under a bright narrow one. */
    private fun neon(shape: PathData, line: PathData?, color: Int, width: Float, alpha: Float, dot: Boolean): List<DrawOp> {
        val glow = listOf(3.4f to 0.10f, 2.4f to 0.16f, 1.6f to 0.28f)
        val ops = ArrayList<DrawOp>()
        for ((scale, strength) in glow) {
            ops += if (dot || line == null) {
                val b = shape.bounds()!!
                val cx = (b[0] + b[2]) / 2
                val cy = (b[1] + b[3]) / 2
                PathOp(Transforms.Identity, alpha * strength, PathBuilder().oval(cx, cy, width / 2 * scale, width / 2 * scale).build(), fill = color)
            } else {
                PathOp(Transforms.Identity, alpha * strength, line, null, color, width * scale)
            }
        }
        ops += if (dot || line == null) {
            PathOp(Transforms.Identity, alpha, shape, fill = color)
        } else {
            PathOp(Transforms.Identity, alpha, line, null, color, width)
        }
        // The hot white core.
        val core = 0xFFFFFFFF.toInt()
        ops += if (dot || line == null) {
            val b = shape.bounds()!!
            val cx = (b[0] + b[2]) / 2
            val cy = (b[1] + b[3]) / 2
            PathOp(Transforms.Identity, alpha * 0.9f, PathBuilder().oval(cx, cy, width / 2 * 0.45f, width / 2 * 0.45f).build(), fill = core)
        } else {
            PathOp(Transforms.Identity, alpha * 0.9f, line, null, core, width * 0.4f)
        }
        return ops
    }

    /** A line through the points, rounded with quadratic curves through the middle of each segment. */
    fun smooth(x: FloatArray, y: FloatArray): PathData {
        val b = PathBuilder()
        b.moveTo(x[0], y[0])
        if (x.size == 2) {
            b.lineTo(x[1], y[1])
        } else {
            for (i in 1 until x.size - 1) {
                b.quadTo(x[i], y[i], (x[i] + x[i + 1]) / 2f, (y[i] + y[i + 1]) / 2f)
            }
            // Start the first curve at the first point and end at the last point.
            b.lineTo(x[x.size - 1], y[y.size - 1])
        }
        return b.build()
    }

    private const val SHADOW_LAYERS = 5
}

/** Frames, borders and watermarks: everything that is placed against the edges of the picture. */
object FrameScene {
    private val identity: Affine = Transforms.Identity

    fun frame(frame: Frame, w: Float, h: Float): List<DrawOp> {
        val unit = min(w, h)
        val t = frame.thickness * unit
        val color = frame.color
        val accent = frame.accent
        return when (frame.style) {
            FrameStyle.POLAROID -> {
                val window = PathBuilder().rect(0f, 0f, w, h).rect(t, t, w - t, h - 3f * t).build(evenOdd = true)
                listOf(
                    PathOp(identity, 1f, window, fill = color),
                    PathOp(identity, 0.3f, PathBuilder().rect(t, t, w - t, h - 3f * t).build(), null, accent, max(unit * 0.003f, 1f), join = LineJoin.MITER),
                )
            }
            FrameStyle.FILM -> {
                val band = t * 1.5f
                val bands = PathBuilder().rect(0f, 0f, w, band).rect(0f, h - band, w, h).build()
                val pitch = band * 0.9f
                val holeW = band * 0.42f
                val holeH = band * 0.5f
                val count = max(1, ((w - pitch) / pitch).toInt())
                val holes = PathBuilder()
                val startX = (w - (count - 1) * pitch - holeW) / 2f
                for (i in 0 until count) {
                    val x = startX + i * pitch
                    holes.roundRect(x, (band - holeH) / 2f, x + holeW, (band + holeH) / 2f, holeW * 0.25f)
                    holes.roundRect(x, h - band + (band - holeH) / 2f, x + holeW, h - band + (band + holeH) / 2f, holeW * 0.25f)
                }
                listOf(PathOp(identity, 1f, bands, fill = color), PathOp(identity, 1f, holes.build(), fill = accent))
            }
            FrameStyle.DOUBLE -> {
                val band = PathBuilder().rect(0f, 0f, w, h).rect(t, t, w - t, h - t).build(evenOdd = true)
                val inset = t * 1.6f
                listOf(
                    PathOp(identity, 1f, band, fill = color),
                    PathOp(identity, 1f, PathBuilder().rect(inset, inset, w - inset, h - inset).build(), null, accent, max(t * 0.12f, 1f), join = LineJoin.MITER),
                )
            }
            FrameStyle.MAT -> {
                val m = t * 1.8f
                val band = PathBuilder().rect(0f, 0f, w, h).rect(m, m, w - m, h - m).build(evenOdd = true)
                val line = max(t * 0.1f, 1f)
                listOf(
                    PathOp(identity, 1f, band, fill = color),
                    PathOp(identity, 0.28f, PathBuilder().rect(m + line, m + line, w - m - line, h - m - line).build(), null, 0xFF000000.toInt(), line * 1.6f, join = LineJoin.MITER),
                    PathOp(identity, 1f, PathBuilder().rect(m, m, w - m, h - m).build(), null, accent, line, join = LineJoin.MITER),
                )
            }
            FrameStyle.ROUNDED -> {
                val band = PathBuilder().rect(0f, 0f, w, h).roundRect(t, t, w - t, h - t, t * 1.4f).build(evenOdd = true)
                listOf(PathOp(identity, 1f, band, fill = color))
            }
            FrameStyle.CORNERS -> {
                val inset = t * 0.8f
                val length = min(t * 4.5f, unit * 0.3f)
                val brackets = PathBuilder()
                    .moveTo(inset, inset + length).lineTo(inset, inset).lineTo(inset + length, inset)
                    .moveTo(w - inset - length, inset).lineTo(w - inset, inset).lineTo(w - inset, inset + length)
                    .moveTo(w - inset, h - inset - length).lineTo(w - inset, h - inset).lineTo(w - inset - length, h - inset)
                    .moveTo(inset + length, h - inset).lineTo(inset, h - inset).lineTo(inset, h - inset - length)
                    .build()
                listOf(
                    PathOp(identity, 0.35f, PathBuilder().rect(inset, inset, w - inset, h - inset).build(), null, accent, max(t * 0.06f, 1f), join = LineJoin.MITER),
                    PathOp(identity, 1f, brackets, null, color, max(t * 0.3f, 1.5f), LineCap.SQUARE, LineJoin.MITER),
                )
            }
            FrameStyle.VINTAGE -> {
                val band = PathBuilder().rect(0f, 0f, w, h).rect(t, t, w - t, h - t).build(evenOdd = true)
                val a = t * 0.6f
                val b = t * 0.78f
                listOf(
                    PathOp(identity, 1f, band, fill = color),
                    PathOp(identity, 1f, PathBuilder().rect(a, a, w - a, h - a).build(), null, accent, max(t * 0.08f, 1f), join = LineJoin.MITER),
                    PathOp(identity, 0.7f, PathBuilder().rect(b, b, w - b, h - b).build(), null, accent, max(t * 0.035f, 1f), join = LineJoin.MITER),
                )
            }
            FrameStyle.NEON -> {
                val inset = t * 0.8f
                val outline = PathBuilder().roundRect(inset, inset, w - inset, h - inset, t * 0.8f).build()
                val core = t * 0.28f
                listOf(
                    PathOp(identity, 0.10f, outline, null, color, core * 3.6f),
                    PathOp(identity, 0.16f, outline, null, color, core * 2.6f),
                    PathOp(identity, 0.30f, outline, null, color, core * 1.8f),
                    PathOp(identity, 1f, outline, null, color, core),
                    PathOp(identity, 0.95f, outline, null, accent, core * 0.4f),
                )
            }
        }
    }

    fun border(border: Border, w: Float, h: Float): List<DrawOp> {
        val unit = min(w, h)
        val t = border.thickness * unit
        val r = border.radius * unit
        val ring = PathBuilder().rect(0f, 0f, w, h).roundRect(t, t, w - t, h - t, r).build(evenOdd = true)
        return listOf(PathOp(identity, 1f, ring, fill = border.color))
    }

    fun watermark(mark: Watermark, w: Float, h: Float, measurer: TextMeasurer): List<DrawOp> {
        val unit = min(w, h)
        val size = mark.size * unit
        val alpha = mark.opacity / 100f
        val width = measurer.width(mark.text, mark.font, mark.bold, false, size)
        val ascent = measurer.ascent(mark.font, mark.bold, false) * size
        val descent = measurer.descent(mark.font, mark.bold, false) * size
        if (mark.tiled) return tiled(mark, w, h, size, width, alpha)

        val margin = unit * 0.03f
        val x = when (mark.position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.LEFT, WatermarkPosition.BOTTOM_LEFT -> margin
            WatermarkPosition.TOP, WatermarkPosition.CENTER, WatermarkPosition.BOTTOM -> (w - width) / 2f
            WatermarkPosition.TOP_RIGHT, WatermarkPosition.RIGHT, WatermarkPosition.BOTTOM_RIGHT -> w - margin - width
        }
        val y = when (mark.position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP, WatermarkPosition.TOP_RIGHT -> margin + ascent
            WatermarkPosition.LEFT, WatermarkPosition.CENTER, WatermarkPosition.RIGHT -> (h - (ascent + descent)) / 2f + ascent
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM, WatermarkPosition.BOTTOM_RIGHT -> h - margin - descent
        }
        // A faint dark copy underneath keeps a white mark readable on a light picture.
        val shift = size * 0.04f
        return listOf(
            TextOp(identity, alpha * 0.5f, mark.text, x + shift, y + shift, mark.font, mark.bold, false, size, fill = 0xFF000000.toInt()),
            TextOp(identity, alpha, mark.text, x, y, mark.font, mark.bold, false, size, fill = mark.color),
        )
    }

    private fun tiled(mark: Watermark, w: Float, h: Float, size: Float, textWidth: Float, alpha: Float): List<DrawOp> {
        var pitchX = textWidth * 1.5f + size * 2f
        var pitchY = size * 4.5f
        val reach = hypot(w, h) / 2f
        val estimate = (2 * reach / pitchX + 1) * (2 * reach / pitchY + 1)
        if (estimate > MAX_TILES) {
            val grow = sqrt(estimate / MAX_TILES)
            pitchX *= grow
            pitchY *= grow
        }
        val transform = Transforms.placed(w / 2f, h / 2f, -30f)
        val ops = ArrayList<DrawOp>()
        var row = 0
        var y = -reach
        while (y <= reach) {
            var x = -reach - if (row % 2 == 1) pitchX / 2f else 0f
            while (x <= reach) {
                ops += TextOp(transform, alpha, mark.text, x - textWidth / 2f, y, mark.font, mark.bold, false, size, fill = mark.color)
                x += pitchX
            }
            y += pitchY
            row++
        }
        return ops
    }

    private const val MAX_TILES = 500
}
