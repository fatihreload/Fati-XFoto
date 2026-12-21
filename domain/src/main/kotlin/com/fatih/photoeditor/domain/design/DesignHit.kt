package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.PlacedElement
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.ShapeElement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StickerElement
import com.fatih.photoeditor.domain.model.StrokeElement
import com.fatih.photoeditor.domain.model.TextElement
import kotlin.math.max
import kotlin.math.min

/**
 * The area an element covers, as a rectangle round ([cx], [cy]) that is [halfWidth] and [halfHeight]
 * from the middle to its edges before it is turned by [rotation] degrees. All in picture pixels.
 */
class ElementBox(val cx: Float, val cy: Float, val halfWidth: Float, val halfHeight: Float, val rotation: Float) {

    /** The four corners (top left, top right, bottom right, bottom left) as x, y pairs. */
    fun corners(): FloatArray {
        val t = Transforms.placed(cx, cy, rotation)
        val xs = floatArrayOf(-halfWidth, halfWidth, halfWidth, -halfWidth)
        val ys = floatArrayOf(-halfHeight, -halfHeight, halfHeight, halfHeight)
        val out = FloatArray(8)
        for (i in 0 until 4) {
            out[i * 2] = t.mapX(xs[i], ys[i])
            out[i * 2 + 1] = t.mapY(xs[i], ys[i])
        }
        return out
    }

    /** Whether ([x], [y]) is inside, counting [slop] pixels of leeway all round. */
    fun contains(x: Float, y: Float, slop: Float = 0f): Boolean {
        val inverse = Transforms.inverse(Transforms.placed(cx, cy, rotation)) ?: return false
        val lx = inverse.mapX(x, y)
        val ly = inverse.mapY(x, y)
        return lx >= -halfWidth - slop && lx <= halfWidth + slop && ly >= -halfHeight - slop && ly <= halfHeight + slop
    }
}

/** Finding elements on the picture and moving them about. */
object DesignHit {

    fun boxOf(element: PlacedElement, width: Int, height: Int, measurer: TextMeasurer): ElementBox {
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = min(w, h)
        val p = element.placement
        val cx = p.cx * w
        val cy = p.cy * h
        val half = p.size * unit / 2f
        return when (element) {
            is TextElement -> {
                val size = p.size * unit
                val block = TextLayout.measure(
                    element.shown, element.font, element.bold, element.italic, element.align, size, measurer,
                    element.letterSpacing, element.lineSpacing,
                )
                val pad = size * TextLayout.PADDING
                ElementBox(cx, cy, block.width / 2f + pad, block.height / 2f + pad * 0.4f, p.rotation)
            }
            is StickerElement -> ElementBox(cx, cy, half, half, p.rotation)
            is ShapeElement -> {
                val stroke = element.strokeWidth * unit
                val halfHeight = when (element.kind) {
                    ShapeKind.LINE -> max(stroke / 2f, unit * MIN_LINE_HALF)
                    ShapeKind.ARROW -> max(ShapePaths.arrowHeadLength(p.size * unit, stroke) * 0.55f, unit * MIN_LINE_HALF)
                    else -> half * element.aspect
                }
                ElementBox(cx, cy, half, halfHeight, p.rotation)
            }
        }
    }

    /** The topmost element under ([x], [y]), or null. [slop] is the leeway of a finger, in pixels. */
    fun hit(design: Design, x: Float, y: Float, width: Int, height: Int, measurer: TextMeasurer, slop: Float): String? {
        for (element in design.placed.asReversed()) {
            if (boxOf(element, width, height, measurer).contains(x, y, slop)) return element.id
        }
        return null
    }

    /**
     * Design after dragging an eraser through [path] (x, y, x, y... as fractions of the picture): every
     * freehand line the eraser of radius [radius] (a fraction of the shorter side) touches is removed.
     */
    fun erased(design: Design, path: FloatArray, radius: Float, width: Int, height: Int): Design {
        if (design.strokes.isEmpty() || path.size < 2) return design
        val w = width.toFloat()
        val h = height.toFloat()
        val reach = radius * min(w, h)
        val hit = design.strokes.filter { touches(it, path, reach, w, h) }.map { it.id }.toSet()
        return if (hit.isEmpty()) design else design.copy(elements = design.elements.filter { it.id !in hit })
    }

    private fun touches(stroke: StrokeElement, path: FloatArray, reach: Float, w: Float, h: Float): Boolean {
        val limit = reach + stroke.width * min(w, h) / 2f
        val sp = stroke.points
        var i = 0
        while (i < path.size) {
            val px = path[i] * w
            val py = path[i + 1] * h
            if (sp.size == 2) {
                if (distance(px, py, sp[0] * w, sp[1] * h, sp[0] * w, sp[1] * h) <= limit) return true
            } else {
                var j = 0
                while (j + 3 < sp.size) {
                    if (distance(px, py, sp[j] * w, sp[j + 1] * h, sp[j + 2] * w, sp[j + 3] * h) <= limit) return true
                    j += 2
                }
            }
            i += 2
        }
        return false
    }

    /** The distance from a point to a segment. */
    fun distance(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val lengthSquared = dx * dx + dy * dy
        val t = if (lengthSquared == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0f, 1f)
        val ex = ax + t * dx - px
        val ey = ay + t * dy - py
        return kotlin.math.sqrt(ex * ex + ey * ey)
    }

    /**
     * A placement after a drag: moved by ([dx], [dy]) pixels, scaled by [zoom] and turned by [degrees],
     * all measured from [start] (so the whole gesture is calculated from where it began).
     */
    fun gesture(start: Placement, dx: Float, dy: Float, zoom: Float, degrees: Float, width: Int, height: Int): Placement =
        start.copy(
            cx = start.cx + dx / width,
            cy = start.cy + dy / height,
            size = start.size * zoom,
            rotation = start.rotation + degrees,
        ).normalized()

    /** Where the first point of a line of the given [degrees] should end to snap to the nearest 15 degrees, if close. */
    fun snappedRotation(degrees: Float, within: Float = 4f, step: Float = 15f): Float {
        val nearest = Math.round(degrees / step) * step
        return if (kotlin.math.abs(degrees - nearest) <= within) nearest else degrees
    }

    private const val MIN_LINE_HALF = 0.012f
}
