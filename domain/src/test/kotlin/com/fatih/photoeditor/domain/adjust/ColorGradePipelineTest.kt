package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.lut.BuiltInLuts
import com.fatih.photoeditor.domain.lut.Lut3D
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.BalanceRange
import com.fatih.photoeditor.domain.model.ColorBalance
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.ColorWheels
import com.fatih.photoeditor.domain.model.Curve
import com.fatih.photoeditor.domain.model.CurveChannel
import com.fatih.photoeditor.domain.model.CurvePoint
import com.fatih.photoeditor.domain.model.Curves
import com.fatih.photoeditor.domain.model.HslBand
import com.fatih.photoeditor.domain.model.HslChannel
import com.fatih.photoeditor.domain.model.HslSettings
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.Wheel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class ColorGradePipelineTest {

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255) = (a shl 24) or (r shl 16) or (g shl 8) or b
    private fun red(p: Int) = (p shr 16) and 0xFF
    private fun green(p: Int) = (p shr 8) and 0xFF
    private fun blue(p: Int) = p and 0xFF
    private fun luma(p: Int) = 0.2126 * red(p) + 0.7152 * green(p) + 0.0722 * blue(p)

    private fun run(grading: ColorGrading, pixel: Int, lut: Lut3D? = null): Int {
        val pixels = intArrayOf(pixel)
        ColorGradePipeline(grading, lut).process(pixels)
        return pixels[0]
    }

    private fun near(expected: Int, actual: Int, tolerance: Int = 1) =
        assertTrue("expected $expected but was $actual", abs(expected - actual) <= tolerance)

    private fun sameColour(expected: Int, actual: Int, tolerance: Int = 1) {
        near(red(expected), red(actual), tolerance)
        near(green(expected), green(actual), tolerance)
        near(blue(expected), blue(actual), tolerance)
    }

    private fun hueOf(p: Int): Double {
        val r = red(p) / 255.0
        val g = green(p) / 255.0
        val b = blue(p) / 255.0
        val max = maxOf(r, g, b)
        val d = max - minOf(r, g, b)
        val h = when {
            d == 0.0 -> 0.0
            max == r -> ((g - b) / d).let { if (it < 0) it + 6 else it }
            max == g -> (b - r) / d + 2
            else -> (r - g) / d + 4
        }
        return h * 60
    }

    private fun hsl(band: HslBand, channel: HslChannel, value: Int) =
        ColorGrading(hsl = HslSettings.None.with(band, channel, value))

    // ---- general ---------------------------------------------------------------------

    @Test
    fun noGradingChangesNothing() {
        val pipeline = ColorGradePipeline(ColorGrading.None)
        assertTrue(pipeline.isIdentity)
        val random = Random(1)
        val pixels = IntArray(500) { random.nextInt() }
        val copy = pixels.copyOf()
        pipeline.process(pixels)
        assertArrayEquals(copy, pixels)
    }

    @Test
    fun aLutSelectionWithoutItsTableDoesNothing() {
        val grading = ColorGrading(lut = LutSelection("gone"))
        assertTrue(ColorGradePipeline(grading, null).isIdentity)
        assertEquals(argb(10, 200, 30), run(grading, argb(10, 200, 30)))
    }

    @Test
    fun alphaIsNeverTouched() {
        val grading = ColorGrading(
            hsl = HslSettings.None.with(HslBand.RED, HslChannel.SATURATION, -100),
            curves = Curves(master = Curve.Identity.insert(500, 800)),
            wheels = ColorWheels(global = Wheel(30, 60, 20)),
            balance = ColorBalance(BalanceRange(30, -20, 10)),
            lut = LutSelection("builtin:cinematic"),
        )
        val lut = BuiltInLuts.lut("builtin:cinematic")
        for (alpha in listOf(0, 1, 77, 128, 255)) {
            assertEquals(alpha, run(grading, argb(200, 60, 50, alpha), lut) ushr 24)
        }
    }

    @Test
    fun pixelsOutsideTheRequestedRangeAreLeftAlone() {
        val grading = ColorGrading(curves = Curves(master = Curve.Identity.insert(500, 900)))
        val pixels = IntArray(6) { argb(100, 100, 100) }
        ColorGradePipeline(grading).process(pixels, offset = 2, count = 2)
        assertEquals(argb(100, 100, 100), pixels[1])
        assertTrue(red(pixels[2]) > 100 && red(pixels[3]) > 100)
        assertEquals(argb(100, 100, 100), pixels[4])
    }

    // ---- curves ----------------------------------------------------------------------

    @Test
    fun theMasterCurveMovesAllChannels() {
        val darker = ColorGrading(curves = Curves(master = Curve.Identity.insert(500, 300)))
        val out = run(darker, argb(128, 128, 128))
        assertTrue(red(out) < 90 && green(out) < 90 && blue(out) < 90)
        assertEquals(red(out), green(out))
        assertEquals(green(out), blue(out))
    }

    @Test
    fun aChannelCurveMovesOnlyItsChannel() {
        val grading = ColorGrading(curves = Curves(red = Curve.Identity.insert(500, 800)))
        val out = run(grading, argb(128, 128, 128))
        assertTrue(red(out) > 180)
        assertEquals(128, green(out))
        assertEquals(128, blue(out))
    }

    @Test
    fun blackAndWhitePointsCanBeMoved() {
        val grading = ColorGrading(curves = Curves(master = Curve(listOf(CurvePoint(0, 100), CurvePoint(1000, 900)))))
        near(25, red(run(grading, argb(0, 0, 0))))
        near(230, red(run(grading, argb(255, 255, 255))))
    }

    // ---- HSL -------------------------------------------------------------------------

    @Test
    fun removingRedSaturationGreysRedButNotBlue() {
        val grading = hsl(HslBand.RED, HslChannel.SATURATION, -100)
        val red = run(grading, argb(200, 50, 50))
        assertTrue("red should be grey: $red", abs(red(red) - green(red)) <= 2 && abs(green(red) - blue(red)) <= 2)
        sameColour(argb(50, 50, 200), run(grading, argb(50, 50, 200)))
    }

    @Test
    fun hueShiftMovesRedTowardOrange() {
        val out = run(hsl(HslBand.RED, HslChannel.HUE, 100), argb(200, 50, 50))
        assertEquals(30.0, hueOf(out), 4.0)
    }

    @Test
    fun hueShiftWrapsAroundZero() {
        val out = run(hsl(HslBand.RED, HslChannel.HUE, -100), argb(200, 50, 50))
        assertEquals(330.0, hueOf(out), 4.0)
    }

    @Test
    fun luminanceMinusDarkensOnlyThatHue() {
        val grading = hsl(HslBand.BLUE, HslChannel.LUMINANCE, -100)
        val blue = run(grading, argb(60, 60, 220))
        assertTrue(luma(blue) < luma(argb(60, 60, 220)) - 15)
        sameColour(argb(220, 60, 60), run(grading, argb(220, 60, 60)))
    }

    @Test
    fun bandsBlendSmoothlyAndOnlyTheCentredBandActsAtItsCentre() {
        val orange = argb(200, 100, 50) // hue 20, between red (0) and orange (30)
        val orangeCentre = argb(200, 125, 50) // hue 30
        // At the orange centre the red band has no say.
        sameColour(orangeCentre, run(hsl(HslBand.RED, HslChannel.SATURATION, -100), orangeCentre), 2)
        // ...and the orange band removes all colour there.
        val grey = run(hsl(HslBand.ORANGE, HslChannel.SATURATION, -100), orangeCentre)
        assertTrue(abs(red(grey) - blue(grey)) <= 3)
        // Between the two the effect varies continuously with hue.
        val sat = (0..60 step 5).map { h ->
            val out = run(hsl(HslBand.RED, HslChannel.SATURATION, -100), hueColour(h.toDouble()))
            red(out) - blue(out)
        }
        for ((a, b) in sat.zipWithNext()) assertTrue("jump $a -> $b", abs(a - b) <= 60)
        assertTrue(orange != 0)
    }

    private fun hueColour(h: Double): Int {
        val x = 1 - abs((h / 60) % 2 - 1)
        val (r, g, b) = when ((h / 60).toInt()) {
            0 -> Triple(1.0, x, 0.0)
            1 -> Triple(x, 1.0, 0.0)
            2 -> Triple(0.0, 1.0, x)
            3 -> Triple(0.0, x, 1.0)
            4 -> Triple(x, 0.0, 1.0)
            else -> Triple(1.0, 0.0, x)
        }
        return argb((r * 200 + 30).toInt(), (g * 200 + 30).toInt(), (b * 200 + 30).toInt())
    }

    @Test
    fun greyPixelsAreNotChangedByAnyHslValue() {
        val grading = ColorGrading(hsl = HslSettings(List(24) { 100 }))
        for (level in listOf(0, 40, 128, 200, 255)) {
            assertEquals(argb(level, level, level), run(grading, argb(level, level, level)))
        }
        val negative = ColorGrading(hsl = HslSettings(List(24) { -100 }))
        assertEquals(argb(90, 90, 90), run(negative, argb(90, 90, 90)))
    }

    // ---- colour balance ---------------------------------------------------------------

    @Test
    fun shadowBalanceActsOnDarkTonesAndLeavesHighlightsAlone() {
        val grading = ColorGrading(balance = ColorBalance(shadows = BalanceRange(cyanRed = 100), preserveLuminosity = false))
        val dark = run(grading, argb(30, 30, 30))
        assertTrue(red(dark) > 45 && red(dark) - green(dark) > 15)
        sameColour(argb(240, 240, 240), run(grading, argb(240, 240, 240)), 1)
    }

    @Test
    fun highlightBalanceActsOnBrightTonesAndLeavesShadowsAlone() {
        val grading = ColorGrading(balance = ColorBalance(highlights = BalanceRange(yellowBlue = 100), preserveLuminosity = false))
        val bright = run(grading, argb(180, 180, 180))
        assertTrue(blue(bright) > 200)
        sameColour(argb(15, 15, 15), run(grading, argb(15, 15, 15)), 1)
    }

    @Test
    fun preservingLuminosityKeepsBrightnessWhileTheColourMoves() {
        val keep = ColorGrading(balance = ColorBalance(midtones = BalanceRange(cyanRed = 100)))
        val loose = keep.copy(balance = keep.balance.copy(preserveLuminosity = false))
        val source = argb(120, 110, 100)
        val kept = run(keep, source)
        assertEquals(luma(source), luma(kept), 2.5)
        assertTrue(red(kept) - blue(kept) > red(source) - blue(source) + 20)
        assertTrue(abs(luma(run(loose, source)) - luma(source)) > 3)
    }

    @Test
    fun pureBlackStaysBlackWhenLuminosityIsPreserved() {
        val keep = ColorGrading(balance = ColorBalance(shadows = BalanceRange(100, 100, 100)))
        assertEquals(argb(0, 0, 0), run(keep, argb(0, 0, 0)))
    }

    @Test
    fun midtoneBalanceBarelyTouchesTheExtremes() {
        val grading = ColorGrading(balance = ColorBalance(midtones = BalanceRange(cyanRed = 100), preserveLuminosity = false))
        val mid = run(grading, argb(128, 128, 128))
        assertTrue(red(mid) - green(mid) > 25)
        assertTrue(red(run(grading, argb(0, 0, 0))) <= 3)
        assertTrue(red(run(grading, argb(255, 255, 255))) - 255 <= 0)
    }

    // ---- colour wheels ----------------------------------------------------------------

    @Test
    fun aGlobalWheelTintsEverythingWithoutChangingBrightness() {
        val grading = ColorGrading(wheels = ColorWheels(global = Wheel(hue = 0, saturation = 100)))
        val out = run(grading, argb(128, 128, 128))
        assertTrue(red(out) > 150 && green(out) < 125 && blue(out) < 125)
        assertEquals(128.0, luma(out), 3.0)
    }

    @Test
    fun theShadowWheelColoursDarkTonesOnly() {
        val grading = ColorGrading(wheels = ColorWheels(shadows = Wheel(hue = 240, saturation = 100)))
        val dark = run(grading, argb(20, 20, 20))
        assertTrue(blue(dark) > red(dark) + 20)
        sameColour(argb(235, 235, 235), run(grading, argb(235, 235, 235)), 1)
    }

    @Test
    fun theHighlightWheelColoursBrightTonesOnly() {
        val grading = ColorGrading(wheels = ColorWheels(highlights = Wheel(hue = 40, saturation = 100)))
        val bright = run(grading, argb(200, 200, 200))
        assertTrue(red(bright) > blue(bright) + 15)
        sameColour(argb(15, 15, 15), run(grading, argb(15, 15, 15)), 1)
    }

    @Test
    fun wheelLuminanceLiftsOrLowers() {
        val up = run(ColorGrading(wheels = ColorWheels(global = Wheel(luminance = 100))), argb(100, 100, 100))
        val down = run(ColorGrading(wheels = ColorWheels(global = Wheel(luminance = -100))), argb(100, 100, 100))
        near(164, red(up), 2)
        near(36, red(down), 2)
        assertEquals(red(up), blue(up))
    }

    @Test
    fun theHueOfAWheelPicksTheTintDirection() {
        for ((hue, check) in listOf<Pair<Int, (Int) -> Boolean>>(
            0 to { p -> red(p) > green(p) && red(p) > blue(p) },
            120 to { p -> green(p) > red(p) && green(p) > blue(p) },
            240 to { p -> blue(p) > red(p) && blue(p) > green(p) },
            60 to { p -> red(p) > blue(p) && green(p) > blue(p) },
            180 to { p -> green(p) > red(p) && blue(p) > red(p) },
            300 to { p -> red(p) > green(p) && blue(p) > green(p) },
        )) {
            val out = run(ColorGrading(wheels = ColorWheels(global = Wheel(hue, 80))), argb(128, 128, 128))
            assertTrue("hue $hue gave $out", check(out))
        }
    }

    // ---- LUT --------------------------------------------------------------------------

    @Test
    fun anIdentityLutChangesNothing() {
        val grading = ColorGrading(lut = LutSelection("id"))
        val lut = Lut3D.identity(9)
        val random = Random(3)
        repeat(300) {
            val p = argb(random.nextInt(256), random.nextInt(256), random.nextInt(256))
            sameColour(p, run(grading, p, lut), 1)
        }
    }

    @Test
    fun aMonoLutMakesGreyAndStrengthBlendsLinearly() {
        val lut = BuiltInLuts.lut("builtin:mono")!!
        val source = argb(220, 40, 40)
        val full = run(ColorGrading(lut = LutSelection("builtin:mono", 100)), source, lut)
        assertTrue(abs(red(full) - green(full)) <= 1 && abs(green(full) - blue(full)) <= 1)
        val half = run(ColorGrading(lut = LutSelection("builtin:mono", 50)), source, lut)
        near((red(source) + red(full)) / 2, red(half), 2)
        near((blue(source) + blue(full)) / 2, blue(half), 2)
        assertEquals(source, run(ColorGrading(lut = LutSelection("builtin:mono", 0)), source, lut))
    }

    // ---- everything together ----------------------------------------------------------

    @Test
    fun theLutIsAppliedAfterTheRestOfTheGrade() {
        // A mono LUT after a strong red wheel must still end up grey.
        val grading = ColorGrading(
            wheels = ColorWheels(global = Wheel(0, 100)),
            lut = LutSelection("builtin:mono"),
        )
        val out = run(grading, argb(128, 128, 128), BuiltInLuts.lut("builtin:mono"))
        assertTrue(abs(red(out) - blue(out)) <= 1)
    }

    @Test
    fun randomGradingsAlwaysProduceValidPixelsAndAreDeterministic() {
        val random = Random(99)
        val luts = BuiltInLuts.ids.map { BuiltInLuts.lut(it)!! }
        repeat(150) {
            var curves = Curves.None
            for (channel in CurveChannel.entries) {
                var curve = Curve.Identity
                repeat(random.nextInt(0, 5)) { curve = curve.insert(random.nextInt(1001), random.nextInt(1001)) }
                curve = curve.move(0, 0, random.nextInt(1001)).move(curve.points.lastIndex, 1000, random.nextInt(1001))
                curves = curves.with(channel, curve)
            }
            val grading = ColorGrading(
                hsl = HslSettings(List(24) { random.nextInt(-100, 101) }),
                curves = curves,
                wheels = ColorWheels(
                    Wheel(random.nextInt(360), random.nextInt(101), random.nextInt(-100, 101)),
                    Wheel(random.nextInt(360), random.nextInt(101), random.nextInt(-100, 101)),
                    Wheel(random.nextInt(360), random.nextInt(101), random.nextInt(-100, 101)),
                    Wheel(random.nextInt(360), random.nextInt(101), random.nextInt(-100, 101)),
                ),
                balance = ColorBalance(
                    BalanceRange(random.nextInt(-100, 101), random.nextInt(-100, 101), random.nextInt(-100, 101)),
                    BalanceRange(random.nextInt(-100, 101), random.nextInt(-100, 101), random.nextInt(-100, 101)),
                    BalanceRange(random.nextInt(-100, 101), random.nextInt(-100, 101), random.nextInt(-100, 101)),
                    random.nextBoolean(),
                ),
                lut = LutSelection(BuiltInLuts.ids[it % luts.size], random.nextInt(101)),
            )
            assertTrue(grading.isValid)
            val lut = luts[it % luts.size]
            val pixels = IntArray(200) { random.nextInt() }
            val first = pixels.copyOf().also { p -> ColorGradePipeline(grading, lut).process(p) }
            val second = pixels.copyOf().also { p -> ColorGradePipeline(grading, lut).process(p) }
            assertArrayEquals(first, second)
            for (i in pixels.indices) assertEquals(pixels[i] ushr 24, first[i] ushr 24)
        }
    }

    @Test
    fun severalThreadsCanShareOnePipeline() {
        val grading = ColorGrading(
            hsl = HslSettings.None.with(HslBand.GREEN, HslChannel.HUE, 60),
            curves = Curves(master = Curve.Identity.insert(400, 300)),
            wheels = ColorWheels(shadows = Wheel(200, 70)),
            lut = LutSelection("builtin:warm-film", 80),
        )
        val pipeline = ColorGradePipeline(grading, BuiltInLuts.lut("builtin:warm-film"))
        val random = Random(5)
        val source = IntArray(20_000) { random.nextInt() }
        val expected = source.copyOf().also { pipeline.process(it) }
        val results = Array(4) { source.copyOf() }
        val threads = results.map { array -> Thread { pipeline.process(array) } }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        for (r in results) assertArrayEquals(expected, r)
    }

    @Test
    fun theFullPipelineRunsAdjustmentsBeforeGrading() {
        val adjustments = Adjustments(exposure = 40, saturation = 30)
        val grading = ColorGrading(
            wheels = ColorWheels(global = Wheel(30, 50)),
            curves = Curves(master = Curve.Identity.insert(500, 600)),
        )
        val source = IntArray(50) { argb(it * 5, 255 - it * 4, 90 + it) }
        val manual = source.copyOf().also {
            AdjustmentPipeline(adjustments).process(it)
            ColorGradePipeline(grading).process(it)
        }
        val combined = source.copyOf().also { PixelPipeline(adjustments, grading).process(it) }
        assertArrayEquals(manual, combined)
        assertTrue(PixelPipeline().isIdentity)
        assertTrue(!PixelPipeline(adjustments).isIdentity)
        assertTrue(!PixelPipeline(grading = grading).isIdentity)
    }
}
