package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.collage.CellAdjust
import com.fatih.photoeditor.domain.collage.CollageLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The pieces of a collage painted onto a real bitmap. */
@RunWith(AndroidJUnit4::class)
class CollageDrawerTest {

    private val blue = 0xFF0000FF.toInt()
    private val green = 0xFF00FF00.toInt()
    private val red = 0xFFFF0000.toInt()

    private fun canvasOf(size: Int): Pair<Bitmap, Canvas> {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        CollageDrawer().background(canvas, Color.WHITE)
        return bitmap to canvas
    }

    private fun solid(width: Int, height: Int, color: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }

    /** Left half blue, right half green. */
    private fun twoColours(width: Int, height: Int): Bitmap {
        val bitmap = solid(width, height, blue)
        for (y in 0 until height) for (x in width / 2 until width) bitmap.setPixel(x, y, green)
        return bitmap
    }

    @Test
    fun aCellIsFilledWithItsPhotoAndNothingSpillsOut() {
        val (bitmap, canvas) = canvasOf(100)
        CollageDrawer().cell(canvas, floatArrayOf(10f, 10f, 90f, 90f), 0f, solid(40, 20, red), CellAdjust())
        assertEquals(red, bitmap.getPixel(50, 50))
        assertEquals(red, bitmap.getPixel(12, 12))
        assertEquals(Color.WHITE, bitmap.getPixel(5, 5))
        assertEquals(Color.WHITE, bitmap.getPixel(95, 95))
    }

    @Test
    fun roundedCornersLeaveTheCornerOfTheCellEmpty() {
        val (round, roundCanvas) = canvasOf(100)
        CollageDrawer().cell(roundCanvas, floatArrayOf(10f, 10f, 90f, 90f), 30f, solid(40, 40, red), CellAdjust())
        assertEquals(Color.WHITE, round.getPixel(11, 11))
        assertEquals(red, round.getPixel(50, 50))

        val (square, squareCanvas) = canvasOf(100)
        CollageDrawer().cell(squareCanvas, floatArrayOf(10f, 10f, 90f, 90f), 0f, solid(40, 40, red), CellAdjust())
        assertEquals(red, square.getPixel(11, 11))
    }

    @Test
    fun panningChoosesWhichPartOfThePhotoShows() {
        // A wide photo in a square cell: only the middle half fits, and the pan says which half.
        val photo = twoColours(40, 20)
        val rect = floatArrayOf(10f, 10f, 90f, 90f)

        val (left, leftCanvas) = canvasOf(100)
        CollageDrawer().cell(leftCanvas, rect, 0f, photo, CellAdjust(panX = -1f))
        assertEquals(blue, left.getPixel(50, 50))
        assertEquals(blue, left.getPixel(15, 50))

        val (right, rightCanvas) = canvasOf(100)
        CollageDrawer().cell(rightCanvas, rect, 0f, photo, CellAdjust(panX = 1f))
        assertEquals(green, right.getPixel(50, 50))
        assertEquals(green, right.getPixel(85, 50))
    }

    @Test
    fun zoomingInMakesThePartThatShowsSmaller() {
        val photo = twoColours(40, 40)
        val rect = floatArrayOf(0f, 0f, 100f, 100f)
        val (bitmap, canvas) = canvasOf(100)
        // Zoomed to the right edge of the photo: all green.
        CollageDrawer().cell(canvas, rect, 0f, photo, CellAdjust(zoom = 2f, panX = 1f))
        assertEquals(green, bitmap.getPixel(5, 50))
        assertEquals(green, bitmap.getPixel(95, 50))
    }

    @Test
    fun theCellsOfALayoutFollowTheGap() {
        val layout = CollageLayouts.find("4-grid")!!
        val drawer = CollageDrawer()
        val flat = drawer.cells(layout, 100, 100, gap = 0f)
        assertEquals(4, flat.size)
        assertEquals(listOf(0f, 0f, 50f, 50f), flat[0].toList())

        // A gap of 0.1 of the shorter side is 10 px: pulled in by 10 on the edge, by 5 between cells.
        val gapped = drawer.cells(layout, 100, 100, gap = 0.1f)
        assertEquals(listOf(10f, 10f, 45f, 45f), gapped[0].toList())
        assertEquals(listOf(55f, 55f, 90f, 90f), gapped[3].toList())
    }

    @Test
    fun theCornerRadiusNeverPassesHalfTheCell() {
        val drawer = CollageDrawer()
        val tiny = floatArrayOf(0f, 0f, 10f, 10f)
        assertEquals(5f, drawer.radius(tiny, 100, 100, corner = 0.08f), 1e-4f)
        val roomy = floatArrayOf(0f, 0f, 60f, 60f)
        assertEquals(8f, drawer.radius(roomy, 100, 100, corner = 0.08f), 1e-4f)
        assertTrue(drawer.radius(roomy, 100, 100, corner = 0f) == 0f)
    }
}
