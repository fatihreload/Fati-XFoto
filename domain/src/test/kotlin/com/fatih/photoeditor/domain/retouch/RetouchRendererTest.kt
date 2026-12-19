package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.adjust.TestImages
import com.fatih.photoeditor.domain.model.FaceRegion
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.SKIN
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.lumaVariance
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.maxChannelDiff
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.meanAbsDiff
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.noisy
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.op
import com.fatih.photoeditor.domain.retouch.RetouchFixtures.surface
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.sin

class RetouchRendererTest {

    private fun everyTool(x: Float, y: Float, radius: Float = 0.1f): List<RetouchOp> = RetouchTool.entries.map { tool ->
        when {
            tool == RetouchTool.FACE -> RetouchOp.create(
                tool, emptyList(), radius, 100, faces = listOf(FaceRegion(x, y, 0.2f, 0.25f)),
            )
            tool.usesSource -> op(tool, x, y, radius, offsetX = 0.2f, offsetY = 0.05f)
            else -> op(tool, x, y, radius)
        }
    }

    private fun faceLike(w: Int = 240, h: Int = 180) = surface(w, h) { x, y ->
        val teeth = (x - w / 2) in -20..20 && (y - h * 6 / 10) in -4..4
        if (teeth) TestImages.argb(225, 200, 140) else noisy(SKIN, 8)(x, y)
    }

    // ---- what changes and what does not ---------------------------------------------------

    @Test
    fun nothingOutsideTheBrushChanges() {
        for (o in everyTool(0.5f, 0.5f, 0.08f)) {
            val s = faceLike()
            val before = s.pixels.copyOf()
            RetouchRenderer.applyOp(s, o)
            val limit = if (o.tool == RetouchTool.FACE) 0.0 else 0.08 * 240
            for (y in 0 until s.height) for (x in 0 until s.width) {
                val outside = if (o.tool == RetouchTool.FACE) {
                    val nx = (x + 0.5) / 240 - 0.5
                    val ny = (y + 0.5) / 180 - 0.5
                    (nx / 0.2) * (nx / 0.2) + (ny / 0.25) * (ny / 0.25) >= 1.0
                } else {
                    hypot(x + 0.5 - 120, y + 0.5 - 90) > limit + 0.5
                }
                if (outside && before[y * 240 + x] != s.pixels[y * 240 + x]) {
                    fail("${o.tool} changed $x,$y outside its brush")
                }
            }
        }
    }

    @Test
    fun alphaIsNeverTouched() {
        for (o in everyTool(0.5f, 0.5f)) {
            val s = surface(240, 180) { x, y ->
                val base = noisy(SKIN, 8)(x, y)
                (base and 0x00FFFFFF) or (((x * 3 + y) % 200 + 20) shl 24)
            }
            val alpha = IntArray(s.pixels.size) { s.pixels[it] ushr 24 }
            RetouchRenderer.applyOp(s, o)
            for (i in s.pixels.indices) assertEquals("${o.tool} at $i", alpha[i], s.pixels[i] ushr 24)
        }
    }

    @Test
    fun noToolEverFailsOnTinyPhotosOrAtTheCorners() {
        for ((w, h) in listOf(1 to 1, 2 to 3, 5 to 5, 17 to 9, 64 to 2)) {
            for (point in listOf(0f to 0f, 1f to 1f, 0f to 1f, 0.5f to 0.5f)) {
                for (o in everyTool(point.first, point.second)) {
                    val s = surface(w, h, noisy(SKIN, 20))
                    RetouchRenderer.applyOp(s, o)
                    assertEquals(w * h, s.pixels.size)
                }
            }
        }
    }

    @Test
    fun pixelsStayInRangeOnTheHarshestInput() {
        for (o in everyTool(0.5f, 0.5f)) {
            val random = TestImages.random(120, 90)
            val s = ArraySurface(120, 90, random.copyOf())
            RetouchRenderer.applyOp(s, o)
            // Ints cannot leave 0..255 per channel by construction; what matters is that nothing threw
            // and that the alpha stayed.
            for (i in random.indices) assertEquals(random[i] ushr 24, s.pixels[i] ushr 24)
        }
    }

    @Test
    fun theSameStepOnTheSamePhotoGivesTheSamePicture() {
        for (o in everyTool(0.5f, 0.5f)) {
            val a = faceLike()
            val b = faceLike()
            RetouchRenderer.applyOp(a, o)
            RetouchRenderer.applyOp(b, o)
            assertArrayEquals("${o.tool}", a.pixels, b.pixels)
        }
    }

    @Test
    fun laterStepsSeeEarlierOnes() {
        val once = faceLike()
        val twice = faceLike()
        val smooth = op(RetouchTool.SMOOTH, 0.5f, 0.3f, radius = 0.12f)
        RetouchRenderer.apply(once, Retouch(listOf(smooth)))
        RetouchRenderer.apply(twice, Retouch(listOf(smooth, smooth)))
        assertTrue(lumaVariance(twice, 120, 54, 15) < lumaVariance(once, 120, 54, 15))
    }

    @Test
    fun anEmptyRetouchLeavesThePhotoAsItWas() {
        val s = faceLike()
        val before = s.pixels.copyOf()
        RetouchRenderer.apply(s, Retouch.None)
        assertArrayEquals(before, s.pixels)
    }

    @Test
    fun aLongStrokeAcrossTheWholePhotoIsRetouchedWithoutGaps() {
        val s = surface(1200, 800, noisy(SKIN, 14))
        val before = lumaVariance(s, 600, 400, 12)
        val stroke = RetouchOp.create(
            RetouchTool.SMOOTH,
            listOf(RetouchPoint(0.05f, 0.1f), RetouchPoint(0.95f, 0.9f)),
            0.03f, 100,
        )
        RetouchRenderer.applyOp(s, stroke)
        // Every point along the diagonal was smoothed, including the middle of every piece.
        for (t in listOf(0.1f, 0.25f, 0.4f, 0.5f, 0.6f, 0.75f, 0.9f)) {
            val x = ((0.05f + 0.9f * t) * 1200).toInt()
            val y = ((0.1f + 0.8f * t) * 800).toInt()
            assertTrue("at t=$t", lumaVariance(s, x, y, 12) < before * 0.5)
        }
    }

    @Test
    fun cancellingStopsTheWork() {
        val s = faceLike()
        val stroke = RetouchOp.create(
            RetouchTool.SMOOTH,
            listOf(RetouchPoint(0.1f, 0.1f), RetouchPoint(0.9f, 0.9f)),
            0.05f, 100,
        )
        var calls = 0
        try {
            RetouchRenderer.applyOp(s, stroke, checkCancelled = { if (++calls > 1) throw IllegalStateException("stop") })
            fail("expected the work to stop")
        } catch (e: IllegalStateException) {
            assertEquals("stop", e.message)
        }
    }

    // ---- bands ----------------------------------------------------------------------------

    @Test
    fun cuttingAFaceIntoBandsGivesTheSamePictureAsDoingItInOneGo() {
        val face = RetouchOp.create(
            RetouchTool.FACE, emptyList(), 0.05f, 90,
            faces = listOf(FaceRegion(0.5f, 0.5f, 0.4f, 0.45f)),
        )
        val whole = surface(300, 220, noisy(SKIN, 12))
        val banded = surface(300, 220, noisy(SKIN, 12))
        RetouchRenderer.applyOp(whole, face, piecePixels = Int.MAX_VALUE / 4)
        RetouchRenderer.applyOp(banded, face, piecePixels = 12_000)
        assertTrue("worst difference ${maxChannelDiff(whole.pixels, banded.pixels)}", maxChannelDiff(whole.pixels, banded.pixels) <= 1)
    }

    // ---- the same picture at any size -----------------------------------------------------

    /**
     * A scene made of formulas, so it can be drawn at any resolution: skin with fine texture, a thin
     * dark line, a small red spot, yellow teeth and an eye-like ring.
     */
    private fun scene(w: Int, h: Int, plain: Boolean = false): ArraySurface = surface(w, h) { x, y ->
        val u = (x + 0.5f) / w
        val v = (y + 0.5f) / h
        val slow = (8 * sin(5.0 * u) * sin(4.0 * v)).toInt()
        val fine = if (!plain) (7 * sin(2 * Math.PI * 70 * u) * sin(2 * Math.PI * 70 * v)).toInt() else 0
        val shade = slow + fine
        val spot = !plain && hypot(u - 0.44f, v - 0.44f) < 0.006f
        val line = kotlin.math.abs(v - 0.56f) < 0.0015f && u in 0.35f..0.65f
        val teeth = !plain && kotlin.math.abs(u - 0.5f) < 0.04f && kotlin.math.abs(v - 0.62f) < 0.008f
        val ring = if (plain) 1f else hypot(u - 0.56f, v - 0.44f)
        when {
            spot -> TestImages.argb(205, 100, 95)
            teeth -> TestImages.argb(225, 200, 140)
            line -> TestImages.argb(224 + shade - 22, 172 + shade - 22, 150 + shade - 22)
            ring < 0.012f -> TestImages.argb(30, 24, 22)
            ring < 0.03f -> {
                val a = (110 + 30 * sin(Math.atan2((v - 0.44f).toDouble(), (u - 0.56f).toDouble()) * 9)).toInt()
                TestImages.argb(a, a * 2 / 3, a / 3)
            }
            else -> TestImages.argb(224 + shade, 172 + shade, 150 + shade)
        }
    }

    /** The part of the picture around ([cx], [cy]), as the same part of a picture of any size. */
    private fun around(s: ArraySurface, cx: Float, cy: Float): IntArray {
        val left = ((cx - 0.16f) * s.width).toInt().coerceAtLeast(0)
        val top = ((cy - 0.16f) * s.height).toInt().coerceAtLeast(0)
        val w = (0.32f * s.width).toInt()
        val h = (0.32f * s.height).toInt()
        val out = IntArray(w * h)
        s.read(left, top, w, h, out)
        return out
    }

    @Test
    fun theSameStepGivesTheSamePictureOnASmallAndALargeCopy() {
        val steps = listOf(
            op(RetouchTool.SMOOTH, 0.5f, 0.5f, radius = 0.15f),
            op(RetouchTool.WRINKLE, 0.5f, 0.56f, radius = 0.1f),
            op(RetouchTool.ACNE, 0.44f, 0.44f, radius = 0.1f),
            op(RetouchTool.CLONE, 0.5f, 0.5f, radius = 0.1f, offsetX = 0.12f, offsetY = 0.07f),
            op(RetouchTool.HEAL, 0.5f, 0.5f, radius = 0.1f, offsetX = 0.12f, offsetY = 0.07f),
            op(RetouchTool.TEETH, 0.5f, 0.62f, radius = 0.1f),
            op(RetouchTool.EYES, 0.56f, 0.44f, radius = 0.1f),
        )
        for (step in steps) {
            val cx = step.points[0].x
            val cy = step.points[0].y
            // The wrinkle step is judged on the thin line alone: on a faint texture it lifts by less than
            // one level, which 8-bit rounding turns into noise, and the teeth and the iris of the full
            // scene have skin-coloured edges whose pixels fall differently at each size.
            val plain = step.tool == RetouchTool.WRINKLE
            val small = scene(1000, 750, plain)
            val large = scene(2000, 1500, plain)
            val smallBefore = around(small, cx, cy)
            // Two renderings of a fine texture never agree exactly, retouched or not; that is the floor.
            val floor = meanAbsDiff(smallBefore, around(RetouchFixtures.halve(large), cx, cy))
            RetouchRenderer.applyOp(small, step)
            RetouchRenderer.applyOp(large, step)
            val difference = meanAbsDiff(around(small, cx, cy), around(RetouchFixtures.halve(large), cx, cy))
            val change = meanAbsDiff(around(small, cx, cy), smallBefore)
            // The step does something visible, and the two sizes agree on most of it.
            assertTrue("${step.tool} barely changes the scene ($change)", change >= 0.05)
            assertTrue(
                "${step.tool}: the sizes differ by $difference (${floor} even before the step) although the step changed the picture by $change",
                difference <= floor + 0.3 * change + 0.05,
            )
        }
    }

    @Test
    fun everyToolDoesSomethingToAFaceLikePicture() {
        for (o in everyTool(0.5f, 0.5f)) {
            if (o.tool == RetouchTool.ACNE) continue // nothing on this picture is a spot
            if (o.tool == RetouchTool.PUSH || o.tool == RetouchTool.RESTORE) continue // a tap has no direction; restore is not drawn
            if (o.tool == RetouchTool.HAIR) continue // hair is anything that is not skin; this picture is all skin
            val s = faceLike()
            val before = s.pixels.copyOf()
            RetouchRenderer.applyOp(s, o)
            assertTrue("${o.tool} changed nothing", !s.pixels.contentEquals(before))
        }
    }
}
