package com.fatih.photoeditor.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorGradingTest {

    @Test
    fun nothingIsSetByDefault() {
        assertTrue(ColorGrading.None.isNone)
        assertTrue(ColorGrading.None.isValid)
        assertTrue(EditState.Original.isOriginal)
        assertFalse(EditState(grading = ColorGrading(hsl = HslSettings.None.with(HslBand.RED, HslChannel.HUE, 5))).isOriginal)
    }

    @Test
    fun hslValuesAreStoredPerBandAndChannelAndClamped() {
        var hsl = HslSettings.None
        hsl = hsl.with(HslBand.GREEN, HslChannel.SATURATION, -40).with(HslBand.MAGENTA, HslChannel.LUMINANCE, 250)
        assertEquals(-40, hsl[HslBand.GREEN, HslChannel.SATURATION])
        assertEquals(100, hsl[HslBand.MAGENTA, HslChannel.LUMINANCE])
        assertEquals(0, hsl[HslBand.GREEN, HslChannel.HUE])
        assertFalse(hsl.isNone)
        assertEquals(24, hsl.values.size)
        // Every band/channel pair has its own slot.
        val slots = HslBand.entries.flatMap { b -> HslChannel.entries.map { c -> HslSettings.index(b, c) } }
        assertEquals((0 until 24).toList(), slots.sorted())
    }

    @Test
    fun resettingABandKeepsTheOthers() {
        val hsl = HslSettings.None
            .with(HslBand.RED, HslChannel.HUE, 10)
            .with(HslBand.RED, HslChannel.LUMINANCE, -10)
            .with(HslBand.BLUE, HslChannel.HUE, 30)
            .resetBand(HslBand.RED)
        assertEquals(0, hsl[HslBand.RED, HslChannel.HUE])
        assertEquals(0, hsl[HslBand.RED, HslChannel.LUMINANCE])
        assertEquals(30, hsl[HslBand.BLUE, HslChannel.HUE])
    }

    @Test
    fun identityCurveIsValidAndEndsAreFixedSideways() {
        assertTrue(Curve.Identity.isValid)
        assertTrue(Curve.Identity.isIdentity)
        val lifted = Curve.Identity.move(0, 500, 200)
        assertEquals(CurvePoint(0, 200), lifted.points.first())
        val dimmed = Curve.Identity.move(1, 10, 800)
        assertEquals(CurvePoint(1000, 800), dimmed.points.last())
        assertTrue(lifted.isValid && dimmed.isValid)
    }

    @Test
    fun insertingKeepsPointsSortedAndRespectsTheLimits() {
        var curve = Curve.Identity.insert(700, 600).insert(300, 400)
        assertEquals(listOf(0, 300, 700, 1000), curve.points.map { it.x })
        assertTrue(curve.isValid)
        // Too close to an existing point: unchanged.
        assertSame(curve, curve.insert(305, 900))
        // Full: unchanged.
        var full = Curve.Identity
        for (x in listOf(90, 180, 270, 360, 450, 540, 630, 720, 810, 900)) full = full.insert(x, 500)
        assertEquals(Curve.MAX_POINTS, full.points.size)
        assertSame(full, full.insert(950, 500))
        assertTrue(full.isValid)
    }

    @Test
    fun movingAnInnerPointCannotCrossItsNeighbours() {
        val curve = Curve.Identity.insert(300, 300).insert(700, 700)
        val moved = curve.move(1, 900, 2000)
        assertEquals(700 - Curve.MIN_GAP, moved.points[1].x)
        assertEquals(1000, moved.points[1].y)
        val left = curve.move(2, -50, -10)
        assertEquals(300 + Curve.MIN_GAP, left.points[2].x)
        assertEquals(0, left.points[2].y)
        assertTrue(moved.isValid && left.isValid)
        assertSame(curve, curve.move(9, 1, 1))
    }

    @Test
    fun onlyInnerPointsCanBeRemoved() {
        val curve = Curve.Identity.insert(500, 600)
        assertSame(curve, curve.remove(0))
        assertSame(curve, curve.remove(2))
        assertEquals(Curve.Identity, curve.remove(1))
    }

    @Test
    fun nearestFindsThePointInsideTheRadius() {
        val curve = Curve.Identity.insert(500, 500)
        assertEquals(1, curve.nearest(510, 495, 30))
        assertEquals(-1, curve.nearest(600, 500, 30))
        assertEquals(0, curve.nearest(5, 5, 30))
    }

    @Test
    fun curveValidationRejectsBrokenCurves() {
        assertFalse(Curve(listOf(CurvePoint(0, 0))).isValid)
        assertFalse(Curve(listOf(CurvePoint(10, 0), CurvePoint(1000, 1000))).isValid)
        assertFalse(Curve(listOf(CurvePoint(0, 0), CurvePoint(500, 1200), CurvePoint(1000, 1000))).isValid)
        assertFalse(Curve(listOf(CurvePoint(0, 0), CurvePoint(500, 5), CurvePoint(505, 5), CurvePoint(1000, 1000))).isValid)
        assertFalse(Curve(listOf(CurvePoint(0, 0), CurvePoint(600, 5), CurvePoint(400, 5), CurvePoint(1000, 1000))).isValid)
    }

    @Test
    fun curvesAreAddressedByChannel() {
        val bent = Curve.Identity.insert(500, 700)
        val curves = Curves.None.with(CurveChannel.GREEN, bent)
        assertEquals(bent, curves[CurveChannel.GREEN])
        assertTrue(curves[CurveChannel.RED].isIdentity)
        assertFalse(curves.isNone)
    }

    @Test
    fun wheelsIgnoreHueWithoutSaturation() {
        assertTrue(Wheel(hue = 200).isNone)
        assertFalse(Wheel(saturation = 1).isNone)
        assertFalse(Wheel(luminance = -3).isNone)
        assertFalse(Wheel(hue = 360).isValid)
        assertFalse(Wheel(saturation = 101).isValid)
        assertTrue(Wheel(359, 100, -100).isValid)
        val wheels = ColorWheels.None.with(WheelRange.HIGHLIGHTS, Wheel(40, 30))
        assertEquals(Wheel(40, 30), wheels[WheelRange.HIGHLIGHTS])
        assertTrue(wheels[WheelRange.SHADOWS].isNone)
        assertFalse(wheels.isNone)
    }

    @Test
    fun balanceIsClampedAndTheLuminosityFlagAloneIsNotAnEdit() {
        val range = BalanceRange().with(BalanceAxis.CYAN_RED, 500).with(BalanceAxis.YELLOW_BLUE, -500)
        assertEquals(100, range.cyanRed)
        assertEquals(-100, range.yellowBlue)
        assertTrue(ColorBalance(preserveLuminosity = false).isNone)
        val balance = ColorBalance.None.with(TonalRange.MIDTONES, range)
        assertEquals(range, balance[TonalRange.MIDTONES])
        assertFalse(balance.isNone)
    }

    @Test
    fun lutIdsCannotBreakTheSavedFormat() {
        assertTrue(LutSelection.isValidId("builtin:warm-film"))
        assertTrue(LutSelection.isValidId("3fa9_B.cube"))
        for (bad in listOf("", "a;b", "a,b", "a|b", "a b", "naïve", "x".repeat(65), "a\nb")) {
            assertFalse("'$bad'", LutSelection.isValidId(bad))
        }
        assertFalse(LutSelection("ok", 101).isValid)
        assertFalse(LutSelection("ok", -1).isValid)
        assertTrue(LutSelection("ok", 0).isValid)
    }

    @Test
    fun aGradingWithABrokenPartIsInvalid() {
        assertFalse(ColorGrading(lut = LutSelection("a;b")).isValid)
        assertFalse(ColorGrading(curves = Curves(master = Curve(listOf(CurvePoint(0, 0))))).isValid)
        assertFalse(ColorGrading(wheels = ColorWheels(global = Wheel(hue = 400))).isValid)
        assertFalse(ColorGrading(hsl = HslSettings(List(24) { 101 })).isValid)
        assertTrue(ColorGrading(lut = LutSelection("builtin:mono", 40)).isValid)
    }
}
