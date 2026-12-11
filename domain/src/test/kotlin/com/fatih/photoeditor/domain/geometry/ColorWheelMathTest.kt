package com.fatih.photoeditor.domain.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ColorWheelMathTest {

    @Test
    fun theFourDirectionsMapToTheExpectedHues() {
        assertEquals(ColorWheelMath.HueSaturation(0, 100), ColorWheelMath.fromOffset(50f, 0f, 50f))
        assertEquals(ColorWheelMath.HueSaturation(90, 100), ColorWheelMath.fromOffset(0f, 50f, 50f))
        assertEquals(ColorWheelMath.HueSaturation(180, 100), ColorWheelMath.fromOffset(-50f, 0f, 50f))
        assertEquals(ColorWheelMath.HueSaturation(270, 100), ColorWheelMath.fromOffset(0f, -50f, 50f))
    }

    @Test
    fun theCentreHasNoSaturationAndHalfWayIsHalf() {
        assertEquals(0, ColorWheelMath.fromOffset(0f, 0f, 50f).saturation)
        assertEquals(50, ColorWheelMath.fromOffset(25f, 0f, 50f).saturation)
    }

    @Test
    fun pointsOutsideTheRimAreHeldOnTheRim() {
        val far = ColorWheelMath.fromOffset(500f, 500f, 50f)
        assertEquals(100, far.saturation)
        assertEquals(45, far.hue)
    }

    @Test
    fun hueNeverReaches360() {
        // Just above the positive x axis rounds up to a full turn, which must become 0.
        val almostFull = ColorWheelMath.fromOffset(50f, -0.01f, 50f)
        assertEquals(0, almostFull.hue)
    }

    @Test
    fun aMarkerPositionReadsBackAsTheSameColour() {
        for (hue in 0 until 360 step 7) for (saturation in 10..100 step 15) {
            val point = ColorWheelMath.toOffset(hue, saturation, 120f)
            val back = ColorWheelMath.fromOffset(point.dx, point.dy, 120f)
            val hueGap = abs(back.hue - hue).let { minOf(it, 360 - it) }
            assertTrue("hue $hue/$saturation came back as ${back.hue}", hueGap <= 1)
            assertTrue(
                "saturation $saturation came back as ${back.saturation}",
                abs(back.saturation - saturation) <= 1,
            )
        }
    }

    @Test
    fun aZeroRadiusIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { ColorWheelMath.fromOffset(1f, 1f, 0f) }
    }
}
