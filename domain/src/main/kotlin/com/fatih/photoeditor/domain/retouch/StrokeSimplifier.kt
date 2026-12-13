package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import kotlin.math.hypot
import kotlin.math.max

/**
 * Turns the many touch positions of a finger stroke into the few points an operation keeps: the
 * line stays within a fraction of the brush radius of the original, and never has more than
 * [RetouchOp.MAX_POINTS] points.
 */
object StrokeSimplifier {

    fun simplify(
        points: List<RetouchPoint>,
        radius: Float,
        photoWidth: Int,
        photoHeight: Int,
        maxPoints: Int = RetouchOp.MAX_POINTS,
    ): List<RetouchPoint> {
        require(maxPoints >= 2)
        val valid = points.filter { it.isValid }
        if (valid.size <= 1) return valid
        val long = max(photoWidth, photoHeight).toFloat()
        val xs = FloatArray(valid.size) { valid[it].x * photoWidth / long }
        val ys = FloatArray(valid.size) { valid[it].y * photoHeight / long }

        // Points that did not move are dropped first.
        val minMove = radius * 0.05f
        val kept = ArrayList<Int>()
        kept += 0
        for (i in 1 until valid.size) {
            val last = kept.last()
            if (hypot(xs[i] - xs[last], ys[i] - ys[last]) >= minMove) kept += i
        }
        if (kept.size == 1) return listOf(valid[0])
        if (kept.last() != valid.size - 1) kept += valid.size - 1

        var tolerance = max(0.1f * radius, 0.0005f)
        var picked = douglasPeucker(kept, xs, ys, tolerance)
        while (picked.size > maxPoints) {
            tolerance *= 1.5f
            picked = douglasPeucker(kept, xs, ys, tolerance)
        }
        return picked.map { valid[it] }
    }

    private fun douglasPeucker(indices: List<Int>, xs: FloatArray, ys: FloatArray, tolerance: Float): List<Int> {
        val n = indices.size
        val keep = BooleanArray(n)
        keep[0] = true
        keep[n - 1] = true
        val stack = ArrayDeque<IntArray>()
        stack.addLast(intArrayOf(0, n - 1))
        while (stack.isNotEmpty()) {
            val (lo, hi) = stack.removeLast().let { it[0] to it[1] }
            if (hi <= lo + 1) continue
            val ax = xs[indices[lo]]
            val ay = ys[indices[lo]]
            val bx = xs[indices[hi]]
            val by = ys[indices[hi]]
            var far = -1
            var farDistance = tolerance
            for (k in lo + 1 until hi) {
                val d = distanceToSegment(xs[indices[k]], ys[indices[k]], ax, ay, bx, by)
                if (d > farDistance) {
                    farDistance = d
                    far = k
                }
            }
            if (far >= 0) {
                keep[far] = true
                stack.addLast(intArrayOf(lo, far))
                stack.addLast(intArrayOf(far, hi))
            }
        }
        return indices.filterIndexed { k, _ -> keep[k] }
    }

    private fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 > 0f) (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f) else 0f
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }
}
