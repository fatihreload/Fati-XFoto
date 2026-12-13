package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.model.RetouchPoint
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Cuts a long stroke into pieces that each fit in a small working rectangle, so that a stroke over
 * the whole photo never needs a whole-photo buffer. The cuts depend only on the stroke and the
 * photo's proportions (never on its pixel size), so the preview and the export cut in the same
 * places. Neighbouring pieces share one point, so the stroke stays in one piece.
 */
internal object StrokeChunker {

    /** The widest a piece may be, as a fraction of the long side of the photo, for a brush of [radius]. */
    fun extent(radius: Float): Float = max(0.03f, 0.28f - 2f * radius)

    fun chunks(points: List<RetouchPoint>, width: Int, height: Int, radius: Float): List<List<RetouchPoint>> {
        if (points.isEmpty()) return emptyList()
        val long = max(width, height).toFloat()
        val limit = extent(radius)
        val step = limit / 2f
        // Long jumps between two points get points of their own, on the same line.
        val dense = ArrayList<RetouchPoint>(points.size)
        dense += points[0]
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val dx = (b.x - a.x) * width / long
            val dy = (b.y - a.y) * height / long
            val length = sqrt(dx * dx + dy * dy)
            val parts = max(1, ceil(length / step).toInt())
            for (k in 1 until parts) {
                val t = k / parts.toFloat()
                dense += RetouchPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            }
            dense += b
        }

        val result = ArrayList<List<RetouchPoint>>()
        var current = ArrayList<RetouchPoint>()
        var minX = 0f
        var maxX = 0f
        var minY = 0f
        var maxY = 0f
        for (p in dense) {
            val x = p.x * width / long
            val y = p.y * height / long
            if (current.isEmpty()) {
                current += p
                minX = x; maxX = x; minY = y; maxY = y
                continue
            }
            val nMinX = min(minX, x)
            val nMaxX = max(maxX, x)
            val nMinY = min(minY, y)
            val nMaxY = max(maxY, y)
            if (nMaxX - nMinX > limit || nMaxY - nMinY > limit) {
                result += current
                val last = current.last()
                current = ArrayList()
                current += last
                val lx = last.x * width / long
                val ly = last.y * height / long
                minX = lx; maxX = lx; minY = ly; maxY = ly
                minX = min(minX, x); maxX = max(maxX, x); minY = min(minY, y); maxY = max(maxY, y)
                current += p
            } else {
                current += p
                minX = nMinX; maxX = nMaxX; minY = nMinY; maxY = nMaxY
            }
        }
        if (current.size > 1 || result.isEmpty()) result += current
        return result
    }
}
