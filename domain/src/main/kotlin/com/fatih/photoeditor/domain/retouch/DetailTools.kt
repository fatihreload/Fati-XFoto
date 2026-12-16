package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.retouch.RetouchMath.boxBlur
import com.fatih.photoeditor.domain.retouch.RetouchMath.pack
import com.fatih.photoeditor.domain.retouch.RetouchMath.skinWeight
import com.fatih.photoeditor.domain.retouch.RetouchMath.smoothstep
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Teeth whitening and eye enhancement: colour work that only acts on the right colours under the brush. */
internal object DetailTools {

    fun eyeRadius(scale: Float): Int = max(1, (scale * 0.0022f).roundToInt())

    fun eyeHalo(scale: Float): Int = eyeRadius(scale) + 2

    /** Hue in degrees, saturation and value (0..1) of an RGB colour. */
    private fun hsv(r: Int, g: Int, b: Int, into: FloatArray) {
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = (mx - mn).toFloat()
        var h = 0f
        if (d > 0f) {
            h = when (mx) {
                r -> 60f * (((g - b) / d + 6f) % 6f)
                g -> 60f * ((b - r) / d + 2f)
                else -> 60f * ((r - g) / d + 4f)
            }
        }
        into[0] = h
        into[1] = if (mx == 0) 0f else d / mx
        into[2] = mx / 255f
    }

    /**
     * Whitens teeth. Only bright, yellowish pixels (and very light neutral ones) change: skin is more
     * orange, lips and gums are red, so they stay as they are.
     */
    fun teeth(r: Region) {
        val n = r.width * r.height
        val c = FloatArray(3)
        for (i in 0 until n) {
            val cover = r.cover[i]
            if (cover <= 0f) continue
            val p = r.pixels[i]
            val red = RetouchMath.red(p)
            val green = RetouchMath.green(p)
            val blue = RetouchMath.blue(p)
            hsv(red, green, blue, c)
            val h = c[0]
            val s = c[1]
            val v = c[2]
            val hue = smoothstep(26f, 40f, h) * (1f - smoothstep(68f, 84f, h))
            val yellow = hue * smoothstep(0.05f, 0.12f, s) * (1f - smoothstep(0.6f, 0.8f, s)) * smoothstep(0.35f, 0.55f, v)
            val white = (1f - smoothstep(0.08f, 0.16f, s)) * smoothstep(0.6f, 0.75f, v) * 0.6f
            val gate = max(yellow, white) * cover * r.strength
            if (gate <= 0f) continue
            val grey = RetouchMath.luma(p)
            val k = 0.75f * gate
            var nr = red + (grey - red) * k
            var ng = green + (grey - green) * k
            var nb = blue + (grey - blue) * k
            val lift = 0.22f * gate
            nr += (255f - nr) * lift
            ng += (255f - ng) * lift
            nb += (255f - nb) * lift
            r.out[i] = pack(p, nr, ng, nb)
        }
    }

    /**
     * Makes eyes pop: more detail in the iris, slightly livelier colour, whiter whites and a small
     * lift in the mid-tones. Skin around the eye only gets the detail, not the colour.
     */
    fun eyes(r: Region) {
        val n = r.width * r.height
        val luma = FloatArray(n)
        for (i in 0 until n) luma[i] = RetouchMath.luma(r.pixels[i])
        val blur = FloatArray(n)
        boxBlur(luma, blur, FloatArray(n), r.width, r.height, eyeRadius(r.scale))
        val c = FloatArray(3)
        for (i in 0 until n) {
            val cover = r.cover[i]
            if (cover <= 0f) continue
            val p = r.pixels[i]
            val red = RetouchMath.red(p)
            val green = RetouchMath.green(p)
            val blue = RetouchMath.blue(p)
            hsv(red, green, blue, c)
            val s = c[1]
            val v = c[2]
            val amount = cover * r.strength
            val skin = skinWeight(p)
            val l = luma[i]

            var nr = red.toFloat()
            var ng = green.toFloat()
            var nb = blue.toFloat()

            // Detail: push the pixel away from the local average.
            val detail = (l - blur[i]) * 1.1f * amount
            nr += detail; ng += detail; nb += detail

            // A small lift in the mid-tones; black pupils and bright highlights stay where they are.
            val lift = 12f * sin(PI.toFloat() * (l / 255f)) * amount
            nr += lift; ng += lift; nb += lift

            // Livelier colour for the iris: coloured, not skin, not white.
            val iris = (1f - skin) * smoothstep(0.12f, 0.30f, s) * smoothstep(0.08f, 0.2f, v)
            val boost = 1f + 0.5f * amount * iris
            val grey = RetouchMath.luma(pack(p, nr, ng, nb))
            nr = grey + (nr - grey) * boost
            ng = grey + (ng - grey) * boost
            nb = grey + (nb - grey) * boost

            // Whiter whites: bright and nearly neutral moves towards a clean white.
            val sclera = smoothstep(0.55f, 0.7f, v) * (1f - smoothstep(0.1f, 0.3f, s)) * (1f - skin)
            val w = 0.5f * amount * sclera
            val g2 = (nr + ng + nb) / 3f
            nr += (g2 + (255f - g2) * 0.4f - nr) * w
            ng += (g2 + (255f - g2) * 0.4f - ng) * w
            nb += (g2 + (255f - g2) * 0.4f - nb) * w

            r.out[i] = pack(p, nr, ng, nb)
        }
    }

    /** Gently lifts midtones under the brush while protecting highlights and deep shadows. */
    fun dodge(r: Region) {
        for (i in r.pixels.indices) {
            val cover = r.cover[i]
            if (cover <= 0f) continue
            val p = r.pixels[i]
            val y = RetouchMath.luma(p)
            val midtone = smoothstep(12f, 55f, y) * (1f - smoothstep(205f, 248f, y))
            val amount = cover * r.strength * 0.42f * midtone
            if (amount <= 0f) continue
            val lift = (255f - y) * amount
            r.out[i] = pack(p, RetouchMath.red(p) + lift, RetouchMath.green(p) + lift, RetouchMath.blue(p) + lift)
        }
    }

    /** Darkens midtones locally without crushing the deepest shadows. */
    fun burn(r: Region) {
        for (i in r.pixels.indices) {
            val cover = r.cover[i]
            if (cover <= 0f) continue
            val p = r.pixels[i]
            val y = RetouchMath.luma(p)
            val midtone = smoothstep(18f, 65f, y) * (1f - smoothstep(210f, 250f, y))
            val amount = cover * r.strength * 0.38f * midtone
            if (amount <= 0f) continue
            val factor = 1f - amount
            r.out[i] = pack(p, RetouchMath.red(p) * factor, RetouchMath.green(p) * factor, RetouchMath.blue(p) * factor)
        }
    }

    /** Adds a restrained rose tint only to red/magenta pixels, helping keep surrounding skin natural. */
    fun lipTint(r: Region) {
        for (i in r.pixels.indices) {
            val cover = r.cover[i]
            if (cover <= 0f) continue
            val p = r.pixels[i]
            val red = RetouchMath.red(p).toFloat()
            val green = RetouchMath.green(p).toFloat()
            val blue = RetouchMath.blue(p).toFloat()
            val redGate = smoothstep(1.08f, 1.28f, red / max(1f, green))
            val blueGate = 1f - smoothstep(0.88f, 1.08f, blue / max(1f, red))
            val chroma = smoothstep(18f, 42f, red - green)
            val amount = cover * r.strength * 0.22f * redGate * blueGate * chroma
            if (amount <= 0f) continue
            r.out[i] = pack(p, red + 22f * amount, green - 5f * amount, blue + 10f * amount)
        }
    }

    /** Adds a soft warm blush; the skin-colour gate avoids painting strongly coloured objects. */
    fun blush(r: Region) {
        for (i in r.pixels.indices) {
            val cover = r.cover[i]
            if (cover <= 0f) continue
            val p = r.pixels[i]
            val skin = skinWeight(p)
            val y = RetouchMath.luma(p)
            val midtone = smoothstep(28f, 65f, y) * (1f - smoothstep(220f, 250f, y))
            val amount = cover * r.strength * 0.24f * skin * midtone
            if (amount <= 0f) continue
            r.out[i] = pack(p, RetouchMath.red(p) + 24f * amount, RetouchMath.green(p) - 3f * amount, RetouchMath.blue(p) + 5f * amount)
        }
    }

}
