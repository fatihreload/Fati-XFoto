package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.model.Adjustments
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * The brightness part of the adjustments as one curve on luma (0..1, sRGB encoded).
 *
 * Every stage is non-decreasing on its own (for each stage, strength times its steepest
 * slope stays below 1), and a chain of non-decreasing stages is non-decreasing. So the
 * curve never inverts tones and the sliders cannot produce halos or solarised looks,
 * whatever the combination.
 */
internal object ToneCurve {

    const val TABLE_SIZE = 1024
    private const val GAMMA = 2.2f
    private const val LEVEL_SHIFT = 0.25f
    private const val BAND_STRENGTH = 0.2f
    private const val BRIGHTNESS_STRENGTH = 0.3f
    private const val CONTRAST_SOFTENING = 0.8f
    private val PI_F = PI.toFloat()

    fun isActive(a: Adjustments): Boolean =
        a.exposure != 0 || a.brightness != 0 || a.contrast != 0 || a.highlights != 0 ||
            a.shadows != 0 || a.whites != 0 || a.blacks != 0

    fun apply(luma: Float, a: Adjustments): Float {
        var y = luma.coerceIn(0f, 1f)

        if (a.exposure != 0) {
            // Exposure is a change of light, so it is applied on linear values.
            val gain = 2f.pow(a.exposure / 100f * Adjustments.EXPOSURE_RANGE_EV)
            y = (y.pow(GAMMA) * gain).coerceAtMost(1f).pow(1f / GAMMA)
        }

        if (a.blacks != 0 || a.whites != 0) {
            // Moving the black and white points, like the Levels tool.
            val black = -LEVEL_SHIFT * a.blacks / 100f
            val white = 1f - LEVEL_SHIFT * a.whites / 100f
            y = ((y - black) / (white - black)).coerceIn(0f, 1f)
        }

        // One after the other, never summed: two overlapping bumps added together can
        // push the slope below zero (tones swap places), a chain of rising steps cannot.
        if (a.shadows != 0) {
            y = (y + BAND_STRENGTH * (a.shadows / 100f) * bell(y, 0f, 0.75f)).coerceIn(0f, 1f)
        }
        if (a.highlights != 0) {
            y = (y + BAND_STRENGTH * (a.highlights / 100f) * bell(y, 0.25f, 1f)).coerceIn(0f, 1f)
        }

        if (a.brightness != 0) {
            // Strongest in the midtones, so black and white stay where they are.
            y = (y + BRIGHTNESS_STRENGTH * (a.brightness / 100f) * sin(PI_F * y)).coerceIn(0f, 1f)
        }

        if (a.contrast != 0) {
            val c = a.contrast / 100f
            y = if (c > 0f) {
                val s = y * y * y * (y * (y * 6f - 15f) + 10f)
                y + c * (s - y)
            } else {
                0.5f + (y - 0.5f) * (1f + CONTRAST_SOFTENING * c)
            }
            y = y.coerceIn(0f, 1f)
        }
        return y
    }

    /** curve(y) - y at [TABLE_SIZE] + 1 evenly spaced points, for fast lookup. */
    fun deltaTable(a: Adjustments): FloatArray = FloatArray(TABLE_SIZE + 1) { i ->
        val y = i.toFloat() / TABLE_SIZE
        apply(y, a) - y
    }

    /** A smooth bump that is 0 at both ends of [from]..[to] and 1 in the middle. */
    private fun bell(y: Float, from: Float, to: Float): Float {
        if (y <= from || y >= to) return 0f
        val s = sin(PI_F * (y - from) / (to - from))
        return s * s
    }
}
