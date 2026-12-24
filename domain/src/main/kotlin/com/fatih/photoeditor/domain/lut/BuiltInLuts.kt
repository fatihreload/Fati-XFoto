package com.fatih.photoeditor.domain.lut

import kotlin.math.max
import kotlin.math.min

/**
 * Looks that ship with the app. They are ordinary [Lut3D]s computed from a colour function,
 * so they go through exactly the same path as an imported `.cube` file.
 */
object BuiltInLuts {

    const val PREFIX = "builtin:"
    const val GRID = 17

    private class Look(val id: String, val apply: (Float, Float, Float, FloatArray) -> Unit)

    private val looks = listOf(
        Look("${PREFIX}cinematic", ::cinematic),
        Look("${PREFIX}warm-film", ::warmFilm),
        Look("${PREFIX}cool-matte", ::coolMatte),
        Look("${PREFIX}faded", ::faded),
        Look("${PREFIX}punchy", ::punchy),
        Look("${PREFIX}mono", ::mono),
        tuned("teal-orange", Tone(0.25f, 1.1f, 0.0f, floatArrayOf(1.0f, 1.0f, 1.0f), floatArrayOf(-0.09f, 0.02f, 0.1f), floatArrayOf(0.09f, 0.02f, -0.09f))),
        tuned("blockbuster", Tone(0.45f, 1.0f, 0.0f, floatArrayOf(1.0f, 1.0f, 1.0f), floatArrayOf(-0.06f, 0.0f, 0.07f), floatArrayOf(0.06f, 0.02f, -0.05f))),
        tuned("noir-blue", Tone(0.2f, 0.75f, 0.0f, floatArrayOf(0.9f, 0.97f, 1.1f), floatArrayOf(-0.03f, 0.0f, 0.06f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("golden", Tone(0.15f, 1.08f, 0.0f, floatArrayOf(1.09f, 1.01f, 0.86f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.05f, 0.03f, -0.04f))),
        tuned("matrix", Tone(0.3f, 0.8f, 0.0f, floatArrayOf(0.93f, 1.06f, 0.93f), floatArrayOf(-0.03f, 0.05f, -0.01f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("bleach", Tone(0.55f, 0.45f, 0.0f, floatArrayOf(1.0f, 1.0f, 1.0f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("portra", Tone(-0.1f, 0.92f, 0.03f, floatArrayOf(1.04f, 1.0f, 0.95f), floatArrayOf(0.05f, 0.04f, 0.03f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("gold200", Tone(0.18f, 1.12f, 0.02f, floatArrayOf(1.07f, 1.02f, 0.87f), floatArrayOf(0.02f, 0.01f, -0.02f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("superia", Tone(0.16f, 1.05f, 0.02f, floatArrayOf(0.97f, 1.03f, 0.99f), floatArrayOf(-0.02f, 0.04f, 0.03f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("chrome", Tone(0.35f, 1.18f, 0.0f, floatArrayOf(1.01f, 0.99f, 1.03f), floatArrayOf(-0.02f, -0.01f, 0.03f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("cine800", Tone(0.14f, 1.0f, 0.04f, floatArrayOf(0.93f, 0.99f, 1.09f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.08f, 0.0f, -0.04f))),
        tuned("vintage70", Tone(-0.08f, 0.78f, 0.08f, floatArrayOf(1.05f, 0.99f, 0.86f), floatArrayOf(0.04f, 0.01f, 0.02f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("vibrant", Tone(0.2f, 1.45f, 0.0f, floatArrayOf(1.0f, 1.0f, 1.0f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("pastel", Tone(-0.22f, 0.8f, 0.12f, floatArrayOf(1.0f, 1.0f, 1.0f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.03f, 0.01f, 0.04f))),
        tuned("sunset", Tone(0.18f, 1.15f, 0.0f, floatArrayOf(1.1f, 0.97f, 0.88f), floatArrayOf(0.03f, -0.02f, 0.05f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("ocean", Tone(0.15f, 1.18f, 0.0f, floatArrayOf(0.89f, 1.02f, 1.09f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("forest", Tone(0.2f, 1.1f, 0.0f, floatArrayOf(0.96f, 1.05f, 0.9f), floatArrayOf(-0.02f, 0.02f, -0.01f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("sakura", Tone(-0.08f, 1.05f, 0.05f, floatArrayOf(1.07f, 0.97f, 1.02f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.05f, -0.01f, 0.03f))),
        tuned("mono-contrast", Tone(0.65f, 0.0f, 0.0f, floatArrayOf(1.0f, 1.0f, 1.0f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("mono-soft", Tone(-0.2f, 0.0f, 0.1f, floatArrayOf(1.0f, 1.0f, 1.0f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("mono-red", Tone(0.3f, 0.0f, 0.0f, floatArrayOf(1.35f, 0.92f, 0.65f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("mono-green", Tone(0.15f, 0.0f, 0.0f, floatArrayOf(0.8f, 1.12f, 0.8f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 0.0f, 0.0f))),
        tuned("sepia", Tone(0.1f, 0.0f, 0.04f, floatArrayOf(1.0f, 1.0f, 1.0f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 0.0f, 0.0f), tint = floatArrayOf(0.12f, 0.03f, -0.11f))),
        tuned("selenium", Tone(0.28f, 0.0f, 0.0f, floatArrayOf(1.0f, 1.0f, 1.0f), floatArrayOf(0.0f, 0.0f, 0.0f), floatArrayOf(0.0f, 0.0f, 0.0f), tint = floatArrayOf(-0.02f, -0.04f, 0.07f))),
        // Phone-camera styles: our own approximations, not the makers' colour profiles.
        tuned("iphone-vivid", Tone(0.22f, 1.18f, 0f, floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 0f))),
        tuned("iphone-vivid-warm", Tone(0.18f, 1.14f, 0f, floatArrayOf(1.05f, 1.0f, 0.93f), floatArrayOf(0f, 0f, 0f), floatArrayOf(0.02f, 0.01f, -0.01f))),
        tuned("iphone-dramatic", Tone(0.45f, 0.88f, 0f, floatArrayOf(0.97f, 0.97f, 0.97f), floatArrayOf(-0.02f, -0.02f, -0.01f), floatArrayOf(0f, 0f, 0f))),
        tuned("iphone-silvertone", Tone(0.3f, 0.0f, 0.03f, floatArrayOf(1.04f, 1.04f, 1.04f), floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 0f))),
        tuned("gcam-hdr", Tone(0.2f, 1.1f, 0f, floatArrayOf(1f, 1f, 1f), floatArrayOf(0.08f, 0.08f, 0.08f), floatArrayOf(-0.05f, -0.05f, -0.05f))),
        tuned("gcam-natural", Tone(0.1f, 1.05f, 0f, floatArrayOf(0.99f, 1.0f, 1.02f), floatArrayOf(0.02f, 0.02f, 0.02f), floatArrayOf(-0.02f, -0.02f, -0.02f))),
        tuned("gcam-night", Tone(0.08f, 1.08f, 0.02f, floatArrayOf(1f, 1f, 1f), floatArrayOf(0.12f, 0.12f, 0.14f), floatArrayOf(-0.03f, -0.02f, -0.02f))),
        tuned("gcam-portrait", Tone(0.14f, 1.02f, 0f, floatArrayOf(1.03f, 1.0f, 0.97f), floatArrayOf(0.04f, 0.03f, 0.02f), floatArrayOf(-0.02f, -0.02f, -0.02f))),
        tuned("samsung-vivid", Tone(0.25f, 1.35f, 0f, floatArrayOf(1f, 1.01f, 1.03f), floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 0f))),
        tuned("samsung-warm", Tone(0.14f, 1.2f, 0f, floatArrayOf(1.07f, 1.01f, 0.91f), floatArrayOf(0.02f, 0.01f, 0f), floatArrayOf(0f, 0f, 0f))),
        tuned("samsung-bright", Tone(0.08f, 1.15f, 0.04f, floatArrayOf(1.02f, 1.02f, 1.02f), floatArrayOf(0.06f, 0.06f, 0.06f), floatArrayOf(0f, 0f, 0f))),
        tuned("samsung-cool", Tone(0.18f, 1.2f, 0f, floatArrayOf(0.94f, 1.0f, 1.07f), floatArrayOf(0f, 0f, 0.02f), floatArrayOf(0f, 0f, 0f))),
    )

    private class Tone(
        val contrast: Float,
        val saturation: Float,
        val lift: Float,
        val gain: FloatArray,
        val shadows: FloatArray,
        val highlights: FloatArray,
        /** Colour added after saturation, so black and white looks can be toned. */
        val tint: FloatArray = floatArrayOf(0f, 0f, 0f),
    )

    /** Gain, then shadow and highlight offsets weighted by brightness, contrast, saturation and black lift. */
    private fun tuned(name: String, p: Tone) = Look("$PREFIX$name") { r, g, b, out ->
        val y = luma(r, g, b)
        // Zero at pure black and white, so the offsets never clip the ends.
        val dark = 4f * y * (1f - y) * (1f - y)
        val light = 4f * y * y * (1f - y)
        val input = floatArrayOf(r, g, b)
        for (c in 0..2) {
            val v = clamp(input[c] * p.gain[c] + p.shadows[c] * dark + p.highlights[c] * light)
            out[c] = contrast(v, p.contrast)
        }
        saturate(out[0], out[1], out[2], p.saturation, out)
        val mid = luma(out[0], out[1], out[2])
        val toned = 4f * mid * (1f - mid)
        for (c in 0..2) out[c] = clamp(p.lift + (1f - p.lift) * (out[c] + p.tint[c] * toned))
    }

    val ids: List<String> = looks.map { it.id }

    fun isBuiltIn(id: String): Boolean = id.startsWith(PREFIX)

    /** The table for [id], or null if no such built-in look exists. */
    fun lut(id: String): Lut3D? = looks.firstOrNull { it.id == id }?.let { Lut3D.build(GRID, it.apply) }

    private fun luma(r: Float, g: Float, b: Float) = 0.2126f * r + 0.7152f * g + 0.0722f * b

    private fun clamp(v: Float) = min(1f, max(0f, v))

    /** S-shaped contrast around the middle; [amount] 0 leaves the value alone. */
    private fun contrast(v: Float, amount: Float): Float {
        val s = v * v * (3f - 2f * v)
        return v + (s - v) * amount
    }

    private fun saturate(r: Float, g: Float, b: Float, factor: Float, out: FloatArray) {
        val y = luma(r, g, b)
        out[0] = clamp(y + (r - y) * factor)
        out[1] = clamp(y + (g - y) * factor)
        out[2] = clamp(y + (b - y) * factor)
    }

    private fun cinematic(r: Float, g: Float, b: Float, out: FloatArray) {
        val y = luma(r, g, b)
        val shadow = 1f - y
        out[0] = clamp(contrast(r + 0.07f * y - 0.05f * shadow, 0.3f))
        out[1] = clamp(contrast(g + 0.01f * y + 0.01f * shadow, 0.3f))
        out[2] = clamp(contrast(b - 0.06f * y + 0.07f * shadow, 0.3f))
    }

    private fun warmFilm(r: Float, g: Float, b: Float, out: FloatArray) {
        val lift = 0.04f
        out[0] = clamp(lift + (1f - lift) * min(1f, r * 1.06f))
        out[1] = clamp(lift + (1f - lift) * g * 1.01f)
        out[2] = clamp(lift + (1f - lift) * b * 0.9f)
        for (c in 0..2) out[c] = contrast(out[c], 0.15f)
    }

    private fun coolMatte(r: Float, g: Float, b: Float, out: FloatArray) {
        val lift = 0.07f
        val fade = 0.92f
        out[0] = clamp(lift + fade * r * 0.95f)
        out[1] = clamp(lift + fade * g)
        out[2] = clamp(lift + fade * min(1f, b * 1.06f))
    }

    private fun faded(r: Float, g: Float, b: Float, out: FloatArray) {
        saturate(r, g, b, 0.65f, out)
        out[0] = clamp(0.05f + 0.93f * out[0] + 0.01f)
        out[1] = clamp(0.05f + 0.93f * out[1])
        out[2] = clamp(0.05f + 0.93f * out[2] - 0.01f)
    }

    private fun punchy(r: Float, g: Float, b: Float, out: FloatArray) {
        saturate(contrast(r, 0.35f), contrast(g, 0.35f), contrast(b, 0.35f), 1.3f, out)
    }

    private fun mono(r: Float, g: Float, b: Float, out: FloatArray) {
        val y = contrast(clamp(luma(r, g, b)), 0.25f)
        out[0] = y
        out[1] = y
        out[2] = y
    }
}
