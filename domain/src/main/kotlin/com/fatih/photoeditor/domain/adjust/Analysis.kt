package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.geometry.PixelRect
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Low-resolution maps of the whole picture, for the effects whose "neighbourhood" is far bigger
 * than a band of rows can see: clarity (local contrast against a heavily blurred copy) and
 * dehaze (how hazy each area is). They are built from a coarse grid, so they cost almost nothing
 * and look the same whatever the resolution of the bitmap they are read back at.
 *
 * Positions are given in pixels of the bitmap the maps were built from.
 */
class Analysis internal constructor(
    private val region: PixelRect,
    private val gridWidth: Int,
    private val gridHeight: Int,
    private val baseLuma: FloatArray?,
    private val dark: FloatArray?,
    /** Colour of the haze (r, g, b, 0..1). */
    val airlight: FloatArray,
) {
    /** Brightness (0..1) of the blurred picture, after all colour edits, at pixel ([x], [y]). */
    fun base(x: Int, y: Int): Float = sample(checkNotNull(baseLuma) { "No clarity map" }, x, y)

    /** How hazy the picture is at pixel ([x], [y]): 0 clear .. 1 thick haze. */
    fun haze(x: Int, y: Int): Float = sample(checkNotNull(dark) { "No dehaze map" }, x, y)

    private fun sample(plane: FloatArray, x: Int, y: Int): Float {
        val fx = ((x + 0.5f - region.left) * gridWidth / region.width - 0.5f).coerceIn(0f, (gridWidth - 1).toFloat())
        val fy = ((y + 0.5f - region.top) * gridHeight / region.height - 0.5f).coerceIn(0f, (gridHeight - 1).toFloat())
        val x0 = fx.toInt()
        val y0 = fy.toInt()
        val x1 = min(x0 + 1, gridWidth - 1)
        val y1 = min(y0 + 1, gridHeight - 1)
        val tx = fx - x0
        val ty = fy - y0
        val top = plane[y0 * gridWidth + x0] * (1f - tx) + plane[y0 * gridWidth + x1] * tx
        val bottom = plane[y1 * gridWidth + x0] * (1f - tx) + plane[y1 * gridWidth + x1] * tx
        return top * (1f - ty) + bottom * ty
    }
}

internal object AnalysisBuilder {

    /** The grid's longer side, in cells. */
    const val GRID_EDGE = 192
    private const val CHUNK_ROWS = 32
    private const val CLARITY_SIGMA = 0.025f
    private const val PATCH = 2

    /**
     * @param color the colour pipeline, run on the blurred grid so the clarity map describes the
     *  picture as it looks after the colour edits
     * @param readRows copies [count] full rows starting at row [y] of the bitmap into the array
     */
    fun build(
        width: Int,
        region: PixelRect,
        needBase: Boolean,
        needDark: Boolean,
        color: PixelPipeline,
        readRows: (y: Int, count: Int, into: IntArray) -> Unit,
    ): Analysis {
        val rw = region.width
        val rh = region.height
        val scale = min(1f, GRID_EDGE.toFloat() / max(rw, rh))
        val gw = max(1, (rw * scale).roundToInt())
        val gh = max(1, (rh * scale).roundToInt())

        val sumR = FloatArray(gw * gh)
        val sumG = FloatArray(gw * gh)
        val sumB = FloatArray(gw * gh)
        val counts = IntArray(gw * gh)
        val cellOfColumn = IntArray(rw) { (it.toLong() * gw / rw).toInt() }
        val buffer = IntArray(width * CHUNK_ROWS)
        var y = region.top
        while (y < region.bottom) {
            val rows = min(CHUNK_ROWS, region.bottom - y)
            readRows(y, rows, buffer)
            for (row in 0 until rows) {
                val gy = ((y + row - region.top).toLong() * gh / rh).toInt()
                val base = row * width + region.left
                for (column in 0 until rw) {
                    val p = buffer[base + column]
                    val cell = gy * gw + cellOfColumn[column]
                    sumR[cell] += ((p shr 16) and 0xFF).toFloat()
                    sumG[cell] += ((p shr 8) and 0xFF).toFloat()
                    sumB[cell] += (p and 0xFF).toFloat()
                    counts[cell]++
                }
            }
            y += rows
        }
        val cells = gw * gh
        for (i in 0 until cells) {
            val n = max(1, counts[i]).toFloat()
            sumR[i] /= n
            sumG[i] /= n
            sumB[i] /= n
        }

        val baseLuma = if (needBase) clarityBase(sumR, sumG, sumB, gw, gh, color) else null
        var dark: FloatArray? = null
        var airlight = DEFAULT_AIRLIGHT
        if (needDark) {
            airlight = estimateAirlight(sumR, sumG, sumB)
            dark = darkChannel(sumR, sumG, sumB, gw, gh, airlight)
        }
        return Analysis(region, gw, gh, baseLuma, dark, airlight)
    }

    /** Blurs the grid, runs the colour edits on it, and keeps the brightness. */
    private fun clarityBase(r: FloatArray, g: FloatArray, b: FloatArray, gw: Int, gh: Int, color: PixelPipeline): FloatArray {
        val sigma = max(0.8f, CLARITY_SIGMA * max(gw, gh))
        val pixels = IntArray(gw * gh)
        val br = gaussian(r, gw, gh, sigma)
        val bg = gaussian(g, gw, gh, sigma)
        val bb = gaussian(b, gw, gh, sigma)
        for (i in pixels.indices) {
            pixels[i] = (0xFF shl 24) or (to8(br[i]) shl 16) or (to8(bg[i]) shl 8) or to8(bb[i])
        }
        color.process(pixels, 0, pixels.size)
        return FloatArray(pixels.size) {
            val p = pixels[it]
            (0.2126f * ((p shr 16) and 0xFF) + 0.7152f * ((p shr 8) and 0xFF) + 0.0722f * (p and 0xFF)) / 255f
        }
    }

    /** The colour of the haze: the brightest, haziest cells of the picture, kept bright. */
    private fun estimateAirlight(r: FloatArray, g: FloatArray, b: FloatArray): FloatArray {
        val minimum = FloatArray(r.size) { min(r[it], min(g[it], b[it])) }
        val sorted = minimum.sortedArray()
        val threshold = sorted[((sorted.size - 1) * 0.99f).toInt()]
        var sr = 0f
        var sg = 0f
        var sb = 0f
        var n = 0
        for (i in r.indices) {
            if (minimum[i] >= threshold) {
                sr += r[i]
                sg += g[i]
                sb += b[i]
                n++
            }
        }
        val count = max(1, n) * 255f
        return floatArrayOf(
            (sr / count).coerceIn(MIN_AIRLIGHT, 1f),
            (sg / count).coerceIn(MIN_AIRLIGHT, 1f),
            (sb / count).coerceIn(MIN_AIRLIGHT, 1f),
        )
    }

    /** Dark channel prior: in haze-free areas some colour channel is near zero in every patch. */
    private fun darkChannel(r: FloatArray, g: FloatArray, b: FloatArray, gw: Int, gh: Int, air: FloatArray): FloatArray {
        val raw = FloatArray(r.size) {
            min(r[it] / (255f * air[0]), min(g[it] / (255f * air[1]), b[it] / (255f * air[2]))).coerceIn(0f, 1f)
        }
        val patch = minFilter(raw, gw, gh, PATCH)
        return gaussian(patch, gw, gh, 1f)
    }

    private fun minFilter(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(src.size)
        for (y in 0 until h) for (x in 0 until w) {
            var m = Float.MAX_VALUE
            for (k in -radius..radius) m = min(m, src[y * w + (x + k).coerceIn(0, w - 1)])
            tmp[y * w + x] = m
        }
        val out = FloatArray(src.size)
        for (y in 0 until h) for (x in 0 until w) {
            var m = Float.MAX_VALUE
            for (k in -radius..radius) m = min(m, tmp[(y + k).coerceIn(0, h - 1) * w + x])
            out[y * w + x] = m
        }
        return out
    }

    private fun gaussian(src: FloatArray, w: Int, h: Int, sigma: Float): FloatArray {
        val radius = max(1, (sigma * 3f).roundToInt())
        val kernel = FloatArray(2 * radius + 1) { exp(-((it - radius) * (it - radius)) / (2f * sigma * sigma)) }
        val total = kernel.sum()
        for (i in kernel.indices) kernel[i] /= total
        val tmp = FloatArray(src.size)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0f
            for (k in -radius..radius) s += src[y * w + (x + k).coerceIn(0, w - 1)] * kernel[k + radius]
            tmp[y * w + x] = s
        }
        val out = FloatArray(src.size)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0f
            for (k in -radius..radius) s += tmp[(y + k).coerceIn(0, h - 1) * w + x] * kernel[k + radius]
            out[y * w + x] = s
        }
        return out
    }

    private fun to8(value: Float): Int = (value + 0.5f).toInt().coerceIn(0, 255)

    private const val MIN_AIRLIGHT = 0.55f
    val DEFAULT_AIRLIGHT = floatArrayOf(0.80f, 0.82f, 0.86f)
}
