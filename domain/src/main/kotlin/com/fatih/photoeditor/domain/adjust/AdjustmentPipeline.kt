package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.model.Adjustments
import kotlin.math.max
import kotlin.math.min

/**
 * Applies [Adjustments] to ARGB pixels (as in android.graphics.Bitmap.getPixels).
 * Pure Kotlin, so the exact same code and numbers serve the live preview, the export
 * and the unit tests.
 *
 * Order per pixel: white balance -> tone (luma curve) -> saturation and vibrance.
 * Alpha is never touched. Build one pipeline per slider state and reuse it for every
 * row: construction does the expensive work (tables), [process] is just arithmetic.
 */
class AdjustmentPipeline(adjustments: Adjustments) {

    val isIdentity: Boolean = adjustments.isNone

    private val toneActive = ToneCurve.isActive(adjustments)
    private val delta: FloatArray = if (toneActive) ToneCurve.deltaTable(adjustments) else NO_TABLE

    private val balanceActive = adjustments.temperature != 0 || adjustments.tint != 0
    private val gainR: Float
    private val gainG: Float
    private val gainB: Float

    private val colorActive = adjustments.saturation != 0 || adjustments.vibrance != 0
    private val saturationFactor = 1f + adjustments.saturation / 100f
    private val vibrance = adjustments.vibrance / 100f

    init {
        // Warm = more red and less blue; magenta tint = less green. The gains are scaled
        // so that a neutral grey keeps its brightness, otherwise the picture would
        // get lighter or darker as the slider moves.
        val t = adjustments.temperature / 100f
        val m = adjustments.tint / 100f
        var r = (1f + TEMPERATURE_STRENGTH * t) * (1f + TINT_SIDE_STRENGTH * m)
        var g = 1f - TINT_GREEN_STRENGTH * m
        var b = (1f - TEMPERATURE_STRENGTH * t) * (1f + TINT_SIDE_STRENGTH * m)
        val norm = LUMA_R * r + LUMA_G * g + LUMA_B * b
        r /= norm
        g /= norm
        b /= norm
        gainR = r
        gainG = g
        gainB = b
    }

    /** Processes [count] pixels starting at [offset], in place. */
    fun process(pixels: IntArray, offset: Int = 0, count: Int = pixels.size - offset) {
        if (isIdentity) return
        val end = offset + count
        var i = offset
        while (i < end) {
            val p = pixels[i]
            var r = ((p shr 16) and 0xFF) * INV_255
            var g = ((p shr 8) and 0xFF) * INV_255
            var b = (p and 0xFF) * INV_255

            if (balanceActive) {
                r = min(r * gainR, 1f)
                g = min(g * gainG, 1f)
                b = min(b * gainB, 1f)
            }

            if (toneActive) {
                val y = LUMA_R * r + LUMA_G * g + LUMA_B * b
                val d = deltaAt(y)
                if (d >= 0f) {
                    // Lifting adds light to every channel, so pure black can rise to grey.
                    r += d
                    g += d
                    b += d
                } else if (y > 0f) {
                    // Darkening scales the channels, which keeps hue and saturation.
                    val gain = (y + d) / y
                    r *= gain
                    g *= gain
                    b *= gain
                }
                r = r.coerceIn(0f, 1f)
                g = g.coerceIn(0f, 1f)
                b = b.coerceIn(0f, 1f)
            }

            if (colorActive) {
                val y = LUMA_R * r + LUMA_G * g + LUMA_B * b
                var factor = saturationFactor
                if (vibrance != 0f) {
                    val top = max(r, max(g, b))
                    val bottom = min(r, min(g, b))
                    val chroma = if (top > 0f) (top - bottom) / top else 0f
                    // Muted colours move most, strong colours are protected.
                    factor *= 1f + vibrance * (1f - chroma)
                }
                r = (y + (r - y) * factor).coerceIn(0f, 1f)
                g = (y + (g - y) * factor).coerceIn(0f, 1f)
                b = (y + (b - y) * factor).coerceIn(0f, 1f)
            }

            pixels[i] = (p and ALPHA_MASK) or (to8(r) shl 16) or (to8(g) shl 8) or to8(b)
            i++
        }
    }

    private fun deltaAt(luma: Float): Float {
        val position = luma.coerceIn(0f, 1f) * ToneCurve.TABLE_SIZE
        val index = min(position.toInt(), ToneCurve.TABLE_SIZE - 1)
        val fraction = position - index
        val low = delta[index]
        return low + (delta[index + 1] - low) * fraction
    }

    private fun to8(value: Float): Int = (value * 255f + 0.5f).toInt().coerceIn(0, 255)

    private companion object {
        const val INV_255 = 1f / 255f
        const val ALPHA_MASK = 0xFF shl 24
        const val LUMA_R = 0.2126f
        const val LUMA_G = 0.7152f
        const val LUMA_B = 0.0722f
        const val TEMPERATURE_STRENGTH = 0.25f
        const val TINT_GREEN_STRENGTH = 0.2f
        const val TINT_SIDE_STRENGTH = 0.1f
        val NO_TABLE = FloatArray(0)
    }
}
