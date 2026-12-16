package com.fatih.photoeditor.domain.collage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollageTest {

    @Test
    fun everyPhotoCountHasLayoutsWithThatManyCells() {
        for (count in CollageLayouts.MIN_PHOTOS..CollageLayouts.MAX_PHOTOS) {
            val layouts = CollageLayouts.forCount(count)
            assertTrue("count $count", layouts.size >= 2)
            assertTrue(layouts.all { it.count == count })
        }
        assertTrue(CollageLayouts.forCount(1).isEmpty())
        assertTrue(CollageLayouts.forCount(10).isEmpty())
    }

    @Test
    fun layoutIdsAreUniqueAndFindable() {
        val ids = (2..9).flatMap { CollageLayouts.forCount(it) }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (id in ids) assertNotNull(CollageLayouts.find(id))
        assertNull(CollageLayouts.find("nope"))
    }

    @Test
    fun theCellsOfEveryLayoutCoverTheCollageExactlyWithoutOverlap() {
        for (count in 2..9) for (layout in CollageLayouts.forCount(count)) {
            var area = 0f
            for (cell in layout.cells) {
                assertTrue("${layout.id} $cell", cell.left >= 0f && cell.top >= 0f && cell.right <= 1f && cell.bottom <= 1f)
                assertTrue("${layout.id} has an empty cell", cell.width > 0.05f && cell.height > 0.05f)
                area += cell.width * cell.height
            }
            assertEquals(layout.id, 1f, area, 0.001f)
            for (i in layout.cells.indices) for (j in i + 1 until layout.cells.size) {
                val a = layout.cells[i]
                val b = layout.cells[j]
                val overlapX = minOf(a.right, b.right) - maxOf(a.left, b.left)
                val overlapY = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
                assertFalse("${layout.id}: $i and $j overlap", overlapX > 0.001f && overlapY > 0.001f)
            }
        }
    }

    @Test
    fun theCanvasKeepsItsRatioAndLongSide() {
        assertEquals(2000 to 2000, CollageMath.canvasSize(CollageAspect.SQUARE, 2000))
        assertEquals(1600 to 2000, CollageMath.canvasSize(CollageAspect.PORTRAIT, 2000))
        assertEquals(1125 to 2000, CollageMath.canvasSize(CollageAspect.TALL, 2000))
        assertEquals(2000 to 1500, CollageMath.canvasSize(CollageAspect.LANDSCAPE, 2000))
        assertEquals(2000 to 1125, CollageMath.canvasSize(CollageAspect.WIDE, 2000))
        assertEquals(CollageAspect.TALL, CollageAspect.fromId("9:16"))
        assertNull(CollageAspect.fromId("2:1"))
    }

    @Test
    fun gapsRunRoundTheEdgeAndBetweenTheCells() {
        val layout = CollageLayouts.find("2-side")!!
        val cells = CollageMath.cellRects(layout, 1000, 500, 20f)
        // The side on the edge is pulled in by 20, the shared side by 10 on each photo: 20 between the two.
        assertEquals(listOf(20f, 20f, 490f, 480f), cells[0].toList())
        assertEquals(listOf(510f, 20f, 980f, 480f), cells[1].toList())
        val none = CollageMath.cellRects(layout, 1000, 500, 0f)
        assertEquals(listOf(0f, 0f, 500f, 500f), none[0].toList())
    }

    @Test
    fun aPhotoFillsItsCellWithoutStretching() {
        // A 4000 x 3000 photo into a square cell: the full height, the middle 3000 of the 4000 width.
        val r = CollageMath.sourceRect(4000, 3000, 500f, 500f, CellAdjust())
        assertEquals(3000f, r[3] - r[1], 0.01f)
        assertEquals(3000f, r[2] - r[0], 0.01f)
        assertEquals(500f, r[0], 0.01f)
        // The shape of the part equals the shape of the cell, for any photo, cell and zoom.
        for ((pw, ph) in listOf(4000 to 3000, 3000 to 4000, 500 to 500, 6000 to 800)) {
            for (zoom in listOf(1f, 1.7f, 4f)) {
                val rect = CollageMath.sourceRect(pw, ph, 330f, 210f, CellAdjust(zoom, 0.3f, -0.4f))
                assertEquals("$pw x $ph at $zoom", 330f / 210f, (rect[2] - rect[0]) / (rect[3] - rect[1]), 0.001f)
                assertTrue(rect[0] >= -0.001f && rect[1] >= -0.001f && rect[2] <= pw + 0.001f && rect[3] <= ph + 0.001f)
            }
        }
    }

    @Test
    fun zoomMakesTheVisiblePartSmallerAndPanSlidesItToTheEdges() {
        val whole = CollageMath.sourceRect(4000, 3000, 500f, 500f, CellAdjust())
        val zoomed = CollageMath.sourceRect(4000, 3000, 500f, 500f, CellAdjust(zoom = 2f))
        assertEquals((whole[2] - whole[0]) / 2f, zoomed[2] - zoomed[0], 0.01f)
        val left = CollageMath.sourceRect(4000, 3000, 500f, 500f, CellAdjust(panX = -1f))
        val right = CollageMath.sourceRect(4000, 3000, 500f, 500f, CellAdjust(panX = 1f))
        assertEquals(0f, left[0], 0.01f)
        assertEquals(4000f, right[2], 0.01f)
    }

    @Test
    fun draggingMovesThePhotoWithTheFingerAndStopsAtItsEdges() {
        val start = CellAdjust()
        // Dragging right pulls the photo right, so more of its left side comes into view.
        val dragged = CollageMath.panned(start, 4000, 3000, 500f, 500f, dx = 30f, dy = 0f)
        assertTrue(dragged.panX < 0f)
        assertEquals(0f, dragged.panY, 0f)
        val far = CollageMath.panned(start, 4000, 3000, 500f, 500f, dx = 1e6f, dy = 1e6f)
        assertEquals(-1f, far.panX, 0f)
        // No free space up and down at zoom 1: nothing to pan.
        assertEquals(0f, far.panY, 0f)
        assertTrue(CollageMath.panned(CellAdjust(zoom = 2f), 4000, 3000, 500f, 500f, 0f, 40f).panY < 0f)
        // The photo moves exactly as far as the finger: 30 cell pixels are 30 / scale photo pixels.
        val scale = 500f / 3000f
        val moved = CollageMath.sourceRect(4000, 3000, 500f, 500f, dragged)[0] - CollageMath.sourceRect(4000, 3000, 500f, 500f, start)[0]
        assertEquals(-30f / scale, moved, 0.5f)
    }

    @Test
    fun zoomStaysInRange() {
        assertEquals(4f, CollageMath.zoomed(CellAdjust(), 100f).zoom, 0f)
        assertEquals(1f, CollageMath.zoomed(CellAdjust(2f), 0.01f).zoom, 0f)
        assertEquals(CellAdjust(), CollageMath.zoomed(CellAdjust(), Float.NaN))
        assertTrue(CellAdjust(3f, 0.5f, -1f).isValid)
        assertFalse(CellAdjust(0.5f).isValid)
        assertFalse(CellAdjust(1f, 2f, 0f).isValid)
    }

    @Test
    fun swappingExchangesTwoCellsOnly() {
        assertEquals(listOf(2, 1, 0, 3), CollageMath.swapped(listOf(0, 1, 2, 3), 0, 2))
        assertEquals(listOf(0, 1), CollageMath.swapped(listOf(0, 1), 0, 5))
        assertEquals(listOf(0, 1), CollageMath.swapped(listOf(0, 1), 1, 1))
    }

    @Test
    fun smallCellsDecodeReducedPhotos() {
        assertEquals(1, CollageMath.sampleSize(4000, 4000))
        assertEquals(2, CollageMath.sampleSize(4000, 2000))
        assertEquals(4, CollageMath.sampleSize(4000, 1000))
        assertEquals(4, CollageMath.sampleSize(4000, 999))
        assertEquals(1, CollageMath.sampleSize(800, 1000))
        assertTrue(4000 / CollageMath.sampleSize(4000, 1000) >= 1000)
    }
}
