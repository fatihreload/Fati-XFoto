package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.model.LayerMask
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.retouch.RetouchMath
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How much of a layer shows at each of its pixels: 0 (hidden) to 255 (fully shown). */
class MaskRaster(val width: Int, val height: Int, val data: ByteArray) {

    init {
        require(width > 0 && height > 0) { "Mask must not be empty" }
        require(data.size == width * height) { "Mask size does not match" }
    }

    operator fun get(x: Int, y: Int): Int = data[y * width + x].toInt() and 0xFF

    fun copy(): MaskRaster = MaskRaster(width, height, data.copyOf())

    /** The mask at a position given as fractions of the layer (pixel centres at half pixels), 0..1, edge pixels extended. */
    fun sample(u: Float, v: Float): Float {
        val fx = (u * width - 0.5f).coerceIn(0f, (width - 1).toFloat())
        val fy = (v * height - 0.5f).coerceIn(0f, (height - 1).toFloat())
        val x0 = fx.toInt()
        val y0 = fy.toInt()
        val x1 = min(x0 + 1, width - 1)
        val y1 = min(y0 + 1, height - 1)
        val tx = fx - x0
        val ty = fy - y0
        val top = this[x0, y0] * (1f - tx) + this[x1, y0] * tx
        val bottom = this[x0, y1] * (1f - tx) + this[x1, y1] * tx
        return (top * (1f - ty) + bottom * ty) / 255f
    }

    companion object {
        fun filled(width: Int, height: Int, shown: Boolean): MaskRaster =
            MaskRaster(width, height, ByteArray(width * height).also { if (shown) it.fill(-1) })
    }
}

/**
 * Turns the steps of a [LayerMask] into a [MaskRaster]. The steps are applied one after another in the
 * order they were made, on a raster of any size, because positions and sizes are saved as fractions.
 * The same steps on a small and on a large raster give the same picture, only sharper.
 */
object MaskRenderer {

    /** Wider than this (in pixels of the long side) a feathered selection is blurred on a smaller copy. */
    private const val FEATHER_WORK_EDGE = 768f

    /** Below this many pixels of fade a selection edge is just anti-aliased. */
    private const val MIN_FEATHER_PIXELS = 2f

    /**
     * @param pixels the layer's colours (ARGB, [width] by [height]); only a colour-range step needs them,
     *   and it does nothing without them
     */
    fun render(
        mask: LayerMask,
        width: Int,
        height: Int,
        pixels: IntArray? = null,
        checkCancelled: () -> Unit = {},
    ): MaskRaster {
        val raster = MaskRaster.filled(width, height, shown = !mask.hideAll)
        for (op in mask.ops) {
            checkCancelled()
            apply(raster, op, pixels, checkCancelled)
        }
        return raster
    }

    /** Applies one more step to a raster that already holds the steps before it. */
    fun apply(raster: MaskRaster, op: MaskOp, pixels: IntArray? = null, checkCancelled: () -> Unit = {}) {
        when (op) {
            is MaskOp.Stroke -> stroke(raster, op, checkCancelled)
            is MaskOp.Region -> region(raster, op, checkCancelled)
            is MaskOp.ColorRange -> colorRange(raster, op, pixels)
            MaskOp.Invert -> {
                val d = raster.data
                for (i in d.indices) d[i] = (255 - (d[i].toInt() and 0xFF)).toByte()
            }
        }
    }

    private fun mix(m: Int, mode: MaskMode, a: Int): Int = when (mode) {
        MaskMode.REVEAL -> m + ((255 - m) * a + 127) / 255
        MaskMode.HIDE -> m - (m * a + 127) / 255
    }

    // ---- brush and eraser -------------------------------------------------------------

    private fun stroke(raster: MaskRaster, op: MaskOp.Stroke, checkCancelled: () -> Unit) {
        val w = raster.width
        val h = raster.height
        val radius = op.radius * max(w, h)
        val outer = radius + 0.5f
        val inner = min(radius * op.hardness / 100f, outer - 1f)
        val n = op.points.size
        val px = FloatArray(n) { op.points[it].x * w }
        val py = FloatArray(n) { op.points[it].y * h }

        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in 0 until n) {
            minX = min(minX, px[i]); maxX = max(maxX, px[i])
            minY = min(minY, py[i]); maxY = max(maxY, py[i])
        }
        val x0 = floor(minX - outer).toInt().coerceIn(0, w)
        val x1 = ceil(maxX + outer).toInt().coerceIn(0, w)
        val y0 = floor(minY - outer).toInt().coerceIn(0, h)
        val y1 = ceil(maxY + outer).toInt().coerceIn(0, h)
        if (x1 <= x0 || y1 <= y0) return
        val bw = x1 - x0
        val cover = ByteArray(bw * (y1 - y0))

        // Every segment lays down its own coverage; the strongest wins, so a stroke crossing itself
        // does not apply twice.
        val segments = if (n == 1) 1 else n - 1
        for (s in 0 until segments) {
            checkCancelled()
            val ax = px[s]
            val ay = py[s]
            val bx = px[min(s + 1, n - 1)]
            val by = py[min(s + 1, n - 1)]
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val rowFrom = max(y0, ceil(min(ay, by) - outer - 0.5f).toInt())
            val rowTo = min(y1 - 1, floor(max(ay, by) + outer - 0.5f).toInt())
            for (y in rowFrom..rowTo) {
                val cy = y + 0.5f
                // The columns this segment can reach on this row.
                val left: Float
                val right: Float
                if (dy > -1e-6f && dy < 1e-6f) {
                    if (cy < ay - outer || cy > ay + outer) continue
                    left = min(ax, bx) - outer
                    right = max(ax, bx) + outer
                } else {
                    val t1 = (cy - outer - ay) / dy
                    val t2 = (cy + outer - ay) / dy
                    val tLow = min(t1, t2).coerceIn(0f, 1f)
                    val tHigh = max(t1, t2).coerceIn(0f, 1f)
                    val xa = ax + dx * tLow
                    val xb = ax + dx * tHigh
                    left = min(xa, xb) - outer
                    right = max(xa, xb) + outer
                }
                val colFrom = max(x0, ceil(left - 0.5f).toInt())
                val colTo = min(x1 - 1, floor(right - 0.5f).toInt())
                val rowBase = (y - y0) * bw - x0
                for (x in colFrom..colTo) {
                    val cx = x + 0.5f
                    val ex = cx - ax
                    val ey = cy - ay
                    val t = if (len2 > 0f) ((ex * dx + ey * dy) / len2).coerceIn(0f, 1f) else 0f
                    val qx = ex - dx * t
                    val qy = ey - dy * t
                    val d = sqrt(qx * qx + qy * qy)
                    if (d >= outer) continue
                    val c = 1f - RetouchMath.smoothstep(inner, outer, d)
                    val value = (c * 255f + 0.5f).toInt()
                    if (value > (cover[rowBase + x].toInt() and 0xFF)) cover[rowBase + x] = value.toByte()
                }
            }
        }

        val data = raster.data
        for (y in y0 until y1) {
            val rowBase = (y - y0) * bw - x0
            val target = y * w
            for (x in x0 until x1) {
                val c = cover[rowBase + x].toInt() and 0xFF
                if (c == 0) continue
                val a = (c * op.strength + 50) / 100
                data[target + x] = mix(data[target + x].toInt() and 0xFF, op.mode, a).toByte()
            }
        }
    }

    // ---- selections -------------------------------------------------------------------

    private fun region(raster: MaskRaster, op: MaskOp.Region, checkCancelled: () -> Unit) {
        val w = raster.width
        val h = raster.height
        val featherPixels = op.feather * max(w, h)
        val cover = if (featherPixels < MIN_FEATHER_PIXELS) {
            fillPolygon(op, w, h, checkCancelled)
        } else {
            featheredCover(op, w, h, featherPixels, checkCancelled)
        }
        val data = raster.data
        for (i in data.indices) {
            var c = cover[i].toInt() and 0xFF
            if (op.invert) c = 255 - c
            if (c == 0) continue
            data[i] = mix(data[i].toInt() and 0xFF, op.mode, c).toByte()
        }
    }

    private fun fillPolygon(op: MaskOp.Region, w: Int, h: Int, checkCancelled: () -> Unit): ByteArray {
        val xs = FloatArray(op.polygon.size) { op.polygon[it].x * w }
        val ys = FloatArray(op.polygon.size) { op.polygon[it].y * h }
        return PolygonFill.fill(xs, ys, w, h, checkCancelled)
    }

    /** The shape with its edge faded over [featherPixels]; the blur runs on a smaller copy and is stretched back. */
    private fun featheredCover(
        op: MaskOp.Region,
        w: Int,
        h: Int,
        featherPixels: Float,
        checkCancelled: () -> Unit,
    ): ByteArray {
        val step = max(1, ceil(max(w, h) / FEATHER_WORK_EDGE).toInt())
        val lw = max(1, ceil(w.toFloat() / step).toInt())
        val lh = max(1, ceil(h.toFloat() / step).toInt())
        val xs = FloatArray(op.polygon.size) { op.polygon[it].x * lw }
        val ys = FloatArray(op.polygon.size) { op.polygon[it].y * lh }
        val small = PolygonFill.fill(xs, ys, lw, lh, checkCancelled)
        val a = FloatArray(lw * lh) { (small[it].toInt() and 0xFF) / 255f }
        val b = FloatArray(lw * lh)
        val tmp = FloatArray(lw * lh)
        // Two passes of a box blur make a smooth fade about as wide as the feather.
        val radius = max(1, (featherPixels / step / 4f).roundToInt())
        checkCancelled()
        RetouchMath.boxBlur(a, b, tmp, lw, lh, radius)
        checkCancelled()
        RetouchMath.boxBlur(b, a, tmp, lw, lh, radius)

        val out = ByteArray(w * h)
        val colLow = IntArray(w)
        val colHigh = IntArray(w)
        val colT = FloatArray(w)
        for (x in 0 until w) {
            val f = ((x + 0.5f) * lw / w - 0.5f).coerceIn(0f, (lw - 1).toFloat())
            val i = f.toInt()
            colLow[x] = i
            colHigh[x] = min(i + 1, lw - 1)
            colT[x] = f - i
        }
        for (y in 0 until h) {
            if ((y and 63) == 0) checkCancelled()
            val f = ((y + 0.5f) * lh / h - 0.5f).coerceIn(0f, (lh - 1).toFloat())
            val j = f.toInt()
            val ty = f - j
            val rowA = j * lw
            val rowB = min(j + 1, lh - 1) * lw
            val target = y * w
            for (x in 0 until w) {
                val tx = colT[x]
                val top = a[rowA + colLow[x]] * (1f - tx) + a[rowA + colHigh[x]] * tx
                val bottom = a[rowB + colLow[x]] * (1f - tx) + a[rowB + colHigh[x]] * tx
                val v = top * (1f - ty) + bottom * ty
                out[target + x] = (v * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    // ---- colour range -----------------------------------------------------------------

    private fun colorRange(raster: MaskRaster, op: MaskOp.ColorRange, pixels: IntArray?) {
        val data = raster.data
        if (pixels == null || pixels.size != data.size) return
        val outer = op.tolerance / 100f * MAX_COLOR_DISTANCE
        val inner = outer * (1f - op.softness / 100f)
        for (i in data.indices) {
            val p = pixels[i]
            val dr = ((p shr 16) and 0xFF) - op.red
            val dg = ((p shr 8) and 0xFF) - op.green
            val db = (p and 0xFF) - op.blue
            val d = sqrt((dr * dr + dg * dg + db * db).toFloat()) / FULL_COLOR_DISTANCE
            var c = if (outer <= inner) {
                if (d <= outer) 1f else 0f
            } else {
                1f - RetouchMath.smoothstep(inner, outer, d)
            }
            if (op.invert) c = 1f - c
            val a = (c * 255f + 0.5f).toInt()
            if (a > 0) data[i] = mix(data[i].toInt() and 0xFF, op.mode, a).toByte()
        }
    }

    /** The distance between black and white in RGB, so colour distances run 0..1. */
    private const val FULL_COLOR_DISTANCE = 441.67295f

    /** Tolerance 100 reaches this fraction of the whole colour range. */
    private const val MAX_COLOR_DISTANCE = 0.6f
}
