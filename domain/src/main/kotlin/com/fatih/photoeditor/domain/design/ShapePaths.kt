package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.model.ShapeKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The outlines of the shapes, centred on the origin and [width] x [height] big. */
object ShapePaths {

    /** The inside of a shape. A line has none; an arrow's head is made by [arrowHead]. */
    fun outline(kind: ShapeKind, width: Float, height: Float, corner: Float): PathData {
        val w = width / 2f
        val h = height / 2f
        val b = PathBuilder()
        when (kind) {
            ShapeKind.RECTANGLE -> b.rect(-w, -h, w, h)
            ShapeKind.ROUNDED -> b.roundRect(-w, -h, w, h, corner.coerceIn(0f, 1f) * min(w, h))
            ShapeKind.ELLIPSE -> b.oval(0f, 0f, w, h)
            ShapeKind.TRIANGLE -> b.polygon(0f, -h, w, h, -w, h)
            ShapeKind.DIAMOND -> b.polygon(0f, -h, w, 0f, 0f, h, -w, 0f)
            ShapeKind.HEXAGON -> b.polygon(-w, 0f, -w / 2, -h, w / 2, -h, w, 0f, w / 2, h, -w / 2, h)
            ShapeKind.STAR -> {
                val coords = FloatArray(20)
                for (i in 0 until 10) {
                    val radius = if (i % 2 == 0) 1f else STAR_INNER
                    val angle = -PI / 2 + i * PI / 5
                    coords[i * 2] = (cos(angle) * radius * w).toFloat()
                    coords[i * 2 + 1] = (sin(angle) * radius * h).toFloat()
                }
                b.polygon(*coords)
            }
            ShapeKind.HEART -> {
                // Written in a unit box, then stretched to fit.
                val sx = width
                val sy = height
                b.moveTo(0f, 0.5f * sy)
                b.cubicTo(-0.12f * sx, 0.38f * sy, -0.5f * sx, 0.12f * sy, -0.5f * sx, -0.18f * sy)
                b.cubicTo(-0.5f * sx, -0.42f * sy, -0.15f * sx, -0.55f * sy, 0f, -0.28f * sy)
                b.cubicTo(0.15f * sx, -0.55f * sy, 0.5f * sx, -0.42f * sy, 0.5f * sx, -0.18f * sy)
                b.cubicTo(0.5f * sx, 0.12f * sy, 0.12f * sx, 0.38f * sy, 0f, 0.5f * sy)
                b.close()
            }
            ShapeKind.LINE, ShapeKind.ARROW -> b.moveTo(-w, 0f).lineTo(w, 0f)
        }
        return b.build()
    }

    /** The line of an arrow, which stops short of the head. */
    fun arrowShaft(length: Float, strokeWidth: Float): PathData {
        val head = arrowHeadLength(length, strokeWidth)
        return PathBuilder().moveTo(-length / 2, 0f).lineTo(length / 2 - head * 0.8f, 0f).build()
    }

    fun arrowHead(length: Float, strokeWidth: Float): PathData {
        val head = arrowHeadLength(length, strokeWidth)
        val tip = length / 2
        return PathBuilder().polygon(tip, 0f, tip - head, -head * 0.55f, tip - head, head * 0.55f).build()
    }

    fun arrowHeadLength(length: Float, strokeWidth: Float): Float =
        maxOf(strokeWidth * 3.5f, length * 0.1f).coerceAtMost(length * 0.5f)

    private const val STAR_INNER = 0.382f
}
