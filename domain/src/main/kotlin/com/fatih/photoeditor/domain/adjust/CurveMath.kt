package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.model.Curve
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Turns a [Curve] into a 256-entry table. Between control points the curve is a monotone
 * cubic (Fritsch-Carlson): it passes through every point and never overshoots, so a curve
 * that rises between two points can't dip below or above them.
 */
object CurveMath {

    /** Output level 0..255 for each input level 0..255. */
    fun table(curve: Curve): IntArray {
        val n = curve.points.size
        val xs = FloatArray(n) { curve.points[it].x / FULL }
        val ys = FloatArray(n) { curve.points[it].y / FULL }
        val slopes = tangents(xs, ys)
        val result = IntArray(256)
        var segment = 0
        for (level in 0..255) {
            val x = level / 255f
            while (segment < n - 2 && x > xs[segment + 1]) segment++
            val y = when {
                x <= xs[0] -> ys[0]
                x >= xs[n - 1] -> ys[n - 1]
                else -> hermite(xs, ys, slopes, segment, x)
            }
            result[level] = (y * 255f + 0.5f).toInt().coerceIn(0, 255)
        }
        return result
    }

    /** The curve's output (permille) at input [x] (permille). */
    fun valueAt(curve: Curve, x: Int): Int {
        val level = (x.coerceIn(0, Curve.FULL) * 255 + Curve.FULL / 2) / Curve.FULL
        return (table(curve)[level] * Curve.FULL + 127) / 255
    }

    /** A touch that picked a point of [curve]: [curve] already holds a point that was added for it. */
    class Grab(val curve: Curve, val index: Int)

    /**
     * What a finger put down at ([x], [y]) (permille) takes hold of: the nearest existing point,
     * or a new point created on the curve line. Null when the touch is away from both, so a
     * drag that starts in empty space can still scroll the page.
     */
    fun grab(
        curve: Curve,
        x: Int,
        y: Int,
        pointRadius: Int = POINT_RADIUS,
        lineRadius: Int = LINE_RADIUS,
    ): Grab? {
        val existing = curve.nearest(x, y, pointRadius)
        if (existing >= 0) return Grab(curve, existing)
        val onCurve = valueAt(curve, x)
        if (abs(y - onCurve) > lineRadius) return null
        val added = curve.insert(x, onCurve)
        if (added === curve) return null
        return Grab(added, added.points.indexOfFirst { it.x == x.coerceIn(0, Curve.FULL) })
    }

    /** Table of one curve followed by another (single channel first, then master). */
    fun chain(first: IntArray, second: IntArray): IntArray = IntArray(256) { second[first[it]] }

    private fun tangents(xs: FloatArray, ys: FloatArray): FloatArray {
        val n = xs.size
        val secant = FloatArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
        val m = FloatArray(n)
        m[0] = secant[0]
        m[n - 1] = secant[n - 2]
        for (k in 1 until n - 1) {
            m[k] = if (secant[k - 1] * secant[k] <= 0f) 0f else (secant[k - 1] + secant[k]) / 2f
        }
        for (k in 0 until n - 1) {
            if (secant[k] == 0f) {
                m[k] = 0f
                m[k + 1] = 0f
            } else {
                val a = m[k] / secant[k]
                val b = m[k + 1] / secant[k]
                val s = a * a + b * b
                if (s > 9f) {
                    val t = 3f / sqrt(s)
                    m[k] = t * a * secant[k]
                    m[k + 1] = t * b * secant[k]
                }
            }
        }
        return m
    }

    private fun hermite(xs: FloatArray, ys: FloatArray, m: FloatArray, k: Int, x: Float): Float {
        val h = xs[k + 1] - xs[k]
        val t = (x - xs[k]) / h
        val t2 = t * t
        val t3 = t2 * t
        return (2 * t3 - 3 * t2 + 1) * ys[k] + (t3 - 2 * t2 + t) * h * m[k] +
            (-2 * t3 + 3 * t2) * ys[k + 1] + (t3 - t2) * h * m[k + 1]
    }

    const val POINT_RADIUS = 100
    const val LINE_RADIUS = 80

    private const val FULL = Curve.FULL.toFloat()
}
