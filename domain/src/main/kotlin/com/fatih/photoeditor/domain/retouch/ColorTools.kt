package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.retouch.RetouchMath.lerp
import com.fatih.photoeditor.domain.retouch.RetouchMath.pack
import com.fatih.photoeditor.domain.retouch.RetouchMath.skinWeight
import com.fatih.photoeditor.domain.retouch.RetouchMath.smoothstep

/** Skin tone, hair and fill-light: colour work under the brush that leaves everything else alone. */
internal object ColorTools {

    /**
     * Evens out the skin colour and gives it a slightly lighter, warmer, healthier tone. Only pixels
     * that look like skin change. [faceSize] is the brush width in pixels.
     */
    fun skinTone(r: Region, faceSize: Float) {
        SkinTools.evenTone(r, faceSize, gain = 0.7f)
        r.commit()
        for (i in r.pixels.indices) {
            val cover = r.cover[i]
            if (cover <= 0f) continue
            val p = r.pixels[i]
            val amount = cover * r.strength * skinWeight(p)
            if (amount <= 0f) continue
            val y = RetouchMath.luma(p)
            val shade = 1f - smoothstep(200f, 250f, y)
            val lift = 16f * amount * shade
            r.out[i] = pack(
                p,
                RetouchMath.red(p) + lift + 7f * amount,
                RetouchMath.green(p) + lift + 1f * amount,
                RetouchMath.blue(p) + lift - 5f * amount,
            )
        }
    }

    /**
     * Tames frizz and makes hair look fuller: hair (anything that is not skin) is smoothed along its
     * strands' brightness, gets a little more colour and a slightly deeper contrast.
     */
    fun hair(r: Region) {
        val n = r.width * r.height
        val weight = FloatArray(n)
        var any = false
        for (i in 0 until n) {
            val c = r.cover[i]
            if (c > 0f) {
                val w = c * (1f - skinWeight(r.pixels[i])) * 0.75f * r.strength
                if (w > 0.001f) {
                    weight[i] = w
                    any = true
                }
            }
        }
        if (!any) return
        val eps = (0.004f + 0.03f * r.strength).let { it * it }
        val filter = RetouchMath.GuidedFilter(
            r.width, r.height, r.pixels, SkinTools.smoothRadius(r.scale, r.strength), eps,
        )
        val channel = FloatArray(n)
        val q = FloatArray(n)
        val smoothed = IntArray(n)
        for (shift in intArrayOf(16, 8, 0)) {
            for (i in 0 until n) channel[i] = ((r.pixels[i] shr shift) and 0xFF) / 255f
            filter.filter(channel, q)
            for (i in 0 until n) smoothed[i] = smoothed[i] or (RetouchMath.clamp255(q[i] * 255f) shl shift)
        }
        for (i in 0 until n) {
            val w = weight[i]
            if (w <= 0f) continue
            val p = r.pixels[i]
            var red = lerp(RetouchMath.red(p).toFloat(), RetouchMath.red(smoothed[i]).toFloat(), w)
            var green = lerp(RetouchMath.green(p).toFloat(), RetouchMath.green(smoothed[i]).toFloat(), w)
            var blue = lerp(RetouchMath.blue(p).toFloat(), RetouchMath.blue(smoothed[i]).toFloat(), w)
            val grey = 0.299f * red + 0.587f * green + 0.114f * blue
            val boost = 1f + 0.3f * w
            red = grey + (red - grey) * boost
            green = grey + (green - grey) * boost
            blue = grey + (blue - grey) * boost
            // A gentle S-curve around the middle grey: richer darks, brighter shine.
            val k = 1f + 0.18f * w
            red = 128f + (red - 128f) * k
            green = 128f + (green - 128f) * k
            blue = 128f + (blue - 128f) * k
            r.out[i] = pack(p, red, green, blue)
        }
    }

    /** Fill light: lifts shadows and dark midtones under the brush, keeping bright areas as they are. */
    fun brighten(r: Region) {
        for (i in r.pixels.indices) {
            val cover = r.cover[i]
            if (cover <= 0f) continue
            val p = r.pixels[i]
            val y = RetouchMath.luma(p)
            val dark = 1f - smoothstep(40f, 210f, y)
            val amount = cover * r.strength * 0.65f * dark
            if (amount <= 0f) continue
            val factor = 1f + amount
            val add = 28f * amount
            r.out[i] = pack(
                p,
                RetouchMath.red(p) * factor + add,
                RetouchMath.green(p) * factor + add,
                RetouchMath.blue(p) * factor + add,
            )
        }
    }
}
