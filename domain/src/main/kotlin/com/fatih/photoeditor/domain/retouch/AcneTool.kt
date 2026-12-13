package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.retouch.RetouchMath.boxBlur
import com.fatih.photoeditor.domain.retouch.RetouchMath.lerp
import com.fatih.photoeditor.domain.retouch.RetouchMath.smoothstep
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Acne removal: finds small red spots under the brush by themselves and paints them over with the
 * skin around them. A spot is a patch that is redder than its surroundings and small; a big red
 * area (a flushed cheek, lips) is not a spot, so it is left alone.
 */
internal object AcneTool {

    fun meanRadius(scale: Float): Int = max(5, (scale * 0.02f).roundToInt())
    fun fillRadius(scale: Float): Int = max(4, (scale * 0.012f).roundToInt())
    fun dilation(scale: Float): Int = max(1, (scale * 0.0025f).roundToInt())
    fun maxArea(scale: Float): Int = max(12, (PI * (0.010 * scale) * (0.010 * scale)).toInt())
    fun halo(scale: Float): Int = meanRadius(scale) + fillRadius(scale) + dilation(scale) + 3

    /** Skin that may be inflamed: the same blue chroma as skin but red is allowed to run higher. */
    private fun spotSkin(p: Int): Float {
        val r = RetouchMath.red(p)
        val g = RetouchMath.green(p)
        val b = RetouchMath.blue(p)
        val y = 0.299f * r + 0.587f * g + 0.114f * b
        val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
        val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
        val wCb = smoothstep(72f, 77f, cb) * (1f - smoothstep(127f, 132f, cb))
        val wCr = smoothstep(129f, 134f, cr) * (1f - smoothstep(186f, 192f, cr))
        return wCb * wCr * smoothstep(20f, 40f, y)
    }

    fun apply(r: Region) {
        val w = r.width
        val h = r.height
        val n = w * h
        val redness = FloatArray(n)
        for (i in 0 until n) {
            val p = r.pixels[i]
            redness[i] = (RetouchMath.red(p) - RetouchMath.green(p)) / 255f
        }
        val mean = FloatArray(n)
        val tmp = FloatArray(n)
        boxBlur(redness, mean, tmp, w, h, meanRadius(r.scale))
        val threshold = 0.09f - 0.05f * r.strength

        // 1 = looks like a spot, 2 = already visited.
        val state = ByteArray(n)
        var anyCandidate = false
        for (i in 0 until n) {
            if (r.cover[i] > 0.25f && redness[i] - mean[i] > threshold && spotSkin(r.pixels[i]) > 0.4f) {
                state[i] = 1
                anyCandidate = true
            }
        }
        if (!anyCandidate) return

        // Connected spots; the ones that are small enough are kept.
        val fix = ByteArray(n)
        val queue = IntArray(n)
        val limit = maxArea(r.scale)
        var any = false
        for (start in 0 until n) {
            if (state[start].toInt() != 1) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            state[start] = 2
            while (head < tail) {
                val i = queue[head++]
                val x = i % w
                val y = i / w
                if (x > 0 && state[i - 1].toInt() == 1) { state[i - 1] = 2; queue[tail++] = i - 1 }
                if (x < w - 1 && state[i + 1].toInt() == 1) { state[i + 1] = 2; queue[tail++] = i + 1 }
                if (y > 0 && state[i - w].toInt() == 1) { state[i - w] = 2; queue[tail++] = i - w }
                if (y < h - 1 && state[i + w].toInt() == 1) { state[i + w] = 2; queue[tail++] = i + w }
            }
            if (tail <= limit) {
                for (k in 0 until tail) fix[queue[k]] = 1
                any = true
            }
        }
        if (!any) return

        // Grow the spots a little so their pink rim goes too.
        val grown = dilate(fix, w, h, dilation(r.scale))

        // The paint: the average of the skin around, leaving out the spots themselves.
        val known = FloatArray(n)
        val soft = FloatArray(n)
        for (i in 0 until n) {
            known[i] = if (grown[i].toInt() == 0) 1f else 0f
            soft[i] = 1f - known[i]
        }
        val radius = fillRadius(r.scale)
        val den = FloatArray(n)
        boxBlur(known, den, tmp, w, h, radius)
        boxBlur(soft, soft, tmp, w, h, 1) // feathered copy of the spot mask
        val channel = FloatArray(n)
        val filled = FloatArray(n)
        val amount = 0.4f + 0.6f * r.strength
        for (shift in intArrayOf(16, 8, 0)) {
            for (i in 0 until n) channel[i] = (((r.pixels[i] shr shift) and 0xFF)) * known[i]
            boxBlur(channel, filled, tmp, w, h, radius)
            for (i in 0 until n) {
                val m = soft[i] * r.cover[i]
                if (m <= 0f || den[i] < 0.02f) continue
                val orig = ((r.pixels[i] shr shift) and 0xFF).toFloat()
                val paint = filled[i] / den[i]
                val v = RetouchMath.clamp255(lerp(orig, paint, m.coerceAtMost(1f) * amount))
                r.out[i] = (r.out[i] and (0xFF shl shift).inv()) or (v shl shift)
            }
        }
    }

    /** Grows every 1 by [radius] pixels (a square), separably. */
    private fun dilate(mask: ByteArray, w: Int, h: Int, radius: Int): ByteArray {
        val horizontal = ByteArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            var lastOne = -1_000_000
            // distance to the nearest 1 on the left
            val left = IntArray(w)
            for (x in 0 until w) {
                if (mask[row + x].toInt() != 0) lastOne = x
                left[x] = x - lastOne
            }
            var nextOne = 1_000_000
            for (x in w - 1 downTo 0) {
                if (mask[row + x].toInt() != 0) nextOne = x
                if (left[x] <= radius || nextOne - x <= radius) horizontal[row + x] = 1
            }
        }
        val result = ByteArray(w * h)
        for (x in 0 until w) {
            var lastOne = -1_000_000
            val up = IntArray(h)
            for (y in 0 until h) {
                if (horizontal[y * w + x].toInt() != 0) lastOne = y
                up[y] = y - lastOne
            }
            var nextOne = 1_000_000
            for (y in h - 1 downTo 0) {
                if (horizontal[y * w + x].toInt() != 0) nextOne = y
                if (up[y] <= radius || nextOne - y <= radius) result[y * w + x] = 1
            }
        }
        return result
    }
}
