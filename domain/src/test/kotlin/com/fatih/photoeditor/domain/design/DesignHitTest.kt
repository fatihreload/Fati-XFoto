package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.ShapeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignHitTest {

    private val w = 1000
    private val h = 800

    @Test
    fun aStickersBoxIsSquareAndCentred() {
        val sticker = Design.None.added(DesignFixtures.sticker()).placed.single()
        val box = DesignHit.boxOf(sticker, w, h, FixedMeasurer)
        assertEquals(500f, box.cx, 0.001f)
        assertEquals(400f, box.cy, 0.001f)
        assertEquals(100f, box.halfWidth, 0.001f)
        assertEquals(100f, box.halfHeight, 0.001f)
        assertTrue(box.contains(590f, 310f))
        assertFalse(box.contains(610f, 400f))
        assertTrue("a finger's leeway", box.contains(610f, 400f, slop = 20f))
    }

    @Test
    fun aTurnedBoxIsHitWhereItReallyIs() {
        val turned = Design.None.added(DesignFixtures.shape(ShapeKind.RECTANGLE).copy(placement = Placement(0.5f, 0.5f, 0.5f, 90f), aspect = 0.2f))
        val box = DesignHit.boxOf(turned.placed.single(), w, h, FixedMeasurer)
        // Unturned it would be 400 wide and 80 high; turned a quarter it is tall instead.
        assertTrue(box.contains(500f, 400f + 190f))
        assertFalse(box.contains(500f + 190f, 400f))
        val corners = box.corners()
        assertEquals(500f + 40f, corners[0], 0.01f)
        assertEquals(400f - 200f, corners[1], 0.01f)
    }

    @Test
    fun aTextBoxGrowsWithTheTextAndHasPadding() {
        val short = Design.None.added(DesignFixtures.text("ab")).placed.single()
        val long = Design.None.added(DesignFixtures.text("abcdefgh")).placed.single()
        val a = DesignHit.boxOf(short, w, h, FixedMeasurer)
        val b = DesignHit.boxOf(long, w, h, FixedMeasurer)
        assertTrue(b.halfWidth > a.halfWidth)
        // 0.1 * 800 = 80 px letters, two of them half a size wide each (80 px), so 40 px each side, plus padding.
        assertEquals(40f + 80f * TextLayout.PADDING, a.halfWidth, 0.001f)
    }

    @Test
    fun aThinLineCanStillBePickedWithAFinger() {
        val line = Design.None.added(DesignFixtures.shape(ShapeKind.LINE).copy(strokeWidth = 0.001f)).placed.single()
        val box = DesignHit.boxOf(line, w, h, FixedMeasurer)
        assertTrue(box.halfHeight >= 800f * 0.012f - 0.001f)
    }

    @Test
    fun theTopmostElementWinsAndEmptySpaceHitsNothing() {
        val design = Design.None
            .added(DesignFixtures.sticker("star"))
            .added(DesignFixtures.sticker("heart"))
        assertEquals("E2", DesignHit.hit(design, 500f, 400f, w, h, FixedMeasurer, 0f))
        assertNull(DesignHit.hit(design, 50f, 50f, w, h, FixedMeasurer, 0f))
        val moved = design.moved("E2", -1)
        assertEquals("E1", DesignHit.hit(moved, 500f, 400f, w, h, FixedMeasurer, 0f))
    }

    @Test
    fun theEraserRemovesWhatItTouchesAndNothingElse() {
        val design = Design.None
            .added(DesignFixtures.stroke(0.1f, 0.1f, 0.4f, 0.1f))
            .added(DesignFixtures.stroke(0.1f, 0.9f, 0.4f, 0.9f))
            .added(DesignFixtures.sticker())
        // A touch near the first line, about 5 px away at 800 px.
        val after = DesignHit.erased(design, floatArrayOf(0.25f, 0.1f + 5f / 800f), 0.01f, w, h)
        assertEquals(listOf("E2", "E3"), after.elements.map { it.id })
        assertEquals("nothing touched, nothing changed", design, DesignHit.erased(design, floatArrayOf(0.7f, 0.5f), 0.01f, w, h))
    }

    @Test
    fun theEraserCountsTheWidthOfTheLineAndHandlesDots() {
        val wide = Design.None.added(DesignFixtures.stroke(0.1f, 0.5f, 0.9f, 0.5f).copy(width = 0.1f))
        assertTrue(DesignHit.erased(wide, floatArrayOf(0.5f, 0.55f), 0.001f, w, h).strokes.isEmpty())
        assertEquals(1, DesignHit.erased(wide, floatArrayOf(0.5f, 0.7f), 0.001f, w, h).strokes.size)
        val dot = Design.None.added(DesignFixtures.stroke(0.5f, 0.5f))
        assertTrue(DesignHit.erased(dot, floatArrayOf(0.5f, 0.5f), 0.005f, w, h).strokes.isEmpty())
    }

    @Test
    fun aSweepOfTheEraserAlsoCatchesLinesBetweenSamples() {
        val design = Design.None.added(DesignFixtures.stroke(0.5f, 0.2f, 0.5f, 0.8f))
        // The eraser samples are far apart on both sides of the line; the line is crossed between them
        // but not within the eraser's reach of either sample.
        val gone = DesignHit.erased(design, floatArrayOf(0.45f, 0.5f, 0.45f, 0.5f), 0.1f, w, h)
        assertTrue(gone.strokes.isEmpty())
    }

    @Test
    fun aGestureIsCalculatedFromWhereItBegan() {
        val start = Placement(0.5f, 0.5f, 0.2f, 170f, 100)
        val moved = DesignHit.gesture(start, 100f, -80f, 1.5f, 30f, w, h)
        assertEquals(0.6f, moved.cx, 0.0001f)
        assertEquals(0.4f, moved.cy, 0.0001f)
        assertEquals(0.3f, moved.size, 0.0001f)
        assertEquals(-160f, moved.rotation, 0.0001f)
        // Far beyond the edges and sizes are held in range.
        val wild = DesignHit.gesture(start, 1e6f, 1e6f, 1e6f, 0f, w, h)
        assertTrue(wild.isValid)
    }

    @Test
    fun rotationSnapsToQuarterStepsOnlyWhenClose() {
        assertEquals(90f, DesignHit.snappedRotation(87f), 0f)
        assertEquals(0f, DesignHit.snappedRotation(-3f), 0f)
        assertEquals(50f, DesignHit.snappedRotation(50f), 0f)
    }
}
