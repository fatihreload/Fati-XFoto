package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Picks where the blemish remover and the object eraser take their replacement pixels from.
 *
 * Many places near the stroke are tried. A good one looks like the ring just outside the stroke
 * (so the patch blends in) and is itself plain (no edges or details to copy by mistake). The answer
 * is saved with the step, so the preview and the export use the same one.
 */
object HealSourceFinder {

    private const val RING_SAMPLES = 16
    private const val DISTANCE_STEPS = 10
    private const val ANGLES = 24
    private const val REPRESENTATIVES = 5

    /**
     * The offset to copy from, as fractions of the photo's width and height. Never zero; when nothing
     * fits (a tiny photo, a brush as big as the picture) a plain shift to the side with most room.
     */
    fun find(surface: PixelSurface, points: List<RetouchPoint>, radius: Float): RetouchPoint {
        val w = surface.width
        val h = surface.height
        val scale = max(w, h).toFloat()
        val r = radius * scale
        val pixels = IntArray(w * h)
        surface.read(0, 0, w, h, pixels)

        val px = FloatArray(points.size) { points[it].x * w }
        val py = FloatArray(points.size) { points[it].y * h }
        val reps = IntArray(min(REPRESENTATIVES, points.size)) {
            if (points.size <= REPRESENTATIVES) it else (it * (points.size - 1) / (REPRESENTATIVES - 1))
        }
        val extent = max(px.max() - px.min(), py.max() - py.min())

        // Ring positions around each representative point that are not on the stroke itself.
        val ringX = ArrayList<Float>()
        val ringY = ArrayList<Float>()
        val ringOwner = ArrayList<Int>()
        for ((slot, index) in reps.withIndex()) {
            for (k in 0 until RING_SAMPLES) {
                val a = 2.0 * PI * k / RING_SAMPLES
                val x = px[index] + (1.35f * r * cos(a)).toFloat()
                val y = py[index] + (1.35f * r * sin(a)).toFloat()
                if (distanceToStroke(x, y, px, py) >= 1.1f * r) {
                    ringX += x; ringY += y; ringOwner += slot
                }
            }
        }

        val minDistance = 2.2f * r + 0.5f * extent
        val maxDistance = max(7.5f * r, minDistance * 3f)
        var best = Float.MAX_VALUE
        var bestDx = 0f
        var bestDy = 0f
        for (step in 0 until DISTANCE_STEPS) {
            val d = minDistance * (maxDistance / minDistance).pow(step / (DISTANCE_STEPS - 1f))
            for (k in 0 until ANGLES) {
                val a = 2.0 * PI * k / ANGLES
                val dx = (d * cos(a)).toFloat()
                val dy = (d * sin(a)).toFloat()
                val cost = candidateCost(pixels, w, h, px, py, reps, r, dx, dy, ringX, ringY, ringOwner)
                if (cost < best) {
                    best = cost
                    bestDx = dx
                    bestDy = dy
                }
            }
        }
        if (best == Float.MAX_VALUE) {
            // Nothing fitted: move to the side with the most room.
            val cx = px.average().toFloat()
            val cy = py.average().toFloat()
            val shift = 2.5f * r + 0.5f * extent
            // Room to the right, left, below and above the stroke.
            val room = floatArrayOf(w - cx, cx, h - cy, cy)
            when (room.indices.maxByOrNull { room[it] }) {
                0 -> { bestDx = shift; bestDy = 0f }
                1 -> { bestDx = -shift; bestDy = 0f }
                2 -> { bestDx = 0f; bestDy = shift }
                else -> { bestDx = 0f; bestDy = -shift }
            }
        }
        var ox = RetouchOp.round((bestDx / w).coerceIn(-1f, 1f))
        var oy = RetouchOp.round((bestDy / h).coerceIn(-1f, 1f))
        if (ox == 0f && oy == 0f) ox = 0.01f
        return RetouchPoint(ox, oy)
    }

    private fun distanceToStroke(x: Float, y: Float, px: FloatArray, py: FloatArray): Float {
        if (px.size == 1) return hypot(x - px[0], y - py[0])
        var best = Float.MAX_VALUE
        for (i in 0 until px.size - 1) {
            val dx = px[i + 1] - px[i]
            val dy = py[i + 1] - py[i]
            val len2 = dx * dx + dy * dy
            val t = if (len2 > 0f) (((x - px[i]) * dx + (y - py[i]) * dy) / len2).coerceIn(0f, 1f) else 0f
            best = min(best, hypot(x - (px[i] + t * dx), y - (py[i] + t * dy)))
        }
        return best
    }

    private fun candidateCost(
        pixels: IntArray,
        w: Int,
        h: Int,
        px: FloatArray,
        py: FloatArray,
        reps: IntArray,
        r: Float,
        dx: Float,
        dy: Float,
        ringX: List<Float>,
        ringY: List<Float>,
        ringOwner: List<Int>,
    ): Float {
        val margin = 1.4f * r + 1f
        for (index in reps) {
            val sx = px[index] + dx
            val sy = py[index] + dy
            if (sx < margin || sy < margin || sx > w - margin || sy > h - margin) return Float.MAX_VALUE
            // The patch must not lie on the stroke it replaces.
            if (distanceToStroke(sx, sy, px, py) < 1.3f * r) return Float.MAX_VALUE
        }
        var ssd = 0f
        var count = 0
        for (i in ringX.indices) {
            val a = at(pixels, w, h, ringX[i], ringY[i])
            val b = at(pixels, w, h, ringX[i] + dx, ringY[i] + dy)
            val dr = RetouchMath.red(a) - RetouchMath.red(b)
            val dg = RetouchMath.green(a) - RetouchMath.green(b)
            val db = RetouchMath.blue(a) - RetouchMath.blue(b)
            ssd += (dr * dr + dg * dg + db * db) / 3f
            count++
        }
        if (count == 0) return Float.MAX_VALUE
        var variance = 0f
        for (index in reps) {
            val sx = px[index] + dx
            val sy = py[index] + dy
            var sum = 0f
            var sum2 = 0f
            var n = 0
            for (k in -1..8) {
                val (ox, oy) = if (k < 0) 0f to 0f else {
                    val a = 2.0 * PI * k / 8
                    (0.7f * r * cos(a)).toFloat() to (0.7f * r * sin(a)).toFloat()
                }
                val l = RetouchMath.luma(at(pixels, w, h, sx + ox, sy + oy))
                sum += l; sum2 += l * l; n++
            }
            variance += max(0f, sum2 / n - (sum / n) * (sum / n))
        }
        return ssd / count + 0.5f * variance / reps.size
    }

    private fun at(pixels: IntArray, w: Int, h: Int, x: Float, y: Float): Int =
        pixels[(y.roundToInt().coerceIn(0, h - 1)) * w + x.roundToInt().coerceIn(0, w - 1)]
}
