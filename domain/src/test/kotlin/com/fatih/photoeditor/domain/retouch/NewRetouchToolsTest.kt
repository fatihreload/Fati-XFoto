package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.adjust.TestImages
import com.fatih.photoeditor.domain.model.RetouchTool
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.BLUE
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.SKIN
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.luma
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.lumaVariance
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.noisy
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.op
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.surface
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewRetouchToolsTest {

    private val gradient: (Int, Int) -> Int = { x, _ ->
        val v = (x * 255 / 319).coerceIn(0, 255)
        TestImages.argb(v, v, v)
    }

    @Test
    fun brightenLiftsShadowsButNotTheCornersOutsideTheBrush() {
        val s = surface(320, 240) { _, _ -> TestImages.argb(40, 40, 40) }
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.BRIGHTEN, 0.5f, 0.5f))
        assertTrue(luma(s, 160, 120) > 55.0)
        assertEquals(before[0], s.pixels[0])
    }

    @Test
    fun brightenLeavesBrightAreasAlone() {
        val s = surface(320, 240) { _, _ -> TestImages.argb(250, 250, 250) }
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.BRIGHTEN, 0.5f, 0.5f))
        assertArrayEquals(before, s.pixels)
    }

    @Test
    fun skinToneLightensSkinAndLeavesBlueAlone() {
        val skin = surface(320, 240) { _, _ -> SKIN }
        RetouchRenderer.applyOp(skin, op(RetouchTool.SKIN_TONE, 0.5f, 0.5f))
        assertTrue(luma(skin, 160, 120) > TestImages.luma(SKIN))

        val blue = surface(320, 240) { _, _ -> BLUE }
        val before = blue.pixels.copyOf()
        RetouchRenderer.applyOp(blue, op(RetouchTool.SKIN_TONE, 0.5f, 0.5f))
        assertArrayEquals(before, blue.pixels)
    }

    @Test
    fun hairCalmsNoiseOnNonSkinColours() {
        val s = surface(320, 240, noisy(BLUE, 14))
        val before = lumaVariance(s, 160, 120, 20)
        RetouchRenderer.applyOp(s, op(RetouchTool.HAIR, 0.5f, 0.5f))
        val after = lumaVariance(s, 160, 120, 20)
        assertTrue("variance $before -> $after", after < before)
    }

    @Test
    fun hideFaceTurnsDetailIntoBlocks() {
        val s = surface(320, 240, noisy(SKIN, 14))
        val before = lumaVariance(s, 160, 120, 20)
        RetouchRenderer.applyOp(s, op(RetouchTool.HIDE_FACE, 0.5f, 0.5f))
        val after = lumaVariance(s, 160, 120, 20)
        assertTrue("variance $before -> $after", after < before * 0.5)
    }

    @Test
    fun shrinkAndGrowMovePixelsInsideTheBrushOnly() {
        for (tool in listOf(RetouchTool.SHRINK, RetouchTool.GROW)) {
            val s = surface(320, 240, gradient)
            val before = s.pixels.copyOf()
            RetouchRenderer.applyOp(s, op(tool, 0.5f, 0.5f))
            assertNotEquals("$tool", before[120 * 320 + 170], s.pixels[120 * 320 + 170])
            assertEquals("$tool centre", before[120 * 320 + 160], s.pixels[120 * 320 + 160])
            assertEquals("$tool corner", before[0], s.pixels[0])
            assertEquals("$tool far", before[120 * 320 + 250], s.pixels[120 * 320 + 250])
        }
    }

    @Test
    fun shrinkAndGrowPullInOppositeDirections() {
        val shrink = surface(320, 240, gradient)
        val grow = surface(320, 240, gradient)
        RetouchRenderer.applyOp(shrink, op(RetouchTool.SHRINK, 0.5f, 0.5f))
        RetouchRenderer.applyOp(grow, op(RetouchTool.GROW, 0.5f, 0.5f))
        // On a brightening ramp, pulling from further right gives lighter pixels than pulling from nearer.
        assertTrue(luma(shrink, 170, 120) > luma(grow, 170, 120))
    }

    @Test
    fun twirlTurnsPixelsAroundTheCentreInOppositeWays() {
        val diagonal: (Int, Int) -> Int = { x, y ->
            val v = ((x + y) * 255 / 559).coerceIn(0, 255)
            TestImages.argb(v, v, v)
        }
        val cw = surface(320, 240, diagonal)
        val ccw = surface(320, 240, diagonal)
        val before = cw.pixels.copyOf()
        RetouchRenderer.applyOp(cw, op(RetouchTool.TWIRL_CW, 0.5f, 0.5f))
        RetouchRenderer.applyOp(ccw, op(RetouchTool.TWIRL_CCW, 0.5f, 0.5f))
        assertNotEquals(before[120 * 320 + 175], cw.pixels[120 * 320 + 175])
        assertNotEquals(cw.pixels[120 * 320 + 175], ccw.pixels[120 * 320 + 175])
        assertEquals(before[0], cw.pixels[0])
    }

    @Test
    fun pushNeedsADirection() {
        val tap = surface(320, 240, gradient)
        val before = tap.pixels.copyOf()
        RetouchRenderer.applyOp(tap, op(RetouchTool.PUSH, 0.5f, 0.5f))
        assertArrayEquals(before, tap.pixels)
    }

    @Test
    fun restoreTakesAwayOnlyTheReshapingItTouches() {
        val shrink = RetouchOp.create(RetouchTool.SHRINK, listOf(RetouchPoint(0.3f, 0.5f)), 0.05f, 50)
        val smooth = RetouchOp.create(RetouchTool.SMOOTH, listOf(RetouchPoint(0.3f, 0.5f)), 0.05f, 50)
        val far = RetouchOp.create(RetouchTool.GROW, listOf(RetouchPoint(0.9f, 0.9f)), 0.05f, 50)
        val all = Retouch(listOf(shrink, smooth, far))
        val restored = all.withoutReshapeNear(listOf(RetouchPoint(0.3f, 0.5f)), 0.05f, 320, 240)
        assertEquals(listOf(smooth, far), restored.ops)
        assertEquals(all, all.withoutReshapeNear(listOf(RetouchPoint(0.6f, 0.1f)), 0.02f, 320, 240))
    }
}
