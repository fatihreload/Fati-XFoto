package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.adjust.TestImages
import com.fatih.photoeditor.domain.model.FaceRegion
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.BLUE
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.SKIN
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.lumaVariance
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.noisy
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.op
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.surface
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RetouchToolsTest {

    // ---- smoothing ------------------------------------------------------------------------

    @Test
    fun smoothingCutsTheNoiseOfSkin() {
        val s = surface(320, 240, noisy(SKIN, 14))
        val before = lumaVariance(s, 160, 120, 20)
        RetouchRenderer.applyOp(s, op(RetouchTool.SMOOTH, 0.5f, 0.5f, radius = 0.1f))
        val after = lumaVariance(s, 160, 120, 20)
        assertTrue("variance $before -> $after", after < before * 0.35)
    }

    @Test
    fun aGentlerStrengthSmoothsLess() {
        val full = surface(320, 240, noisy(SKIN, 14))
        val half = surface(320, 240, noisy(SKIN, 14))
        RetouchRenderer.applyOp(full, op(RetouchTool.SMOOTH, 0.5f, 0.5f, strength = 100))
        RetouchRenderer.applyOp(half, op(RetouchTool.SMOOTH, 0.5f, 0.5f, strength = 40))
        val vFull = lumaVariance(full, 160, 120, 20)
        val vHalf = lumaVariance(half, 160, 120, 20)
        val vNone = lumaVariance(surface(320, 240, noisy(SKIN, 14)), 160, 120, 20)
        assertTrue("$vFull < $vHalf < $vNone", vFull < vHalf && vHalf < vNone)
    }

    @Test
    fun smoothingAtStrengthZeroChangesNothing() {
        val s = surface(200, 150, noisy(SKIN, 14))
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.SMOOTH, 0.5f, 0.5f, strength = 0))
        assertArrayEquals(before, s.pixels)
    }

    @Test
    fun smoothingLeavesNonSkinAlone() {
        val s = surface(320, 240, noisy(BLUE, 14))
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.SMOOTH, 0.5f, 0.5f))
        assertArrayEquals(before, s.pixels)
    }

    @Test
    fun smoothingWorksOnDarkSkinToo() {
        val s = surface(320, 240, noisy(RetouchFixtures.DARK_SKIN, 12))
        val before = lumaVariance(s, 160, 120, 20)
        RetouchRenderer.applyOp(s, op(RetouchTool.SMOOTH, 0.5f, 0.5f))
        assertTrue(lumaVariance(s, 160, 120, 20) < before * 0.5)
    }

    @Test
    fun smoothingKeepsAStrongEdgeInsideSkin() {
        val light = SKIN
        val dark = TestImages.argb(150, 100, 80)
        val s = surface(320, 240) { x, y ->
            val base = if (x < 160) light else dark
            noisy(base, 6)(x, y)
        }
        val contrastBefore = RetouchFixtures.meanLuma(s, 140, 100, 156, 140) - RetouchFixtures.meanLuma(s, 164, 100, 180, 140)
        RetouchRenderer.applyOp(s, op(RetouchTool.SMOOTH, 0.5f, 0.5f, radius = 0.1f))
        val contrastAfter = RetouchFixtures.meanLuma(s, 140, 100, 156, 140) - RetouchFixtures.meanLuma(s, 164, 100, 180, 140)
        assertTrue("edge $contrastBefore -> $contrastAfter", contrastAfter > contrastBefore * 0.85)
    }

    // ---- wrinkles -------------------------------------------------------------------------

    @Test
    fun wrinkleToolLiftsFineDarkLinesOnSkin() {
        val s = surface(320, 240) { x, y ->
            val line = y == 120 && x in 60..260
            val base = noisy(SKIN, 2)(x, y)
            if (line) TestImages.argb(
                TestImages.red(base) - 24, TestImages.green(base) - 24, TestImages.blue(base) - 24,
            ) else base
        }
        val skinLevel = RetouchFixtures.meanLuma(s, 100, 100, 220, 110)
        val before = skinLevel - RetouchFixtures.meanLuma(s, 100, 120, 220, 121)
        RetouchRenderer.applyOp(
            s,
            RetouchOp.create(
                RetouchTool.WRINKLE,
                listOf(RetouchPoint(0.3f, 0.5f), RetouchPoint(0.75f, 0.5f)),
                0.06f, 100,
            ),
        )
        val after = skinLevel - RetouchFixtures.meanLuma(s, 100, 120, 220, 121)
        assertTrue("line depth $before -> $after", after < before * 0.5)
    }

    @Test
    fun wrinkleToolKeepsStrongDarkFeaturesLikeBrows() {
        val s = surface(320, 240) { x, y ->
            val brow = y == 120 && x in 60..260
            if (brow) TestImages.argb(40, 30, 25) else noisy(SKIN, 2)(x, y)
        }
        val skinLevel = RetouchFixtures.meanLuma(s, 100, 100, 220, 110)
        val before = skinLevel - RetouchFixtures.meanLuma(s, 100, 120, 220, 121)
        RetouchRenderer.applyOp(
            s,
            RetouchOp.create(
                RetouchTool.WRINKLE,
                listOf(RetouchPoint(0.3f, 0.5f), RetouchPoint(0.75f, 0.5f)),
                0.06f, 100,
            ),
        )
        val after = skinLevel - RetouchFixtures.meanLuma(s, 100, 120, 220, 121)
        assertTrue("brow depth $before -> $after", after > before * 0.8)
    }

    // ---- teeth ----------------------------------------------------------------------------

    private val teeth = TestImages.argb(225, 200, 140)
    private val lips = TestImages.argb(190, 60, 70)

    private fun mouth() = surface(200, 120) { x, y ->
        when {
            x < 70 -> teeth
            x < 140 -> lips
            else -> SKIN
        }
    }

    @Test
    fun yellowTeethBecomeWhiterAndBrighter() {
        val s = mouth()
        val l0 = TestImages.luma(teeth)
        val sat0 = RetouchFixtures.saturation(teeth)
        RetouchRenderer.applyOp(s, RetouchOp.create(RetouchTool.TEETH, listOf(RetouchPoint(0.3f, 0.5f), RetouchPoint(0.7f, 0.5f)), 0.2f, 100))
        val p = s.pixels[60 * 200 + 50]
        assertTrue("brighter", TestImages.luma(p) > l0 + 8)
        assertTrue("less saturated ${RetouchFixtures.saturation(p)} vs $sat0", RetouchFixtures.saturation(p) < sat0 * 0.4)
    }

    @Test
    fun lipsAndSkinStayUnderTheTeethBrush() {
        val s = mouth()
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, RetouchOp.create(RetouchTool.TEETH, listOf(RetouchPoint(0.1f, 0.5f), RetouchPoint(0.9f, 0.5f)), 0.2f, 100))
        for (y in 0 until 120) for (x in 70 until 200) {
            assertEquals("pixel $x,$y", before[y * 200 + x], s.pixels[y * 200 + x])
        }
    }

    @Test
    fun theTeethToolDoesMoreAtHigherStrength() {
        val a = mouth()
        val b = mouth()
        RetouchRenderer.applyOp(a, op(RetouchTool.TEETH, 0.2f, 0.5f, radius = 0.1f, strength = 30))
        RetouchRenderer.applyOp(b, op(RetouchTool.TEETH, 0.2f, 0.5f, radius = 0.1f, strength = 100))
        val i = 60 * 200 + 40
        assertTrue(TestImages.luma(b.pixels[i]) > TestImages.luma(a.pixels[i]))
        assertTrue(RetouchFixtures.saturation(b.pixels[i]) < RetouchFixtures.saturation(a.pixels[i]))
    }

    // ---- eyes -----------------------------------------------------------------------------

    private fun eye() = surface(240, 160) { x, y ->
        val dx = x - 120
        val dy = y - 80
        val d = kotlin.math.sqrt((dx * dx + dy * dy).toDouble())
        when {
            d < 10 -> TestImages.argb(25, 20, 20)
            d < 26 -> {
                // Iris: brown with fine radial detail.
                val v = (110 + 30 * kotlin.math.sin(Math.atan2(dy.toDouble(), dx.toDouble()) * 9)).toInt()
                TestImages.argb(v, v * 2 / 3, v / 3)
            }
            d < 60 -> TestImages.argb(236, 222, 220)
            else -> SKIN
        }
    }

    @Test
    fun theEyeToolAddsDetailToTheIris() {
        val s = eye()
        val before = lumaVariance(s, 120, 80, 24)
        RetouchRenderer.applyOp(s, op(RetouchTool.EYES, 0.5f, 0.5f, radius = 0.12f))
        assertTrue("variance $before -> ${lumaVariance(s, 120, 80, 24)}", lumaVariance(s, 120, 80, 24) > before * 1.15)
    }

    @Test
    fun theEyeToolWhitensTheWhites() {
        val s = eye()
        val spot = 80 * 240 + 120 + 40
        val before = s.pixels[spot]
        RetouchRenderer.applyOp(s, op(RetouchTool.EYES, 0.5f, 0.5f, radius = 0.12f))
        val after = s.pixels[spot]
        assertTrue(TestImages.luma(after) >= TestImages.luma(before))
        assertTrue(RetouchFixtures.saturation(after) <= RetouchFixtures.saturation(before))
    }

    @Test
    fun theEyeToolAtZeroStrengthChangesNothing() {
        val s = eye()
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.EYES, 0.5f, 0.5f, strength = 0))
        assertArrayEquals(before, s.pixels)
    }

    // ---- acne -----------------------------------------------------------------------------

    private val redSpot = TestImages.argb(205, 105, 100)
    private val flush = TestImages.argb(222, 140, 128)

    private fun redness(p: Int) = TestImages.red(p) - TestImages.green(p)

    private fun acneFace(): ArraySurface = surface(400, 300) { x, y ->
        val spots = listOf(100 to 100, 160 to 150, 230 to 110, 120 to 200)
        val inSpot = spots.any { (sx, sy) -> (x - sx) * (x - sx) + (y - sy) * (y - sy) <= 9 }
        val inFlush = (x - 320) * (x - 320) + (y - 200) * (y - 200) <= 40 * 40
        when {
            inSpot -> redSpot
            inFlush -> flush
            else -> noisy(SKIN, 3)(x, y)
        }
    }

    @Test
    fun smallRedSpotsAreRemoved() {
        val s = acneFace()
        val skinRed = redness(SKIN)
        for ((sx, sy) in listOf(100 to 100, 160 to 150, 230 to 110, 120 to 200)) {
            assertTrue(redness(s.pixels[sy * 400 + sx]) > skinRed + 40)
        }
        RetouchRenderer.applyOp(
            s,
            RetouchOp.create(
                RetouchTool.ACNE,
                listOf(RetouchPoint(0.2f, 0.3f), RetouchPoint(0.6f, 0.45f), RetouchPoint(0.3f, 0.7f)),
                0.14f, 100,
            ),
        )
        for ((sx, sy) in listOf(100 to 100, 160 to 150, 230 to 110, 120 to 200)) {
            val after = redness(s.pixels[sy * 400 + sx])
            assertTrue("spot at $sx,$sy: redness $after (skin $skinRed)", after < skinRed + 12)
        }
    }

    @Test
    fun aBigRedAreaIsNotASpot() {
        val s = acneFace()
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.ACNE, 0.8f, 0.67f, radius = 0.14f))
        val centre = 200 * 400 + 320
        assertEquals(before[centre], s.pixels[centre])
        assertTrue(
            "flush kept: ${redness(before[centre])} -> ${redness(s.pixels[centre])}",
            redness(s.pixels[centre]) > redness(before[centre]) - 4,
        )
    }

    @Test
    fun acneRemovalLeavesSkinAroundSpotsTheSame() {
        val s = acneFace()
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.ACNE, 0.25f, 0.33f, radius = 0.14f))
        // Far from every spot (and from the brush) nothing changes.
        for (y in 250 until 300) for (x in 0 until 100) assertEquals(before[y * 400 + x], s.pixels[y * 400 + x])
        // Away from the spot the skin is the same to within a few levels.
        var worst = 0
        for (y in 60..140) for (x in 60..140) {
            if ((x - 100) * (x - 100) + (y - 100) * (y - 100) > 12 * 12) {
                worst = maxOf(worst, abs(TestImages.red(before[y * 400 + x]) - TestImages.red(s.pixels[y * 400 + x])))
            }
        }
        assertTrue("worst change next to a spot: $worst", worst <= 6)
    }

    @Test
    fun acneRemovalOnPlainSkinChangesNothing() {
        val s = surface(300, 200, noisy(SKIN, 3))
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.ACNE, 0.5f, 0.5f, radius = 0.14f))
        assertArrayEquals(before, s.pixels)
    }

    // ---- the face pass --------------------------------------------------------------------

    private val face = FaceRegion(0.5f, 0.5f, 0.3f, 0.4f)

    private fun faceOp(strength: Int = 100) =
        RetouchOp.create(RetouchTool.FACE, emptyList(), 0.05f, strength, faces = listOf(face))

    @Test
    fun theFacePassSmoothsInsideTheFace() {
        val s = surface(300, 300, noisy(SKIN, 14))
        val before = lumaVariance(s, 150, 150, 40)
        RetouchRenderer.applyOp(s, faceOp())
        assertTrue(lumaVariance(s, 150, 150, 40) < before * 0.4)
    }

    @Test
    fun theFacePassLeavesEverythingOutsideTheFace() {
        val s = surface(300, 300, noisy(SKIN, 14))
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, faceOp())
        for (y in 0 until 300) for (x in 0 until 300) {
            val nx = (x + 0.5f) / 300f - 0.5f
            val ny = (y + 0.5f) / 300f - 0.5f
            if ((nx / 0.3f) * (nx / 0.3f) + (ny / 0.4f) * (ny / 0.4f) >= 1f) {
                assertEquals("pixel $x,$y", before[y * 300 + x], s.pixels[y * 300 + x])
            }
        }
    }

    @Test
    fun theFacePassKeepsEyesAndHairColourSeparate() {
        val dark = TestImages.argb(30, 28, 26)
        val s = surface(300, 300) { x, y ->
            if ((x - 130) * (x - 130) + (y - 120) * (y - 120) <= 100) dark else noisy(SKIN, 10)(x, y)
        }
        RetouchRenderer.applyOp(s, faceOp())
        assertEquals(dark, s.pixels[120 * 300 + 130])
    }

    @Test
    fun severalFacesAreEachRetouched() {
        val s = surface(400, 200, noisy(SKIN, 14))
        val op = RetouchOp.create(
            RetouchTool.FACE, emptyList(), 0.05f, 100,
            faces = listOf(FaceRegion(0.25f, 0.5f, 0.15f, 0.35f), FaceRegion(0.75f, 0.5f, 0.15f, 0.35f)),
        )
        val a = lumaVariance(s, 100, 100, 25)
        val b = lumaVariance(s, 300, 100, 25)
        RetouchRenderer.applyOp(s, op)
        assertTrue(lumaVariance(s, 100, 100, 25) < a * 0.5)
        assertTrue(lumaVariance(s, 300, 100, 25) < b * 0.5)
        assertFalse(lumaVariance(s, 200, 100, 10) == 0.0)
    }
}
