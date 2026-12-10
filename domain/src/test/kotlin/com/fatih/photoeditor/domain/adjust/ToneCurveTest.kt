package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ToneCurveTest {

    private fun only(kind: AdjustmentKind, value: Int) = Adjustments.None.withValue(kind, value)
    private fun curve(a: Adjustments, y: Float) = ToneCurve.apply(y, a)

    @Test
    fun noSlidersMeansIdentityExactly() {
        for (i in 0..100) assertEquals(i / 100f, curve(Adjustments.None, i / 100f), 0f)
        assertEquals(false, ToneCurve.isActive(Adjustments.None))
        assertEquals(false, ToneCurve.isActive(Adjustments(saturation = 50, temperature = 20)))
    }

    @Test
    fun curveNeverInvertsTonesAndStaysInRange() {
        val random = Random(7)
        repeat(3000) {
            val a = Adjustments(
                exposure = random.nextInt(-100, 101),
                brightness = random.nextInt(-100, 101),
                contrast = random.nextInt(-100, 101),
                highlights = random.nextInt(-100, 101),
                shadows = random.nextInt(-100, 101),
                whites = random.nextInt(-100, 101),
                blacks = random.nextInt(-100, 101),
            )
            var previous = -1f
            for (i in 0..400) {
                val out = curve(a, i / 400f)
                assertTrue("out of range $out for $a", out in 0f..1f)
                assertTrue("inverted at ${i / 400f} for $a", out >= previous - 1e-5f)
                previous = out
            }
        }
    }

    @Test
    fun extremeSingleSlidersAreMonotonicToo() {
        for (kind in AdjustmentKind.entries) for (value in listOf(-100, 100)) {
            val a = only(kind, value)
            var previous = -1f
            for (i in 0..1000) {
                val out = curve(a, i / 1000f)
                assertTrue("$kind $value at ${i / 1000f}", out >= previous - 1e-6f)
                previous = out
            }
        }
    }

    @Test
    fun exposureLightensAndDarkens() {
        assertTrue(curve(only(AdjustmentKind.EXPOSURE, 50), 0.4f) > 0.4f)
        assertTrue(curve(only(AdjustmentKind.EXPOSURE, -50), 0.4f) < 0.4f)
        assertEquals(0f, curve(only(AdjustmentKind.EXPOSURE, 100), 0f), 0f)
        // +1 stop doubles linear light: 0.5 encoded is about 0.22 linear -> 0.44 -> ~0.69.
        assertEquals(0.69f, curve(only(AdjustmentKind.EXPOSURE, 50), 0.5f), 0.02f)
    }

    @Test
    fun brightnessMovesMidtonesButNotTheEnds() {
        val up = only(AdjustmentKind.BRIGHTNESS, 100)
        assertTrue(curve(up, 0.5f) > 0.7f)
        assertEquals(0f, curve(up, 0f), 1e-6f)
        assertEquals(1f, curve(up, 1f), 1e-6f)
        assertTrue(curve(only(AdjustmentKind.BRIGHTNESS, -100), 0.5f) < 0.3f)
    }

    @Test
    fun contrastSpreadsTonesAroundTheMiddle() {
        val up = only(AdjustmentKind.CONTRAST, 100)
        assertTrue(curve(up, 0.75f) > 0.75f)
        assertTrue(curve(up, 0.25f) < 0.25f)
        assertEquals(0.5f, curve(up, 0.5f), 1e-5f)
        val down = only(AdjustmentKind.CONTRAST, -100)
        assertTrue(curve(down, 0.9f) < 0.9f)
        assertTrue(curve(down, 0.1f) > 0.1f)
        assertEquals(0.5f, curve(down, 0.5f), 1e-6f)
    }

    @Test
    fun highlightsOnlyReachTheBrightPartOfTheRange() {
        val down = only(AdjustmentKind.HIGHLIGHTS, -100)
        assertTrue(curve(down, 0.7f) < 0.7f - 0.05f)
        assertEquals(0.1f, curve(down, 0.1f), 0f)
        assertEquals(0.25f, curve(down, 0.25f), 0f)
        assertEquals(1f, curve(down, 1f), 0f)
        assertTrue(curve(only(AdjustmentKind.HIGHLIGHTS, 100), 0.7f) > 0.7f)
    }

    @Test
    fun shadowsOnlyReachTheDarkPartOfTheRange() {
        val up = only(AdjustmentKind.SHADOWS, 100)
        assertTrue(curve(up, 0.3f) > 0.3f + 0.05f)
        assertEquals(0f, curve(up, 0f), 0f)
        assertEquals(0.9f, curve(up, 0.9f), 0f)
        assertTrue(curve(only(AdjustmentKind.SHADOWS, -100), 0.3f) < 0.3f)
    }

    @Test
    fun blacksAndWhitesMoveTheEndPoints() {
        assertTrue("lifted blacks", curve(only(AdjustmentKind.BLACKS, 100), 0f) > 0.15f)
        assertEquals("crushed blacks", 0f, curve(only(AdjustmentKind.BLACKS, -100), 0.2f), 0f)
        assertEquals("brighter whites", 1f, curve(only(AdjustmentKind.WHITES, 100), 0.8f), 0f)
        assertTrue("dimmer whites", curve(only(AdjustmentKind.WHITES, -100), 1f) < 0.85f)
        assertEquals(0f, curve(only(AdjustmentKind.WHITES, 100), 0f), 0f)
    }

    @Test
    fun deltaTableMatchesTheCurve() {
        val a = Adjustments(exposure = 30, contrast = 20, shadows = 40)
        val table = ToneCurve.deltaTable(a)
        assertEquals(ToneCurve.TABLE_SIZE + 1, table.size)
        for (i in 0..ToneCurve.TABLE_SIZE step 37) {
            val y = i.toFloat() / ToneCurve.TABLE_SIZE
            assertEquals(curve(a, y) - y, table[i], 1e-6f)
        }
    }
}
