package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.model.BlendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlendTest {

    private val out = FloatArray(3)

    private fun channel(mode: BlendMode, cb: Float, cs: Float): Float = Blend.separable(mode, cb, cs)

    private fun mix(mode: BlendMode, backdrop: Triple<Float, Float, Float>, source: Triple<Float, Float, Float>): FloatArray {
        Blend.blend(mode, backdrop.first, backdrop.second, backdrop.third, source.first, source.second, source.third, out)
        return out.copyOf()
    }

    @Test
    fun separableModesGiveTheValuesOfTheSpecification() {
        assertEquals(0.7f, channel(BlendMode.NORMAL, 0.2f, 0.7f), 1e-6f)
        assertEquals(0.2f, channel(BlendMode.DARKEN, 0.2f, 0.7f), 1e-6f)
        assertEquals(0.7f, channel(BlendMode.LIGHTEN, 0.2f, 0.7f), 1e-6f)
        assertEquals(0.25f, channel(BlendMode.MULTIPLY, 0.5f, 0.5f), 1e-6f)
        assertEquals(0.75f, channel(BlendMode.SCREEN, 0.5f, 0.5f), 1e-6f)
        assertEquals(0.5f, channel(BlendMode.COLOR_DODGE, 0.25f, 0.5f), 1e-6f)
        assertEquals(0.5f, channel(BlendMode.COLOR_BURN, 0.75f, 0.5f), 1e-6f)
        assertEquals(0.5f, channel(BlendMode.DIFFERENCE, 0.8f, 0.3f), 1e-6f)
        assertEquals(0.5f, channel(BlendMode.EXCLUSION, 0.5f, 0.5f), 1e-6f)
    }

    @Test
    fun overlayAndHardLightAreEachOthersMirror() {
        // Overlay multiplies where the backdrop is dark, hard light where the source is dark.
        assertEquals(0.25f, channel(BlendMode.OVERLAY, 0.25f, 0.5f), 1e-6f)
        assertEquals(0.25f, channel(BlendMode.HARD_LIGHT, 0.5f, 0.25f), 1e-6f)
        assertEquals(0.75f, channel(BlendMode.HARD_LIGHT, 0.5f, 0.75f), 1e-6f)
        for (a in 0..10) for (b in 0..10) {
            val x = a / 10f
            val y = b / 10f
            assertEquals(channel(BlendMode.OVERLAY, x, y), channel(BlendMode.HARD_LIGHT, y, x), 1e-6f)
        }
    }

    @Test
    fun softLightFollowsTheSpecification() {
        assertEquals(0.5f, channel(BlendMode.SOFT_LIGHT, 0.5f, 0.5f), 1e-6f)
        assertEquals(0.25f, channel(BlendMode.SOFT_LIGHT, 0.5f, 0f), 1e-6f)
        assertEquals(0.70710678f, channel(BlendMode.SOFT_LIGHT, 0.5f, 1f), 1e-5f)
        // Dark backdrops use the polynomial branch.
        assertEquals(0.398336f, channel(BlendMode.SOFT_LIGHT, 0.16f, 1f), 1e-5f)
    }

    @Test
    fun dodgeAndBurnHandleTheEdges() {
        assertEquals(0f, channel(BlendMode.COLOR_DODGE, 0f, 1f), 0f)
        assertEquals(1f, channel(BlendMode.COLOR_DODGE, 0.3f, 1f), 0f)
        assertEquals(1f, channel(BlendMode.COLOR_BURN, 1f, 0f), 0f)
        assertEquals(0f, channel(BlendMode.COLOR_BURN, 0.7f, 0f), 0f)
    }

    @Test
    fun whiteAndBlackAreNeutralWhereTheySayTheyAre() {
        for (i in 0..10) {
            val v = i / 10f
            assertEquals(v, channel(BlendMode.MULTIPLY, v, 1f), 1e-6f)
            assertEquals(v, channel(BlendMode.SCREEN, v, 0f), 1e-6f)
            assertEquals(v, channel(BlendMode.DIFFERENCE, v, 0f), 1e-6f)
            assertEquals(v, channel(BlendMode.EXCLUSION, v, 0f), 1e-6f)
            assertEquals(0f, channel(BlendMode.MULTIPLY, v, 0f), 1e-6f)
            assertEquals(1f, channel(BlendMode.SCREEN, v, 1f), 1e-6f)
        }
    }

    @Test
    fun colorModeTakesTheLightnessOfTheBackdrop() {
        // A mid grey backdrop under pure red: the red keeps its hue but is moved to grey's lightness.
        val r = mix(BlendMode.COLOR, Triple(0.5f, 0.5f, 0.5f), Triple(1f, 0f, 0f))
        assertEquals(1f, r[0], 1e-4f)
        assertEquals(0.285714f, r[1], 1e-4f)
        assertEquals(0.285714f, r[2], 1e-4f)
        assertEquals(0.5f, Blend.lum(r[0], r[1], r[2]), 1e-4f)
    }

    @Test
    fun luminosityModeTakesTheLightnessOfTheSource() {
        val r = mix(BlendMode.LUMINOSITY, Triple(1f, 0f, 0f), Triple(0.5f, 0.5f, 0.5f))
        assertEquals(1f, r[0], 1e-4f)
        assertEquals(0.285714f, r[1], 1e-4f)
        assertEquals(0.285714f, r[2], 1e-4f)
    }

    @Test
    fun hueAndSaturationAgainstGrey() {
        // Hue of a grey backdrop has no saturation to carry: the result is grey at the backdrop's lightness.
        val hue = mix(BlendMode.HUE, Triple(0.5f, 0.5f, 0.5f), Triple(1f, 0f, 0f))
        for (c in hue) assertEquals(0.5f, c, 1e-4f)
        // A grey source has no saturation to give.
        val backdrop = Triple(0.6f, 0.4f, 0.2f)
        val sat = mix(BlendMode.SATURATION, backdrop, Triple(0.5f, 0.5f, 0.5f))
        val lum = Blend.lum(backdrop.first, backdrop.second, backdrop.third)
        for (c in sat) assertEquals(lum, c, 1e-4f)
    }

    @Test
    fun hueKeepsTheBackdropsLightnessAndSaturation() {
        val backdrop = Triple(0.6f, 0.4f, 0.2f)
        val r = mix(BlendMode.HUE, backdrop, Triple(0.1f, 0.2f, 0.9f))
        assertEquals(Blend.lum(0.6f, 0.4f, 0.2f), Blend.lum(r[0], r[1], r[2]), 1e-3f)
        // Saturation (largest minus smallest) of the backdrop is 0.4 unless clipping had to change it.
        assertEquals(0.4f, r.max() - r.min(), 0.05f)
    }

    @Test
    fun everyModeStaysInsideTheColourRange() {
        val steps = listOf(0f, 0.04f, 0.25f, 0.5f, 0.77f, 0.96f, 1f)
        for (mode in BlendMode.entries) {
            for (br in steps) for (bg in steps) for (bb in steps) {
                for (sr in steps) for (sg in steps) {
                    Blend.blend(mode, br, bg, bb, sr, sg, 1f - sr, out)
                    for (c in out) {
                        assertTrue("$mode gave $c", c.isFinite() && c >= -1e-4f && c <= 1.0001f)
                    }
                }
            }
        }
    }

    @Test
    fun separableModesWorkOnEachChannelAlone() {
        for (mode in BlendMode.entries) {
            if (mode == BlendMode.HUE || mode == BlendMode.SATURATION || mode == BlendMode.COLOR || mode == BlendMode.LUMINOSITY) continue
            val r = mix(mode, Triple(0.2f, 0.5f, 0.9f), Triple(0.7f, 0.3f, 0.4f))
            assertEquals(channel(mode, 0.2f, 0.7f), r[0], 1e-6f)
            assertEquals(channel(mode, 0.5f, 0.3f), r[1], 1e-6f)
            assertEquals(channel(mode, 0.9f, 0.4f), r[2], 1e-6f)
        }
    }

    @Test
    fun savedIdsAreUniqueAndFindable() {
        assertEquals(16, BlendMode.entries.size)
        assertEquals(16, BlendMode.entries.map { it.id }.toSet().size)
        for (m in BlendMode.entries) assertEquals(m, BlendMode.fromId(m.id))
        assertEquals(null, BlendMode.fromId("nope"))
    }
}
