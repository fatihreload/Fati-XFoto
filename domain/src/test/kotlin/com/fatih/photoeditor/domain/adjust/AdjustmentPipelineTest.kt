package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class AdjustmentPipelineTest {

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b
    private fun r(p: Int) = (p shr 16) and 255
    private fun g(p: Int) = (p shr 8) and 255
    private fun b(p: Int) = p and 255
    private fun alpha(p: Int) = (p ushr 24) and 255
    private fun chroma(p: Int) = max(r(p), max(g(p), b(p))) - min(r(p), min(g(p), b(p)))
    private fun luma(p: Int) = 0.2126 * r(p) + 0.7152 * g(p) + 0.0722 * b(p)

    private fun run(a: Adjustments, pixel: Int): Int {
        val pixels = intArrayOf(pixel)
        AdjustmentPipeline(a).process(pixels)
        return pixels[0]
    }

    private fun only(kind: AdjustmentKind, value: Int) = Adjustments.None.withValue(kind, value)

    @Test
    fun noAdjustmentLeavesEveryPixelAlone() {
        val random = Random(1)
        val pixels = IntArray(5000) { random.nextInt() }
        val copy = pixels.copyOf()
        val pipeline = AdjustmentPipeline(Adjustments.None)
        assertTrue(pipeline.isIdentity)
        pipeline.process(pixels)
        assertArrayEquals(copy, pixels)
    }

    @Test
    fun alphaIsNeverChanged() {
        val random = Random(2)
        val everything = Adjustments(40, -20, 30, -40, 50, 20, -30, 60, 30, -25, 15)
        val pixels = IntArray(5000) { random.nextInt() }
        val alphas = pixels.map(::alpha)
        AdjustmentPipeline(everything).process(pixels)
        assertEquals(alphas, pixels.map(::alpha))
    }

    @Test
    fun onlyTheRequestedRangeIsProcessed() {
        val pixels = IntArray(10) { argb(100, 120, 140) }
        AdjustmentPipeline(only(AdjustmentKind.EXPOSURE, 100)).process(pixels, offset = 3, count = 4)
        for (i in pixels.indices) {
            val touched = i in 3..6
            assertEquals("index $i", touched, pixels[i] != argb(100, 120, 140))
        }
    }

    @Test
    fun saturationMinusOneGivesGreyWithTheSameBrightness() {
        val out = run(only(AdjustmentKind.SATURATION, -100), argb(200, 80, 40))
        assertEquals(r(out), g(out))
        assertEquals(g(out), b(out))
        assertEquals(luma(argb(200, 80, 40)), luma(out), 1.5)
    }

    @Test
    fun saturationPlusIncreasesColourAndGreyStaysGrey() {
        val muted = argb(150, 110, 90)
        assertTrue(chroma(run(only(AdjustmentKind.SATURATION, 60), muted)) > chroma(muted))
        for (kind in listOf(AdjustmentKind.SATURATION, AdjustmentKind.VIBRANCE)) for (v in listOf(-100, 100)) {
            for (level in listOf(0, 1, 77, 128, 254, 255)) {
                val grey = argb(level, level, level)
                assertEquals("$kind $v @$level", grey, run(only(kind, v), grey))
            }
        }
    }

    @Test
    fun vibranceFavoursMutedColoursOverStrongOnes() {
        val muted = argb(140, 120, 110)
        val strong = argb(240, 40, 30)
        val mutedGain = chroma(run(only(AdjustmentKind.VIBRANCE, 100), muted)).toDouble() / chroma(muted)
        val strongGain = chroma(run(only(AdjustmentKind.VIBRANCE, 100), strong)).toDouble() / chroma(strong)
        assertTrue("muted x$mutedGain strong x$strongGain", mutedGain > strongGain + 0.3)
        assertTrue(strongGain >= 0.99)
    }

    @Test
    fun temperatureWarmsAndCools() {
        val grey = argb(128, 128, 128)
        val warm = run(only(AdjustmentKind.TEMPERATURE, 100), grey)
        assertTrue(r(warm) > 128 && b(warm) < 128)
        val cool = run(only(AdjustmentKind.TEMPERATURE, -100), grey)
        assertTrue(b(cool) > 128 && r(cool) < 128)
        assertEquals("brightness kept", 128.0, luma(warm), 2.0)
        assertEquals("brightness kept", 128.0, luma(cool), 2.0)
    }

    @Test
    fun tintTowardsMagentaLowersGreen() {
        val grey = argb(128, 128, 128)
        val magenta = run(only(AdjustmentKind.TINT, 100), grey)
        assertTrue(g(magenta) < 128 && r(magenta) > 128 && b(magenta) > 128)
        val green = run(only(AdjustmentKind.TINT, -100), grey)
        assertTrue(g(green) > 128 && r(green) < 128)
    }

    @Test
    fun exposureBrightensAndDarkensWithoutShiftingHue() {
        val colour = argb(200, 100, 50)
        val brighter = run(only(AdjustmentKind.EXPOSURE, 30), colour)
        assertTrue(luma(brighter) > luma(colour))
        val darker = run(only(AdjustmentKind.EXPOSURE, -60), colour)
        assertTrue(luma(darker) < luma(colour))
        // Darkening scales all channels equally, so their ratios survive.
        assertEquals(200.0 / 100.0, r(darker).toDouble() / g(darker), 0.06)
    }

    @Test
    fun highlightsAndShadowsTargetTheirOwnTones() {
        val dark = argb(80, 80, 80)
        val bright = argb(210, 210, 210)
        val veryDark = argb(30, 30, 30)
        // Outside its own band a slider changes nothing at all.
        assertEquals(argb(30, 30, 30), run(only(AdjustmentKind.HIGHLIGHTS, -100), veryDark))
        assertEquals(bright, run(only(AdjustmentKind.SHADOWS, 100), bright))
        assertTrue(r(run(only(AdjustmentKind.HIGHLIGHTS, -100), bright)) < 190)
        assertTrue(r(run(only(AdjustmentKind.SHADOWS, 100), dark)) > 110)
        assertTrue("shadows still help the very dark", r(run(only(AdjustmentKind.SHADOWS, 100), veryDark)) > 36)
    }

    @Test
    fun blacksCanLiftPureBlackToGrey() {
        val lifted = run(only(AdjustmentKind.BLACKS, 100), argb(0, 0, 0))
        assertTrue(r(lifted) in 40..70)
        assertEquals(r(lifted), g(lifted))
        assertEquals(argb(0, 0, 0), run(only(AdjustmentKind.BLACKS, -100), argb(0, 0, 0)))
    }

    @Test
    fun resultsAreAlwaysValidAndDeterministic() {
        val random = Random(3)
        repeat(200) {
            val a = Adjustments(
                random.nextInt(-100, 101), random.nextInt(-100, 101), random.nextInt(-100, 101),
                random.nextInt(-100, 101), random.nextInt(-100, 101), random.nextInt(-100, 101),
                random.nextInt(-100, 101), random.nextInt(-100, 101), random.nextInt(-100, 101),
                random.nextInt(-100, 101), random.nextInt(-100, 101),
            )
            val source = IntArray(300) { random.nextInt() }
            val first = source.copyOf().also { AdjustmentPipeline(a).process(it) }
            val second = source.copyOf().also { AdjustmentPipeline(a).process(it) }
            assertArrayEquals(first, second)
        }
    }

    @Test
    fun brightnessSliderBrightensMidGreyAndLeavesBlackAndWhite() {
        val mid = run(only(AdjustmentKind.BRIGHTNESS, 100), argb(128, 128, 128))
        assertTrue(r(mid) > 180)
        assertEquals(argb(255, 255, 255), run(only(AdjustmentKind.BRIGHTNESS, 100), argb(255, 255, 255)))
        assertEquals(argb(0, 0, 0), run(only(AdjustmentKind.BRIGHTNESS, 100), argb(0, 0, 0)))
    }
}
