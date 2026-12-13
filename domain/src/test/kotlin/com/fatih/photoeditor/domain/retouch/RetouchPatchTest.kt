package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.adjust.TestImages
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.SKIN
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.meanLuma
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.noisy
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.op
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

class RetouchPatchTest {

    /** Every pixel different, so a copy can be told from anything else. */
    private fun unique(w: Int, h: Int): ArraySurface {
        val random = Random(5)
        return ArraySurface(w, h, IntArray(w * h) { TestImages.argb(random.nextInt(256), random.nextInt(256), random.nextInt(256)) })
    }

    // ---- clone ----------------------------------------------------------------------------

    @Test
    fun theCloneStampCopiesTheSourceExactlyAtFullStrength() {
        val s = unique(200, 100)
        val original = s.pixels.copyOf()
        // 0.25 of 200 pixels is 50 pixels to the right.
        RetouchRenderer.applyOp(s, op(RetouchTool.CLONE, 0.3f, 0.5f, radius = 0.08f, offsetX = 0.25f))
        val cx = 60
        val cy = 50
        for (dy in -5..5) for (dx in -5..5) {
            // inside half the radius (8 pixels) the copy is complete
            val x = cx + dx
            val y = cy + dy
            assertEquals("at $x,$y", original[y * 200 + x + 50], s.pixels[y * 200 + x])
        }
    }

    @Test
    fun theCloneStampLeavesTheSourceAndEverythingFarAway() {
        val s = unique(200, 100)
        val original = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.CLONE, 0.3f, 0.5f, radius = 0.08f, offsetX = 0.25f))
        // The source (around x = 110) is untouched.
        for (y in 40..60) for (x in 100..120) assertEquals(original[y * 200 + x], s.pixels[y * 200 + x])
        // Outside the brush nothing moved.
        for (y in 0 until 100) for (x in 0 until 200) {
            if (hypot((x + 0.5 - 60), (y + 0.5 - 50)) > 17) assertEquals("at $x,$y", original[y * 200 + x], s.pixels[y * 200 + x])
        }
    }

    @Test
    fun halfStrengthMixesCopyAndOriginal() {
        val s = unique(200, 100)
        val original = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.CLONE, 0.3f, 0.5f, radius = 0.08f, strength = 50, offsetX = 0.25f))
        val i = 50 * 200 + 60
        val expected = (TestImages.red(original[i]) + TestImages.red(original[i + 50])) / 2.0
        assertEquals(expected, TestImages.red(s.pixels[i]).toDouble(), 1.0)
    }

    @Test
    fun aSourceBeyondTheEdgeUsesTheEdgePixels() {
        val s = surface(100, 100) { x, y -> TestImages.argb(x * 2, y * 2, 100) }
        RetouchRenderer.applyOp(s, op(RetouchTool.CLONE, 0.9f, 0.5f, radius = 0.1f, offsetX = 0.5f))
        // Everything it copied came from the last column.
        val p = s.pixels[50 * 100 + 90]
        assertEquals(TestImages.red(TestImages.argb(99 * 2, 0, 0)), TestImages.red(p))
    }

    @Test
    fun aStrokeCopiesAlongTheWholeLine() {
        val s = unique(300, 100)
        val original = s.pixels.copyOf()
        val stroke = RetouchOp.create(
            RetouchTool.CLONE,
            listOf(RetouchPoint(0.1f, 0.3f), RetouchPoint(0.3f, 0.3f)),
            0.05f, 100, offsetY = 0.4f,
        )
        RetouchRenderer.applyOp(s, stroke)
        // 0.4 of 100 pixels is 40 pixels down; along the line from x = 30 to x = 90.
        for (x in 40..80 step 10) assertEquals(original[70 * 300 + x], s.pixels[30 * 300 + x])
    }

    // ---- heal -----------------------------------------------------------------------------

    private fun ramp(w: Int, h: Int, noise: Int = 3): ArraySurface =
        surface(w, h) { x, y ->
            val v = (60 + 140 * x / (w - 1f)).toInt()
            val d = (RetouchFixtures.noise(x, y) * noise).toInt()
            TestImages.argb((v + d).coerceIn(0, 255), (v + d).coerceIn(0, 255), (v + d).coerceIn(0, 255))
        }

    /** How different the part of the brush that is fully applied is from the ring just outside it. */
    private fun seam(s: ArraySurface, cx: Double, cy: Double, r: Double): Double {
        var inside = 0.0; var ni = 0
        var outside = 0.0; var no = 0
        for (y in 0 until s.height) for (x in 0 until s.width) {
            val d = hypot(x + 0.5 - cx, y + 0.5 - cy)
            if (d in 0.2 * r..0.45 * r) { inside += TestImages.luma(s.pixels[y * s.width + x]); ni++ }
            if (d in 1.1 * r..1.25 * r) { outside += TestImages.luma(s.pixels[y * s.width + x]); no++ }
        }
        return abs(inside / ni - outside / no)
    }

    @Test
    fun healingBlendsTheSourceIntoItsSurroundingsWhereCloningLeavesASeam() {
        val cloned = ramp(300, 200)
        val healed = ramp(300, 200)
        // The source is a brighter part of the ramp.
        RetouchRenderer.applyOp(cloned, op(RetouchTool.CLONE, 0.3f, 0.5f, radius = 0.1f, offsetX = 0.4f))
        RetouchRenderer.applyOp(healed, op(RetouchTool.HEAL, 0.3f, 0.5f, radius = 0.1f, offsetX = 0.4f))
        val r = 0.1 * 300
        val clone = seam(cloned, 90.0, 100.0, r)
        val heal = seam(healed, 90.0, 100.0, r)
        assertTrue("clone seam $clone, heal seam $heal", clone > 20 && heal < 8)
    }

    @Test
    fun healingKeepsTheTextureOfTheSource() {
        val s = surface(300, 200) { x, y ->
            val stripe = if ((x / 4) % 2 == 0) 40 else 0
            TestImages.argb(100 + stripe + x / 6, 100 + stripe + x / 6, 100 + stripe + x / 6)
        }
        val original = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.HEAL, 0.3f, 0.5f, radius = 0.08f, offsetX = 0.4f))
        // Inside the patch the stripes of the source are still there: the sign of the neighbour
        // difference is the same as in the source.
        var agree = 0
        var total = 0
        val cy = 100
        for (x in 78..100) {
            val a = TestImages.red(s.pixels[cy * 300 + x]) - TestImages.red(s.pixels[cy * 300 + x + 1])
            val b = TestImages.red(original[cy * 300 + x + 120]) - TestImages.red(original[cy * 300 + x + 121])
            if (b != 0) { total++; if (a != 0 && (a > 0) == (b > 0)) agree++ }
        }
        assertTrue("stripes kept in $agree of $total", total > 0 && agree >= total * 0.8)
    }

    @Test
    fun healingAtStrengthZeroChangesNothing() {
        val s = ramp(200, 100)
        val before = s.pixels.copyOf()
        RetouchRenderer.applyOp(s, op(RetouchTool.HEAL, 0.3f, 0.5f, strength = 0, offsetX = 0.4f))
        assertEquals(before.toList(), s.pixels.toList())
    }

    @Test
    fun healingAPhotoWhereTheBrushCoversEverythingStillWorks() {
        val s = ramp(60, 40)
        RetouchRenderer.applyOp(s, op(RetouchTool.HEAL, 0.5f, 0.5f, radius = 0.15f, offsetX = 0.3f))
        assertTrue(s.pixels.all { (it ushr 24) == 255 })
    }

    // ---- blemish and eraser (with the source finder) -------------------------------------

    private fun skinWithSpot(): ArraySurface = surface(400, 300) { x, y ->
        if ((x - 200) * (x - 200) + (y - 150) * (y - 150) <= 25) TestImages.argb(120, 60, 50)
        else noisy(SKIN, 4)(x, y)
    }

    @Test
    fun theBlemishToolPaintsOverASpotWithSkin() {
        val s = skinWithSpot()
        val points = listOf(RetouchPoint(0.5f, 0.5f))
        val offset = HealSourceFinder.find(s, points, 0.02f)
        RetouchRenderer.applyOp(s, RetouchOp.create(RetouchTool.BLEMISH, points, 0.02f, 100, offset.x, offset.y))
        val centre = meanLuma(s, 197, 147, 204, 154)
        val skin = TestImages.luma(SKIN)
        assertTrue("centre $centre vs skin $skin", abs(centre - skin) < 8)
    }

    @Test
    fun theFinderNeverPicksTheBlemishItself() {
        val s = skinWithSpot()
        val offset = HealSourceFinder.find(s, listOf(RetouchPoint(0.5f, 0.5f)), 0.02f)
        val distance = hypot(offset.x * 400.0, offset.y * 300.0)
        assertTrue("distance $distance", distance >= 2.2 * 0.02 * 400)
        assertTrue(offset.x != 0f || offset.y != 0f)
    }

    @Test
    fun theFinderAvoidsEdgesAndDetail() {
        // Skin everywhere, but a band of black and white stripes to the right of the blemish.
        val s = surface(400, 300) { x, y ->
            when {
                (x - 150) * (x - 150) + (y - 150) * (y - 150) <= 25 -> TestImages.argb(120, 60, 50)
                x in 200..260 -> if ((x / 3) % 2 == 0) TestImages.argb(0, 0, 0) else TestImages.argb(255, 255, 255)
                else -> noisy(SKIN, 3)(x, y)
            }
        }
        val points = listOf(RetouchPoint(0.375f, 0.5f))
        val o = HealSourceFinder.find(s, points, 0.02f)
        val sx = 150 + o.x * 400
        assertTrue("source at x=$sx is on the stripes", sx !in 190.0..270.0)
    }

    @Test
    fun theFinderStaysInsideThePhotoNextToAnEdge() {
        val s = surface(300, 200, noisy(SKIN, 3))
        for (p in listOf(RetouchPoint(0.02f, 0.02f), RetouchPoint(0.98f, 0.98f), RetouchPoint(0.5f, 0.99f))) {
            val o = HealSourceFinder.find(s, listOf(p), 0.03f)
            val sx = p.x * 300 + o.x * 300
            val sy = p.y * 200 + o.y * 200
            assertTrue("source $sx,$sy for $p", sx in 0.0..300.0 && sy in 0.0..200.0)
        }
    }

    @Test
    fun theFinderAnswerIsAlwaysAValidOffset() {
        for ((w, h) in listOf(1 to 1, 3 to 2, 10 to 10, 50 to 20)) {
            val s = surface(w, h, noisy(SKIN, 3))
            val o = HealSourceFinder.find(s, listOf(RetouchPoint(0.5f, 0.5f)), 0.1f)
            RetouchOp.create(RetouchTool.BLEMISH, listOf(RetouchPoint(0.5f, 0.5f)), 0.1f, 100, o.x, o.y)
        }
    }

    @Test
    fun theFinderGivesTheSameAnswerEveryTime() {
        val s = skinWithSpot()
        val a = HealSourceFinder.find(s, listOf(RetouchPoint(0.5f, 0.5f)), 0.02f)
        val b = HealSourceFinder.find(s, listOf(RetouchPoint(0.5f, 0.5f)), 0.02f)
        assertEquals(a, b)
    }

    @Test
    fun theEraserRemovesAnObjectFromABackground() {
        val s = surface(400, 300) { x, y ->
            if (x in 180..220 && y in 130..170) TestImages.argb(200, 30, 30) else noisy(TestImages.argb(90, 130, 80), 5)(x, y)
        }
        val stroke = listOf(RetouchPoint(0.47f, 0.5f), RetouchPoint(0.53f, 0.5f))
        val o = HealSourceFinder.find(s, stroke, 0.07f)
        RetouchRenderer.applyOp(s, RetouchOp.create(RetouchTool.ERASER, stroke, 0.07f, 100, o.x, o.y))
        val p = s.pixels[150 * 400 + 200]
        assertTrue(
            "object left: ${TestImages.red(p)},${TestImages.green(p)},${TestImages.blue(p)}",
            abs(TestImages.red(p) - 90) < 20 && abs(TestImages.green(p) - 130) < 20,
        )
        // ... and the corner of the object, covered by the brush, is gone too.
        val c = s.pixels[135 * 400 + 185]
        assertNotEquals(TestImages.argb(200, 30, 30), c)
    }

    @Test
    fun theEraserAtHalfStrengthLeavesHalfOfTheObject() {
        val s = surface(400, 300) { x, y ->
            if (x in 180..220 && y in 130..170) TestImages.argb(200, 30, 30) else TestImages.argb(90, 130, 80)
        }
        val stroke = listOf(RetouchPoint(0.5f, 0.5f))
        val o = HealSourceFinder.find(s, stroke, 0.07f)
        RetouchRenderer.applyOp(s, RetouchOp.create(RetouchTool.ERASER, stroke, 0.07f, 50, o.x, o.y))
        val red = TestImages.red(s.pixels[150 * 400 + 200])
        assertTrue("red $red", red in 120..170)
    }
}
