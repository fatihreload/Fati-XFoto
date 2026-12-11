package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.lut.Lut3D
import com.fatih.photoeditor.domain.model.BalanceRange
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.CurveChannel
import com.fatih.photoeditor.domain.model.HslBand
import com.fatih.photoeditor.domain.model.HslChannel
import com.fatih.photoeditor.domain.model.Wheel
import com.fatih.photoeditor.domain.model.WheelRange
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/**
 * Stage 3 colour grading on ARGB pixels, in this order per pixel:
 * curves -> HSL -> colour balance -> colour wheels -> LUT.
 *
 * The LUT comes last so it acts as a "look" on top of the finished grade. All maths is on
 * gamma-encoded values (what the screen and the file contain). Alpha is never touched.
 * An instance holds only read-only tables, so several threads may call [process] at once.
 */
class ColorGradePipeline(grading: ColorGrading, lut: Lut3D? = null) {

    private val lut: Lut3D? = lut
    private val lutStrength = (grading.lut?.strength ?: 0) / 100f
    private val lutActive = lut != null && lutStrength > 0f
    private val curvesActive = !grading.curves.isNone
    private val hslActive = !grading.hsl.isNone
    private val balanceActive = !grading.balance.isNone
    private val wheelsActive = !grading.wheels.isNone
    private val preserveLuma = grading.balance.preserveLuminosity

    val isIdentity: Boolean = !(curvesActive || hslActive || balanceActive || wheelsActive || lutActive)

    // Curves: one 256-entry table per channel, master already folded in.
    private val tableR: IntArray
    private val tableG: IntArray
    private val tableB: IntArray

    // HSL: shifts for every half degree of hue.
    private val hueShift: FloatArray
    private val satFactor: FloatArray
    private val lumShift: FloatArray

    // Balance and wheels share the tonal weights; each range has an (r, g, b) push.
    private val shadowWeight = FloatArray(256)
    private val highlightWeight = FloatArray(256)
    private val balance = FloatArray(9)
    private val wheelPush = FloatArray(12)

    init {
        val master = CurveMath.table(grading.curves[CurveChannel.MASTER])
        tableR = CurveMath.chain(CurveMath.table(grading.curves[CurveChannel.RED]), master)
        tableG = CurveMath.chain(CurveMath.table(grading.curves[CurveChannel.GREEN]), master)
        tableB = CurveMath.chain(CurveMath.table(grading.curves[CurveChannel.BLUE]), master)

        hueShift = hslTable(grading, HslChannel.HUE) { it / 100f * MAX_HUE_SHIFT }
        satFactor = hslTable(grading, HslChannel.SATURATION) { 1f + it / 100f }
        lumShift = hslTable(grading, HslChannel.LUMINANCE) { it / 100f }

        for (level in 0..255) {
            val y = level / 255f
            shadowWeight[level] = 1f - smoothstep(0f, 0.6f, y)
            highlightWeight[level] = smoothstep(0.4f, 1f, y)
        }
        val ranges = listOf(grading.balance.shadows, grading.balance.midtones, grading.balance.highlights)
        for ((i, range) in ranges.withIndex()) pushOf(range, balance, i * 3)
        for ((i, wheelRange) in WheelRange.entries.withIndex()) pushOf(grading.wheels[wheelRange], wheelPush, i * 3)
    }

    /**
     * Processes [count] pixels starting at [offset], in place.
     *
     * Each stage is its own small method on purpose: one big loop body with every stage in it
     * was measured to be many times slower than the sum of its stages once the JIT could no
     * longer optimise it, so the stages stay separate and pass the colour in [rgb].
     */
    fun process(pixels: IntArray, offset: Int = 0, count: Int = pixels.size - offset) {
        if (isIdentity) return
        val end = offset + count
        val rgb = FloatArray(3)
        val lutOut = FloatArray(3)
        val table = lut
        var i = offset
        while (i < end) {
            val p = pixels[i]
            var ri = (p shr 16) and 0xFF
            var gi = (p shr 8) and 0xFF
            var bi = p and 0xFF
            if (curvesActive) {
                ri = tableR[ri]
                gi = tableG[gi]
                bi = tableB[bi]
            }
            rgb[0] = ri * INV_255
            rgb[1] = gi * INV_255
            rgb[2] = bi * INV_255

            if (hslActive) applyHsl(rgb)
            if (balanceActive || wheelsActive) applyTonal(rgb)
            if (lutActive && table != null) applyLut(table, rgb, lutOut)

            pixels[i] = (p and ALPHA_MASK) or (to8(rgb[0]) shl 16) or (to8(rgb[1]) shl 8) or to8(rgb[2])
            i++
        }
    }

    private fun applyHsl(rgb: FloatArray) {
        val r = rgb[0]
        val g = rgb[1]
        val b = rgb[2]
        val hi = max(r, max(g, b))
        val lo = min(r, min(g, b))
        val d = hi - lo
        // A grey pixel has no hue to move and no saturation to scale.
        if (d <= EPSILON) return
        val l = (hi + lo) / 2f
        val denominator = 1f - abs(2f * l - 1f)
        val s = if (denominator > EPSILON) d / denominator else 0f
        var h = when {
            hi == r -> ((g - b) / d).let { if (it < 0f) it + 6f else it }
            hi == g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } * 60f
        if (h >= 360f) h -= 360f
        val index = (h * 2f).toInt().coerceIn(0, TABLE_SIZE - 1)
        // Nearly grey pixels have no stable hue, so hue and brightness changes fade out.
        val k = min(1f, d / CHROMA_FADE)
        var newHue = h + hueShift[index] * k
        if (newHue < 0f) newHue += 360f else if (newHue >= 360f) newHue -= 360f
        val newSat = (s * satFactor[index]).coerceIn(0f, 1f)
        val lv = lumShift[index] * k
        val newLight = if (lv >= 0f) l + (1f - l) * lv * LUM_STRENGTH else l * (1f + lv * LUM_STRENGTH)
        val chroma = (1f - abs(2f * newLight - 1f)) * newSat
        val sector = newHue / 60f
        val sectorIndex = sector.toInt()
        // The same as sector % 2, without the float remainder: that is a slow library call per pixel.
        val x = chroma * (1f - abs(((sectorIndex and 1) + (sector - sectorIndex)) - 1f))
        val m = newLight - chroma / 2f
        val nr: Float
        val ng: Float
        val nb: Float
        when (sectorIndex) {
            0 -> { nr = chroma + m; ng = x + m; nb = m }
            1 -> { nr = x + m; ng = chroma + m; nb = m }
            2 -> { nr = m; ng = chroma + m; nb = x + m }
            3 -> { nr = m; ng = x + m; nb = chroma + m }
            4 -> { nr = x + m; ng = m; nb = chroma + m }
            else -> { nr = chroma + m; ng = m; nb = x + m }
        }
        rgb[0] = nr.coerceIn(0f, 1f)
        rgb[1] = ng.coerceIn(0f, 1f)
        rgb[2] = nb.coerceIn(0f, 1f)
    }

    /** Colour balance, then the colour wheels; both weigh the pixel by how dark or bright it is. */
    private fun applyTonal(rgb: FloatArray) {
        var r = rgb[0]
        var g = rgb[1]
        var b = rgb[2]
        val y = LUMA_R * r + LUMA_G * g + LUMA_B * b
        val level = (y * 255f + 0.5f).toInt().coerceIn(0, 255)
        val ws = shadowWeight[level]
        val wh = highlightWeight[level]
        val wm = max(0f, 1f - ws - wh)
        if (balanceActive) {
            val nr = (r + ws * balance[0] + wm * balance[3] + wh * balance[6]).coerceIn(0f, 1f)
            val ng = (g + ws * balance[1] + wm * balance[4] + wh * balance[7]).coerceIn(0f, 1f)
            val nb = (b + ws * balance[2] + wm * balance[5] + wh * balance[8]).coerceIn(0f, 1f)
            val after = LUMA_R * nr + LUMA_G * ng + LUMA_B * nb
            if (preserveLuma) {
                val scale = if (after > EPSILON) y / after else 0f
                r = (nr * scale).coerceIn(0f, 1f)
                g = (ng * scale).coerceIn(0f, 1f)
                b = (nb * scale).coerceIn(0f, 1f)
            } else {
                r = nr
                g = ng
                b = nb
            }
        }
        if (wheelsActive) {
            // Order in wheelPush: shadows, midtones, highlights, global.
            r = (r + ws * wheelPush[0] + wm * wheelPush[3] + wh * wheelPush[6] + wheelPush[9]).coerceIn(0f, 1f)
            g = (g + ws * wheelPush[1] + wm * wheelPush[4] + wh * wheelPush[7] + wheelPush[10]).coerceIn(0f, 1f)
            b = (b + ws * wheelPush[2] + wm * wheelPush[5] + wh * wheelPush[8] + wheelPush[11]).coerceIn(0f, 1f)
        }
        rgb[0] = r
        rgb[1] = g
        rgb[2] = b
    }

    private fun applyLut(table: Lut3D, rgb: FloatArray, out: FloatArray) {
        table.sample(rgb[0], rgb[1], rgb[2], out)
        rgb[0] += (out[0].coerceIn(0f, 1f) - rgb[0]) * lutStrength
        rgb[1] += (out[1].coerceIn(0f, 1f) - rgb[1]) * lutStrength
        rgb[2] += (out[2].coerceIn(0f, 1f) - rgb[2]) * lutStrength
    }

    /** One HSL channel per half degree of hue, blending smoothly between the eight band centres. */
    private fun hslTable(grading: ColorGrading, channel: HslChannel, effect: (Int) -> Float): FloatArray {
        val bands = HslBand.entries.size
        val values = FloatArray(bands) { effect(grading.hsl[HslBand.entries[it], channel]) }
        val table = FloatArray(TABLE_SIZE)
        for (index in 0 until TABLE_SIZE) {
            val hue = index / 2f
            var k = bands - 1
            while (k > 0 && BAND_CENTRES[k] > hue) k--
            val next = (k + 1) % bands
            val start = BAND_CENTRES[k]
            val stop = if (k == bands - 1) 360f else BAND_CENTRES[k + 1]
            val t = smoothstep(0f, 1f, (hue - start) / (stop - start))
            table[index] = values[k] + (values[next] - values[k]) * t
        }
        return table
    }

    /** Colour push of one balance range: red/green/blue ends of the three axes, half-weight on the others. */
    private fun pushOf(range: BalanceRange, into: FloatArray, at: Int) {
        val c = range.cyanRed * BALANCE_STRENGTH
        val m = range.magentaGreen * BALANCE_STRENGTH
        val y = range.yellowBlue * BALANCE_STRENGTH
        into[at] = c - 0.5f * m - 0.5f * y
        into[at + 1] = m - 0.5f * c - 0.5f * y
        into[at + 2] = y - 0.5f * c - 0.5f * m
    }

    /** Tint colour (zero brightness change) plus brightness offset of one wheel. */
    private fun pushOf(wheel: Wheel, into: FloatArray, at: Int) {
        val hue = wheel.hue / 60f
        val sector = hue.toInt()
        val x = 1f - abs(hue % 2f - 1f)
        val (r, g, b) = when (sector) {
            0 -> Triple(1f, x, 0f)
            1 -> Triple(x, 1f, 0f)
            2 -> Triple(0f, 1f, x)
            3 -> Triple(0f, x, 1f)
            4 -> Triple(x, 0f, 1f)
            else -> Triple(1f, 0f, x)
        }
        val y = LUMA_R * r + LUMA_G * g + LUMA_B * b
        val amount = wheel.saturation / 100f * WHEEL_TINT
        val lift = wheel.luminance / 100f * WHEEL_LIFT
        into[at] = (r - y) * amount + lift
        into[at + 1] = (g - y) * amount + lift
        into[at + 2] = (b - y) * amount + lift
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun to8(value: Float): Int = (value * 255f + 0.5f).toInt().coerceIn(0, 255)

    private companion object {
        const val ALPHA_MASK = 0xFF shl 24
        const val INV_255 = 1f / 255f
        const val EPSILON = 1e-5f
        const val LUMA_R = 0.2126f
        const val LUMA_G = 0.7152f
        const val LUMA_B = 0.0722f
        const val TABLE_SIZE = 720
        const val MAX_HUE_SHIFT = 30f
        const val LUM_STRENGTH = 0.7f
        const val CHROMA_FADE = 0.12f
        const val BALANCE_STRENGTH = 0.3f / 100f
        const val WHEEL_TINT = 0.3f
        const val WHEEL_LIFT = 0.25f

        /** Hue (degrees) at the centre of each band, in [HslBand] order. */
        val BAND_CENTRES = floatArrayOf(0f, 30f, 60f, 120f, 180f, 240f, 270f, 300f)
    }
}
