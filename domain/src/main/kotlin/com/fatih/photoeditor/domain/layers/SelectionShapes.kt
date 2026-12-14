package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.model.MaskPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** The outlines a selection is made of: a rectangle, an ellipse or a hand-drawn loop. */
object SelectionShapes {

    const val ELLIPSE_CORNERS = 64

    /** The corners of the rectangle between two opposite corners, clockwise from the top left. */
    fun rectangle(x0: Float, y0: Float, x1: Float, y1: Float): List<MaskPoint> {
        val left = min(x0, x1)
        val right = max(x0, x1)
        val top = min(y0, y1)
        val bottom = max(y0, y1)
        return listOf(
            MaskPoint.create(left, top),
            MaskPoint.create(right, top),
            MaskPoint.create(right, bottom),
            MaskPoint.create(left, bottom),
        )
    }

    /** An ellipse that just fits the box between two opposite corners, as a polygon of [ELLIPSE_CORNERS] corners. */
    fun ellipse(x0: Float, y0: Float, x1: Float, y1: Float): List<MaskPoint> {
        val cx = (x0 + x1) / 2f
        val cy = (y0 + y1) / 2f
        val rx = abs(x1 - x0) / 2f
        val ry = abs(y1 - y0) / 2f
        return List(ELLIPSE_CORNERS) {
            val a = 2.0 * PI * it / ELLIPSE_CORNERS
            MaskPoint.create(cx + rx * cos(a).toFloat(), cy + ry * sin(a).toFloat())
        }
    }

    /** Whether a shape is big enough to select anything: its box must be at least [minSize] of the layer across. */
    fun isUsable(polygon: List<MaskPoint>, minSize: Float = 0.005f): Boolean {
        if (polygon.size < 3) return false
        val w = polygon.maxOf { it.x } - polygon.minOf { it.x }
        val h = polygon.maxOf { it.y } - polygon.minOf { it.y }
        return w >= minSize && h >= minSize
    }
}

/**
 * Cuts a long line of positions down to few corners without moving the line by more than a small
 * distance (the Douglas-Peucker method). The distance is measured on the layer's own picture, so a wide
 * picture is not squashed by working in fractions.
 */
object PointSimplifier {

    /**
     * @param width the picture's width, only for its proportion to [height]
     * @param tolerance the largest move allowed, as a fraction of the picture's long side
     * @param maxPoints at most this many come back; the tolerance grows until that holds
     * @param closed the last point leads back to the first (a loop)
     */
    fun simplify(
        points: List<MaskPoint>,
        width: Float,
        height: Float,
        tolerance: Float,
        maxPoints: Int,
        closed: Boolean = false,
    ): List<MaskPoint> {
        require(maxPoints >= 2) { "Too few points allowed" }
        require(width > 0f && height > 0f) { "Picture must not be empty" }
        val clean = ArrayList<MaskPoint>(points.size)
        for (p in points) {
            if (!p.x.isFinite() || !p.y.isFinite()) continue
            val last = clean.lastOrNull()
            if (last == null || last.x != p.x || last.y != p.y) clean.add(p)
        }
        if (closed && clean.size > 1 && clean.first() == clean.last()) clean.removeAt(clean.size - 1)
        if (clean.size <= 2) return clean

        val long = max(width, height)
        val xs = FloatArray(clean.size) { clean[it].x * width / long }
        val ys = FloatArray(clean.size) { clean[it].y * height / long }
        var tol = max(tolerance, 0f)
        repeat(MAX_ROUNDS) {
            val kept = keep(xs, ys, tol, closed)
            val count = kept.count { it }
            if (count <= maxPoints) return clean.filterIndexed { i, _ -> kept[i] }
            tol = if (tol <= 0f) 0.0005f else tol * 1.6f
        }
        // Still too many (a very wiggly line): spread the points evenly.
        val step = clean.size.toFloat() / maxPoints
        return List(maxPoints) { clean[min(clean.size - 1, (it * step).toInt())] }
    }

    private const val MAX_ROUNDS = 24

    private fun keep(xs: FloatArray, ys: FloatArray, tolerance: Float, closed: Boolean): BooleanArray {
        val n = xs.size
        val kept = BooleanArray(n)
        val stack = ArrayDeque<IntArray>()
        if (closed) {
            // Split the loop at its first point and the point farthest from it, and treat both halves as lines.
            var far = 1
            var best = -1f
            for (i in 1 until n) {
                val d = dist2(xs[i] - xs[0], ys[i] - ys[0])
                if (d > best) {
                    best = d
                    far = i
                }
            }
            kept[0] = true
            kept[far] = true
            stack.addLast(intArrayOf(0, far))
            stack.addLast(intArrayOf(far, n)) // n means "back to point 0"
        } else {
            kept[0] = true
            kept[n - 1] = true
            stack.addLast(intArrayOf(0, n - 1))
        }
        while (stack.isNotEmpty()) {
            val (from, to) = stack.removeLast()
            val toIndex = if (to == n) 0 else to
            if (to - from < 2) continue
            val ax = xs[from]
            val ay = ys[from]
            val dx = xs[toIndex] - ax
            val dy = ys[toIndex] - ay
            val len2 = dx * dx + dy * dy
            var farIndex = -1
            var farDist = tolerance
            for (i in from + 1 until to) {
                val ex = xs[i] - ax
                val ey = ys[i] - ay
                val d = if (len2 <= 0f) {
                    sqrt(dist2(ex, ey))
                } else {
                    val t = ((ex * dx + ey * dy) / len2).coerceIn(0f, 1f)
                    sqrt(dist2(ex - dx * t, ey - dy * t))
                }
                if (d > farDist) {
                    farDist = d
                    farIndex = i
                }
            }
            if (farIndex >= 0) {
                kept[farIndex] = true
                stack.addLast(intArrayOf(from, farIndex))
                stack.addLast(intArrayOf(farIndex, to))
            }
        }
        return kept
    }

    private fun dist2(x: Float, y: Float): Float = x * x + y * y
}
