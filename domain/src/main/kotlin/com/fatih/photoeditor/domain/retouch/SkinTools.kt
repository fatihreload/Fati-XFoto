package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.retouch.RetouchMath.boxBlur
import com.fatih.photoeditor.domain.retouch.RetouchMath.lerp
import com.fatih.photoeditor.domain.retouch.RetouchMath.pack
import com.fatih.photoeditor.domain.retouch.RetouchMath.skinWeight
import com.fatih.photoeditor.domain.retouch.RetouchMath.smoothstep
import kotlin.math.max
import kotlin.math.roundToInt

/** Skin smoothing, wrinkle softening and the all-in-one face pass. */
internal object SkinTools {

    fun smoothRadius(scale: Float, strength: Float): Int =
        max(2, (scale * 0.0035f * (0.7f + 0.6f * strength)).roundToInt())

    fun wrinkleRadius(scale: Float): Int = max(2, (scale * 0.003f).roundToInt())

    fun smoothHalo(scale: Float, strength: Float): Int = 2 * smoothRadius(scale, strength) + 2

    fun wrinkleHalo(scale: Float): Int = wrinkleRadius(scale) + 2

    fun chromaRadius(faceSize: Float): Int = max(3, (faceSize * 0.03f).roundToInt())

    /**
     * Smooths skin: a guided filter (it blurs flat areas and leaves strong edges alone) that only
     * acts where the colour looks like skin. Most of the original is replaced at full strength, but
     * not all of it, so pores do not turn into plastic.
     */
    fun smooth(r: Region, gain: Float = 0.9f) {
        val n = r.width * r.height
        val weight = FloatArray(n)
        var any = false
        for (i in 0 until n) {
            val c = r.cover[i]
            if (c > 0f) {
                val w = c * skinWeight(r.pixels[i]) * gain * r.strength
                if (w > 0.001f) {
                    weight[i] = w
                    any = true
                }
            }
        }
        if (!any) return
        val eps = (0.01f + 0.08f * r.strength).let { it * it }
        val filter = RetouchMath.GuidedFilter(r.width, r.height, r.pixels, smoothRadius(r.scale, r.strength), eps)
        val channel = FloatArray(n)
        val q = FloatArray(n)
        // One channel at a time keeps the memory low: filter, then fold into the output.
        val result = IntArray(n)
        for (shift in intArrayOf(16, 8, 0)) {
            for (i in 0 until n) channel[i] = ((r.pixels[i] shr shift) and 0xFF) / 255f
            filter.filter(channel, q)
            for (i in 0 until n) {
                val w = weight[i]
                if (w > 0f) {
                    val orig = ((r.pixels[i] shr shift) and 0xFF).toFloat()
                    val v = RetouchMath.clamp255(lerp(orig, q[i] * 255f, w))
                    result[i] = result[i] or (v shl shift)
                } else {
                    result[i] = result[i] or (r.pixels[i] and (0xFF shl shift))
                }
            }
        }
        for (i in 0 until n) {
            if (weight[i] > 0f) r.out[i] = (r.pixels[i] and RetouchMath.ALPHA_MASK) or (result[i] and 0xFFFFFF)
        }
    }

    /**
     * Softens wrinkles: dark thin lines on skin are lifted towards the brightness around them.
     * Strong dark edges (brows, eyes, hair) are left alone, only fine detail is touched.
     */
    fun wrinkle(r: Region, gain: Float = 0.85f) {
        val n = r.width * r.height
        val luma = FloatArray(n)
        for (i in 0 until n) luma[i] = RetouchMath.luma(r.pixels[i])
        val blur = FloatArray(n)
        boxBlur(luma, blur, FloatArray(n), r.width, r.height, wrinkleRadius(r.scale))
        for (i in 0 until n) {
            val c = r.cover[i]
            if (c <= 0f) continue
            val dark = blur[i] - luma[i]
            if (dark <= 0f) continue
            val w = c * skinWeight(r.pixels[i]) * gain * r.strength
            if (w <= 0f) continue
            val lift = dark * (1f - smoothstep(28f, 56f, dark)) * w
            if (lift <= 0f) continue
            val p = r.pixels[i]
            r.out[i] = pack(p, RetouchMath.red(p) + lift, RetouchMath.green(p) + lift, RetouchMath.blue(p) + lift)
        }
    }

    /** Evens out blotchy skin colour: the colour (not the brightness) moves towards the local average. */
    fun evenTone(r: Region, faceSize: Float, gain: Float = 0.6f) {
        val n = r.width * r.height
        val cb = FloatArray(n)
        val cr = FloatArray(n)
        val y = FloatArray(n)
        for (i in 0 until n) {
            val p = r.pixels[i]
            val red = RetouchMath.red(p)
            val green = RetouchMath.green(p)
            val blue = RetouchMath.blue(p)
            y[i] = 0.299f * red + 0.587f * green + 0.114f * blue
            cb[i] = -0.168736f * red - 0.331264f * green + 0.5f * blue
            cr[i] = 0.5f * red - 0.418688f * green - 0.081312f * blue
        }
        val tmp = FloatArray(n)
        val cbBlur = FloatArray(n)
        val crBlur = FloatArray(n)
        val radius = chromaRadius(faceSize)
        boxBlur(cb, cbBlur, tmp, r.width, r.height, radius)
        boxBlur(cr, crBlur, tmp, r.width, r.height, radius)
        for (i in 0 until n) {
            val c = r.cover[i]
            if (c <= 0f) continue
            val w = c * skinWeight(r.pixels[i]) * gain * r.strength
            if (w <= 0f) continue
            val nb = lerp(cb[i], cbBlur[i], w)
            val nr = lerp(cr[i], crBlur[i], w)
            val p = r.pixels[i]
            r.out[i] = pack(
                p,
                y[i] + 1.402f * nr,
                y[i] - 0.344136f * nb - 0.714136f * nr,
                y[i] + 1.772f * nb,
            )
        }
    }

    /** The face pass: smooth, soften wrinkles a little, even out the tone. [faceSize] is the face width in pixels. */
    fun face(r: Region, faceSize: Float) {
        smooth(r, gain = 0.85f)
        r.commit()
        wrinkle(r, gain = 0.45f)
        r.commit()
        evenTone(r, faceSize)
    }

    fun faceHalo(scale: Float, strength: Float, faceSize: Float): Int =
        maxOf(smoothHalo(scale, strength), wrinkleHalo(scale), chromaRadius(faceSize) + 2)
}
