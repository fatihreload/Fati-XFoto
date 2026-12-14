package com.fatih.photoeditor.domain.layers

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Fills a polygon with smooth edges. Each pixel row is sampled on [SUB] lines and the share of every
 * pixel that lies inside is worked out exactly along the line, so a shape's area comes out right and
 * its edge is not stair-stepped. Overlapping parts count as outside (even-odd rule).
 */
internal object PolygonFill {

    private const val SUB = 4

    /**
     * The coverage, 0..255, of the polygon with corners ([xs], [ys]) given in pixels of a
     * [width] by [height] raster. The pixel (x, y) covers the square from (x, y) to (x + 1, y + 1).
     */
    fun fill(xs: FloatArray, ys: FloatArray, width: Int, height: Int, checkCancelled: () -> Unit = {}): ByteArray {
        require(xs.size == ys.size) { "Corner lists differ in size" }
        require(width > 0 && height > 0) { "Raster must not be empty" }
        val out = ByteArray(width * height)
        val n = xs.size
        if (n < 3) return out

        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in 0 until n) {
            if (!xs[i].isFinite() || !ys[i].isFinite()) return out
            minY = min(minY, ys[i])
            maxY = max(maxY, ys[i])
        }
        val firstRow = max(0, floor(minY).toInt())
        val endRow = min(height, ceil(maxY).toInt())

        val acc = FloatArray(width)
        val crossings = FloatArray(n)
        for (y in firstRow until endRow) {
            if ((y and 31) == 0) checkCancelled()
            var lo = width
            var hi = -1
            for (k in 0 until SUB) {
                val sy = y + (k + 0.5f) / SUB
                var count = 0
                for (i in 0 until n) {
                    val j = if (i == n - 1) 0 else i + 1
                    val ya = ys[i]
                    val yb = ys[j]
                    if ((ya <= sy) != (yb <= sy)) {
                        crossings[count++] = xs[i] + (sy - ya) * (xs[j] - xs[i]) / (yb - ya)
                    }
                }
                sort(crossings, count)
                var c = 0
                while (c + 1 < count) {
                    val xa = crossings[c].coerceIn(0f, width.toFloat())
                    val xb = crossings[c + 1].coerceIn(0f, width.toFloat())
                    c += 2
                    if (xb <= xa) continue
                    val ia = floor(xa).toInt()
                    val ib = floor(xb).toInt()
                    if (ia == ib) {
                        acc[ia] += xb - xa
                    } else {
                        acc[ia] += (ia + 1) - xa
                        for (i in ia + 1 until ib) acc[i] += 1f
                        if (ib < width) acc[ib] += xb - ib
                    }
                    lo = min(lo, ia)
                    hi = max(hi, min(ib, width - 1))
                }
            }
            if (hi >= lo) {
                val row = y * width
                for (x in lo..hi) {
                    val v = acc[x]
                    acc[x] = 0f
                    out[row + x] = (v * 255f / SUB + 0.5f).toInt().coerceIn(0, 255).toByte()
                }
            }
        }
        return out
    }

    /** Insertion sort of the first [count] values; polygons are small. */
    private fun sort(a: FloatArray, count: Int) {
        for (i in 1 until count) {
            val v = a[i]
            var j = i - 1
            while (j >= 0 && a[j] > v) {
                a[j + 1] = a[j]
                j--
            }
            a[j + 1] = v
        }
    }
}
