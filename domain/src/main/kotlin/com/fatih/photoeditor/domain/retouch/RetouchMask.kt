package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.geometry.PixelRect
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Where an operation works and how strongly, pixel by pixel. */
internal sealed interface RetouchMask {

    /** The smallest rectangle (inside the image) that holds every pixel with coverage above zero. */
    val bounds: PixelRect

    /** Writes the coverage (0..1) of the rectangle [rect], which lies inside [bounds], row after row. */
    fun fill(rect: PixelRect, into: FloatArray)
}

/**
 * A brush stroke: every pixel within [radius] of the line through [xs]/[ys] (pixel coordinates).
 * Full strength up to half the radius, then a smooth fade to nothing at the radius.
 */
internal class StrokeMask(
    private val xs: FloatArray,
    private val ys: FloatArray,
    private val radius: Float,
    imageWidth: Int,
    imageHeight: Int,
) : RetouchMask {

    override val bounds: PixelRect

    init {
        require(xs.isNotEmpty() && xs.size == ys.size)
        var minX = xs[0]
        var maxX = xs[0]
        var minY = ys[0]
        var maxY = ys[0]
        for (i in 1 until xs.size) {
            minX = min(minX, xs[i]); maxX = max(maxX, xs[i])
            minY = min(minY, ys[i]); maxY = max(maxY, ys[i])
        }
        bounds = PixelRect(
            floor(minX - radius).toInt().coerceIn(0, imageWidth),
            floor(minY - radius).toInt().coerceIn(0, imageHeight),
            ceil(maxX + radius).toInt().coerceIn(0, imageWidth),
            ceil(maxY + radius).toInt().coerceIn(0, imageHeight),
        )
    }

    override fun fill(rect: PixelRect, into: FloatArray) {
        val w = rect.width
        java.util.Arrays.fill(into, 0, w * rect.height, 0f)
        val segments = if (xs.size == 1) 1 else xs.size - 1
        for (s in 0 until segments) {
            val ax = xs[s]
            val ay = ys[s]
            val bx = if (xs.size == 1) ax else xs[s + 1]
            val by = if (xs.size == 1) ay else ys[s + 1]
            val x0 = max(rect.left, floor(min(ax, bx) - radius).toInt())
            val x1 = min(rect.right, ceil(max(ax, bx) + radius).toInt())
            val y0 = max(rect.top, floor(min(ay, by) - radius).toInt())
            val y1 = min(rect.bottom, ceil(max(ay, by) + radius).toInt())
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            for (y in y0 until y1) {
                val py = y + 0.5f
                val row = (y - rect.top) * w - rect.left
                for (x in x0 until x1) {
                    val px = x + 0.5f
                    var t = if (len2 > 0f) ((px - ax) * dx + (py - ay) * dy) / len2 else 0f
                    t = if (t < 0f) 0f else if (t > 1f) 1f else t
                    val ex = px - (ax + t * dx)
                    val ey = py - (ay + t * dy)
                    val d = sqrt(ex * ex + ey * ey) / radius
                    if (d < 1f) {
                        val v = if (d <= 0.5f) 1f else 1f - RetouchMath.smoothstep(0.5f, 1f, d)
                        val i = row + x
                        if (v > into[i]) into[i] = v
                    }
                }
            }
        }
    }
}

/** A face: full strength inside 80 % of the ellipse, fading to nothing at its edge. Pixel coordinates. */
internal class EllipseMask(
    private val cx: Float,
    private val cy: Float,
    private val rx: Float,
    private val ry: Float,
    imageWidth: Int,
    imageHeight: Int,
) : RetouchMask {

    override val bounds = PixelRect(
        floor(cx - rx).toInt().coerceIn(0, imageWidth),
        floor(cy - ry).toInt().coerceIn(0, imageHeight),
        ceil(cx + rx).toInt().coerceIn(0, imageWidth),
        ceil(cy + ry).toInt().coerceIn(0, imageHeight),
    )

    override fun fill(rect: PixelRect, into: FloatArray) {
        val w = rect.width
        for (y in rect.top until rect.bottom) {
            val ny = (y + 0.5f - cy) / ry
            val row = (y - rect.top) * w - rect.left
            for (x in rect.left until rect.right) {
                val nx = (x + 0.5f - cx) / rx
                val rho = sqrt(nx * nx + ny * ny)
                into[row + x] = if (rho >= 1f) 0f else if (rho <= 0.8f) 1f else 1f - RetouchMath.smoothstep(0.8f, 1f, rho)
            }
        }
    }
}
