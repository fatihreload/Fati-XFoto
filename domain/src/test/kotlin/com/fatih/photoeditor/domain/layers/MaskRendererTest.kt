package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.adjust.TestImages
import com.fatih.photoeditor.domain.model.LayerMask
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.MaskPoint
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class MaskRendererTest {

    private fun p(x: Float, y: Float) = MaskPoint(x, y)

    private fun total(r: MaskRaster): Double = r.data.sumOf { (it.toInt() and 0xFF).toDouble() } / 255.0

    private fun brush(mode: MaskMode, x: Float, y: Float, radius: Float, hardness: Int = 100, strength: Int = 100) =
        MaskOp.Stroke(mode, listOf(p(x, y)), radius, hardness, strength)

    @Test
    fun aPlainMaskShowsEverythingAndAHideAllMaskNothing() {
        val shown = MaskRenderer.render(LayerMask(), 20, 10)
        assertTrue(shown.data.all { (it.toInt() and 0xFF) == 255 })
        val hidden = MaskRenderer.render(LayerMask(hideAll = true), 20, 10)
        assertTrue(hidden.data.all { it.toInt() == 0 })
    }

    @Test
    fun aHardBrushRevealsADiscAndNothingElse() {
        val r = MaskRenderer.render(LayerMask(true, listOf(brush(MaskMode.REVEAL, 0.5f, 0.5f, 0.25f))), 100, 100)
        assertEquals(255, r[50, 50])
        assertEquals(255, r[50, 30])
        assertEquals(0, r[50, 20])
        assertEquals(0, r[5, 5])
        // Area of the disc: radius 25.
        assertEquals(PI * 25 * 25, total(r), PI * 25 * 25 * 0.02)
    }

    @Test
    fun theEraserHidesWhatTheBrushShowed() {
        val ops = listOf(brush(MaskMode.HIDE, 0.5f, 0.5f, 0.1f))
        val r = MaskRenderer.render(LayerMask(false, ops), 100, 100)
        assertEquals(0, r[50, 50])
        assertEquals(255, r[10, 10])
    }

    @Test
    fun aSoftBrushFadesFromTheCentreToTheEdge() {
        val r = MaskRenderer.render(LayerMask(true, listOf(brush(MaskMode.REVEAL, 0.5f, 0.5f, 0.4f, hardness = 0))), 100, 100)
        assertEquals(255, r[50, 50])
        var last = 256
        for (x in 50..90) {
            val v = r[x, 50]
            assertTrue("fade must not rise at $x", v <= last)
            last = v
        }
        assertEquals(0, r[95, 50])
        assertTrue(r[70, 50] in 20..235)
    }

    @Test
    fun hardnessKeepsTheCoreSolid() {
        val soft = MaskRenderer.render(LayerMask(true, listOf(brush(MaskMode.REVEAL, 0.5f, 0.5f, 0.4f, hardness = 50))), 100, 100)
        assertEquals(255, soft[50 + 19, 50])
        assertTrue(soft[50 + 30, 50] < 255)
    }

    @Test
    fun strengthLimitsHowMuchOneStrokeDoes() {
        val r = MaskRenderer.render(LayerMask(true, listOf(brush(MaskMode.REVEAL, 0.5f, 0.5f, 0.2f, strength = 50))), 100, 100)
        assertEquals(128, r[50, 50])
        val again = MaskRenderer.render(
            LayerMask(true, listOf(brush(MaskMode.REVEAL, 0.5f, 0.5f, 0.2f, strength = 50), brush(MaskMode.REVEAL, 0.5f, 0.5f, 0.2f, strength = 50))),
            100, 100,
        )
        // A second stroke adds more: 128 + 127 * 0.5.
        assertEquals(192, again[50, 50])
    }

    @Test
    fun aStrokeThatCrossesItselfOnlyCountsOnce() {
        val there = listOf(p(0.2f, 0.5f), p(0.8f, 0.5f))
        val thereAndBack = listOf(p(0.2f, 0.5f), p(0.8f, 0.5f), p(0.2f, 0.5f))
        val a = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Stroke(MaskMode.REVEAL, there, 0.1f, 100, 40))), 100, 100)
        val b = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Stroke(MaskMode.REVEAL, thereAndBack, 0.1f, 100, 40))), 100, 100)
        assertArrayEquals(a.data, b.data)
        assertEquals(102, a[50, 50])
    }

    @Test
    fun aStrokeFollowsItsPathAndHasRoundEnds() {
        val path = listOf(p(0.2f, 0.2f), p(0.8f, 0.8f))
        val r = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Stroke(MaskMode.REVEAL, path, 0.05f, 100, 100))), 100, 100)
        assertEquals(255, r[50, 50])
        assertEquals(255, r[35, 35])
        assertEquals(0, r[80, 20])
        assertEquals(0, r[20, 80])
        // The end cap reaches a radius past the end point but not much more.
        assertEquals(255, r[20, 16])
        assertEquals(0, r[20, 10])
    }

    @Test
    fun strokesOutsideTheLayerDoNothingAndNothingCrashes() {
        val far = MaskOp.Stroke(MaskMode.REVEAL, listOf(p(1.4f, 1.4f)), 0.05f, 100, 100)
        val r = MaskRenderer.render(LayerMask(true, listOf(far)), 40, 30)
        assertEquals(0.0, total(r), 0.0)
        // Half off the picture still marks the part that is on it.
        val edge = MaskOp.Stroke(MaskMode.REVEAL, listOf(p(1f, 0.5f)), 0.2f, 100, 100)
        val e = MaskRenderer.render(LayerMask(true, listOf(edge)), 100, 100)
        assertEquals(255, e[99, 50])
        assertEquals(0, e[50, 50])
    }

    @Test
    fun invertSwapsShownAndHidden() {
        val ops = listOf(brush(MaskMode.REVEAL, 0.5f, 0.5f, 0.2f), MaskOp.Invert)
        val r = MaskRenderer.render(LayerMask(true, ops), 100, 100)
        assertEquals(0, r[50, 50])
        assertEquals(255, r[5, 5])
        val twice = MaskRenderer.render(LayerMask(true, ops + MaskOp.Invert), 100, 100)
        assertEquals(255, twice[50, 50])
    }

    // ---- selections -------------------------------------------------------------------

    @Test
    fun aRectangleFillsItsExactArea() {
        val rect = SelectionShapes.rectangle(0.255f, 0.25f, 0.755f, 0.75f)
        val r = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, rect, 0f, false))), 100, 100)
        assertEquals(50.0 * 50.0, total(r), 25.0)
        assertEquals(255, r[50, 50])
        assertEquals(0, r[10, 10])
        // The left edge lies half way through pixel 25, so it is half covered.
        assertEquals(128.0, r[25, 50].toDouble(), 2.0)
    }

    @Test
    fun anEllipseHasTheAreaOfAnEllipse() {
        val shape = SelectionShapes.ellipse(0.1f, 0.2f, 0.9f, 0.8f)
        val r = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, shape, 0f, false))), 200, 100)
        val expected = PI * 80.0 * 30.0
        assertEquals(expected, total(r), expected * 0.015)
        assertEquals(255, r[100, 50])
        assertEquals(0, r[12, 22])
    }

    @Test
    fun aHiddenRegionCutsAHole() {
        val hole = SelectionShapes.rectangle(0.4f, 0.4f, 0.6f, 0.6f)
        val r = MaskRenderer.render(LayerMask(false, listOf(MaskOp.Region(MaskMode.HIDE, hole, 0f, false))), 100, 100)
        assertEquals(0, r[50, 50])
        assertEquals(255, r[10, 10])
        assertEquals(10000.0 - 400.0, total(r), 5.0)
    }

    @Test
    fun invertingARegionSelectsTheOutside() {
        val box = SelectionShapes.rectangle(0.25f, 0.25f, 0.75f, 0.75f)
        val inner = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, box, 0f, false))), 100, 100)
        val outer = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, box, 0f, true))), 100, 100)
        for (i in inner.data.indices) {
            assertEquals(255, (inner.data[i].toInt() and 0xFF) + (outer.data[i].toInt() and 0xFF))
        }
    }

    @Test
    fun anOverlapOfAShapeWithItselfCountsAsOutside() {
        // A five-pointed star drawn in one stroke: its middle is crossed twice, so it stays empty.
        val star = List(5) {
            val a = Math.toRadians(-90.0 + 144.0 * it)
            p(0.5f + 0.4f * Math.cos(a).toFloat(), 0.5f + 0.4f * Math.sin(a).toFloat())
        }
        val r = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, star, 0f, false))), 100, 100)
        assertEquals(0, r[50, 50])
        assertEquals(255, r[50, 16])
        assertEquals(0, r[5, 5])
    }

    @Test
    fun aShapeThatTouchesItselfFillsBothHalves() {
        // Two triangles that meet in the middle, drawn as one outline.
        val bowTie = listOf(p(0.1f, 0.1f), p(0.9f, 0.9f), p(0.9f, 0.1f), p(0.1f, 0.9f))
        val r = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, bowTie, 0f, false))), 100, 100)
        assertEquals(255, r[20, 50])
        assertEquals(255, r[80, 50])
        assertEquals(0, r[50, 20])
        assertEquals(0, r[50, 80])
    }

    @Test
    fun featherFadesTheEdgeOverTheWidthAsked() {
        val box = SelectionShapes.rectangle(0.2f, 0.2f, 0.8f, 0.8f)
        val r = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, box, 0.1f, false))), 200, 200)
        assertEquals(255, r[100, 100])
        assertEquals(0, r[3, 100])
        // On the edge it is about half; across the fade it rises smoothly.
        assertEquals(128.0, r[40, 100].toDouble(), 30.0)
        var last = -1
        for (x in 20..70) {
            val v = r[x, 100]
            assertTrue("must not fall at $x", v >= last)
            last = v
        }
        // With no feather the same edge is a step.
        val sharp = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, box, 0f, false))), 200, 200)
        assertTrue(abs(sharp[30, 100] - sharp[50, 100]) == 255)
    }

    @Test
    fun theSameFeatheredSelectionLooksTheSameAtTwoSizes() {
        val shape = SelectionShapes.ellipse(0.2f, 0.25f, 0.8f, 0.75f)
        val op = MaskOp.Region(MaskMode.REVEAL, shape, 0.08f, false)
        val small = MaskRenderer.render(LayerMask(true, listOf(op)), 100, 80)
        val large = MaskRenderer.render(LayerMask(true, listOf(op)), 400, 320)
        var worst = 0
        for (y in 0 until 80 step 3) for (x in 0 until 100 step 3) {
            val d = abs(small[x, y] - large[x * 4 + 2, y * 4 + 2])
            worst = maxOf(worst, d)
        }
        assertTrue("worst difference $worst", worst <= 24)
    }

    @Test
    fun aFeatherOnALargeLayerStillRuns() {
        val shape = SelectionShapes.ellipse(0.1f, 0.1f, 0.9f, 0.9f)
        val r = MaskRenderer.render(LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, shape, 0.05f, false))), 2000, 1500)
        assertEquals(255, r[1000, 750])
        assertEquals(0, r[10, 10])
    }

    // ---- colour range -----------------------------------------------------------------

    private fun halves(width: Int, height: Int): IntArray = IntArray(width * height) {
        if (it % width < width / 2) TestImages.argb(220, 30, 30) else TestImages.argb(30, 40, 210)
    }

    @Test
    fun aColourRangeShowsOnlyThatColourWhereverItIs() {
        val pixels = halves(40, 20)
        val op = MaskOp.ColorRange(MaskMode.REVEAL, 220, 30, 30, 20, 0, false)
        val r = MaskRenderer.render(LayerMask(true, listOf(op)), 40, 20, pixels)
        assertEquals(255, r[5, 5])
        assertEquals(0, r[30, 5])
        val inverted = MaskRenderer.render(LayerMask(true, listOf(op.copy(invert = true))), 40, 20, pixels)
        assertEquals(0, inverted[5, 5])
        assertEquals(255, inverted[30, 5])
    }

    @Test
    fun theToleranceDecidesHowFarACloseColourCounts() {
        val pixels = IntArray(10) { TestImages.argb(100 + it * 10, 100, 100) }
        fun count(tolerance: Int): Int {
            val op = MaskOp.ColorRange(MaskMode.REVEAL, 100, 100, 100, tolerance, 0, false)
            return MaskRenderer.render(LayerMask(true, listOf(op)), 10, 1, pixels).data.count { it.toInt() != 0 }
        }
        assertEquals(1, count(0))
        assertTrue(count(5) <= count(10))
        assertTrue(count(10) < count(30))
        assertEquals(10, count(100))
    }

    @Test
    fun softnessMakesAGradualEdge() {
        val pixels = IntArray(21) { TestImages.argb(it * 12, 0, 0) }
        val hard = MaskOp.ColorRange(MaskMode.REVEAL, 0, 0, 0, 30, 0, false)
        val soft = hard.copy(softness = 100)
        val a = MaskRenderer.render(LayerMask(true, listOf(hard)), 21, 1, pixels)
        val b = MaskRenderer.render(LayerMask(true, listOf(soft)), 21, 1, pixels)
        val middle = (0 until 21).map { b[it, 0] }.filter { it in 1..254 }
        assertTrue(middle.size >= 3)
        assertTrue(a.data.count { it.toInt() != 0 && it.toInt() != -1 } <= 1)
    }

    @Test
    fun aColourRangeWithoutPixelsChangesNothing() {
        val op = MaskOp.ColorRange(MaskMode.REVEAL, 0, 0, 0, 50, 0, false)
        assertEquals(0.0, total(MaskRenderer.render(LayerMask(true, listOf(op)), 10, 10)), 0.0)
        // And so does a picture of the wrong size.
        assertEquals(0.0, total(MaskRenderer.render(LayerMask(true, listOf(op)), 10, 10, IntArray(5))), 0.0)
    }

    // ---- the whole mask ---------------------------------------------------------------

    private fun sampleMask(): LayerMask = LayerMask(
        true,
        listOf(
            brush(MaskMode.REVEAL, 0.4f, 0.5f, 0.3f, hardness = 30, strength = 90),
            MaskOp.Region(MaskMode.HIDE, SelectionShapes.ellipse(0.3f, 0.3f, 0.6f, 0.7f), 0.05f, false),
            MaskOp.ColorRange(MaskMode.REVEAL, 220, 30, 30, 30, 40, false),
            MaskOp.Invert,
            MaskOp.Stroke(MaskMode.HIDE, listOf(p(0.1f, 0.1f), p(0.9f, 0.6f), p(0.5f, 0.95f)), 0.06f, 70, 80),
        ),
    )

    @Test
    fun addingAStepToAnExistingRasterEqualsStartingOver() {
        val mask = sampleMask()
        val pixels = halves(120, 90)
        val full = MaskRenderer.render(mask, 120, 90, pixels)
        val partial = MaskRenderer.render(LayerMask(mask.hideAll, mask.ops.dropLast(1)), 120, 90, pixels)
        MaskRenderer.apply(partial, mask.ops.last(), pixels)
        assertArrayEquals(full.data, partial.data)
    }

    @Test
    fun theSameStepsGiveTheSameMask() {
        val a = MaskRenderer.render(sampleMask(), 120, 90, halves(120, 90))
        val b = MaskRenderer.render(sampleMask(), 120, 90, halves(120, 90))
        assertArrayEquals(a.data, b.data)
    }

    @Test
    fun theSameMaskAtTwoSizesIsTheSamePictureOnlySharper() {
        val mask = LayerMask(
            true,
            listOf(
                brush(MaskMode.REVEAL, 0.4f, 0.5f, 0.3f, hardness = 30),
                MaskOp.Stroke(MaskMode.HIDE, listOf(p(0.1f, 0.1f), p(0.9f, 0.6f)), 0.06f, 70, 80),
            ),
        )
        val small = MaskRenderer.render(mask, 100, 80)
        val large = MaskRenderer.render(mask, 400, 320)
        var worst = 0
        for (y in 0 until 80) for (x in 0 until 100) {
            worst = maxOf(worst, abs(small[x, y] - large[x * 4 + 2, y * 4 + 2]))
        }
        assertTrue("worst difference $worst", worst <= 40)
    }

    @Test
    fun cancellingStopsTheWork() {
        var calls = 0
        try {
            MaskRenderer.render(sampleMask(), 120, 90, halves(120, 90)) {
                calls++
                if (calls > 2) throw CancelSignal()
            }
            throw AssertionError("should have been cancelled")
        } catch (e: CancelSignal) {
            assertTrue(calls > 2)
        }
    }

    private class CancelSignal : RuntimeException()

    @Test
    fun rasterSamplingIsSmoothAndClampedAtTheEdges() {
        val r = MaskRaster(2, 1, byteArrayOf(0, -1))
        assertEquals(0f, r.sample(0f, 0.5f), 1e-6f)
        assertEquals(1f, r.sample(1f, 0.5f), 1e-6f)
        assertEquals(0.5f, r.sample(0.5f, 0.5f), 1e-6f)
        assertEquals(0f, r.sample(-3f, 9f), 1e-6f)
    }
}
