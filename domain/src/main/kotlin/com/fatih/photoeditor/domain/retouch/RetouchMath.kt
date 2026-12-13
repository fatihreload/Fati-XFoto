package com.fatih.photoeditor.domain.retouch

import kotlin.math.max
import kotlin.math.min

/** Small numeric helpers shared by the retouching tools. */
internal object RetouchMath {

    const val ALPHA_MASK: Int = 0xFF000000.toInt()

    fun clamp255(v: Float): Int = if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x < edge0) 0f else 1f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun red(p: Int): Int = (p shr 16) and 0xFF
    fun green(p: Int): Int = (p shr 8) and 0xFF
    fun blue(p: Int): Int = p and 0xFF

    /** Rec. 601 luma, 0..255. */
    fun luma(p: Int): Float = 0.299f * red(p) + 0.587f * green(p) + 0.114f * blue(p)

    /** Keeps the alpha of [original] and takes the colour from the three values. */
    fun pack(original: Int, r: Float, g: Float, b: Float): Int =
        (original and ALPHA_MASK) or (clamp255(r) shl 16) or (clamp255(g) shl 8) or clamp255(b)

    /**
     * How much a colour looks like skin, 0..1, judged by its blue and red chroma only, so it holds
     * for light and dark skin alike. Neutral greys, blues, greens and strong reds (lips) get 0.
     */
    fun skinWeight(p: Int): Float {
        val r = red(p)
        val g = green(p)
        val b = blue(p)
        val y = 0.299f * r + 0.587f * g + 0.114f * b
        val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
        val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
        val wCb = smoothstep(72f, 77f, cb) * (1f - smoothstep(127f, 132f, cb))
        if (wCb <= 0f) return 0f
        val wCr = smoothstep(129f, 134f, cr) * (1f - smoothstep(171f, 176f, cr))
        if (wCr <= 0f) return 0f
        return wCb * wCr * smoothstep(20f, 40f, y)
    }

    /**
     * Mean over a (2r+1) square window, shrunk at the edges. [tmp] is scratch of the same size.
     * Works in place when [src] and [dst] are the same array.
     */
    fun boxBlur(src: FloatArray, dst: FloatArray, tmp: FloatArray, w: Int, h: Int, r: Int) {
        if (r <= 0) {
            if (src !== dst) System.arraycopy(src, 0, dst, 0, w * h)
            return
        }
        // Horizontal.
        for (y in 0 until h) {
            val row = y * w
            var sum = 0.0
            val first = min(r, w - 1)
            for (i in 0..first) sum += src[row + i]
            for (x in 0 until w) {
                val lo = max(0, x - r)
                val hi = min(w - 1, x + r)
                tmp[row + x] = (sum / (hi - lo + 1)).toFloat()
                val add = x + 1 + r
                if (add < w) sum += src[row + add]
                val drop = x - r
                if (drop >= 0) sum -= src[row + drop]
            }
        }
        // Vertical, a whole row at a time so memory is read in order.
        val column = DoubleArray(w)
        val first = min(r, h - 1)
        for (i in 0..first) {
            val row = i * w
            for (x in 0 until w) column[x] += tmp[row + x]
        }
        for (y in 0 until h) {
            val lo = max(0, y - r)
            val hi = min(h - 1, y + r)
            val inv = 1.0 / (hi - lo + 1)
            val row = y * w
            for (x in 0 until w) dst[row + x] = (column[x] * inv).toFloat()
            val add = y + 1 + r
            if (add < h) {
                val a = add * w
                for (x in 0 until w) column[x] += tmp[a + x]
            }
            val drop = y - r
            if (drop >= 0) {
                val d = drop * w
                for (x in 0 until w) column[x] -= tmp[d + x]
            }
        }
    }

    /** Smooths the image [pixels] channel by channel while keeping the edges of its luma, 0..255 in and out. */
    class GuidedFilter(private val w: Int, private val h: Int, pixels: IntArray, private val radius: Int, eps: Float) {
        private val n = w * h
        private val guide = FloatArray(n)
        private val meanGuide = FloatArray(n)
        private val varGuide = FloatArray(n)
        private val p = FloatArray(n)
        private val meanP = FloatArray(n)
        private val cov = FloatArray(n)
        private val tmp = FloatArray(n)
        private val epsilon = eps

        init {
            for (i in 0 until n) guide[i] = luma(pixels[i]) / 255f
            boxBlur(guide, meanGuide, tmp, w, h, radius)
            for (i in 0 until n) p[i] = guide[i] * guide[i]
            boxBlur(p, varGuide, tmp, w, h, radius)
            for (i in 0 until n) varGuide[i] = max(0f, varGuide[i] - meanGuide[i] * meanGuide[i])
        }

        /** Filters one channel, given as 0..1 values in [channel]; the result 0..1 goes to [into]. */
        fun filter(channel: FloatArray, into: FloatArray) {
            boxBlur(channel, meanP, tmp, w, h, radius)
            for (i in 0 until n) p[i] = guide[i] * channel[i]
            boxBlur(p, cov, tmp, w, h, radius)
            // a goes to [p], b to [cov]
            for (i in 0 until n) {
                val c = cov[i] - meanGuide[i] * meanP[i]
                val a = c / (varGuide[i] + epsilon)
                p[i] = a
                cov[i] = meanP[i] - a * meanGuide[i]
            }
            boxBlur(p, meanP, tmp, w, h, radius)
            boxBlur(cov, into, tmp, w, h, radius)
            for (i in 0 until n) into[i] = (meanP[i] * guide[i] + into[i]).coerceIn(0f, 1f)
        }
    }
}
