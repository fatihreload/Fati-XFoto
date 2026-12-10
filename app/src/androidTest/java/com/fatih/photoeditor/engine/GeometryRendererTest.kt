package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GeometryRendererTest {

    /** Every pixel gets a unique colour so any misplaced pixel is detected. */
    private fun numbered(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) for (x in 0 until width) {
            bitmap.setPixel(x, y, Color.rgb(x * 20 + 10, y * 40 + 10, 100))
        }
        return bitmap
    }

    private fun pixels(bitmap: Bitmap): List<List<Int>> =
        List(bitmap.height) { y -> List(bitmap.width) { x -> bitmap.getPixel(x, y) } }

    private fun rotateRight(grid: List<List<Int>>): List<List<Int>> {
        val h = grid.size
        val w = grid[0].size
        return List(w) { y -> List(h) { x -> grid[h - 1 - x][y] } }
    }

    /** Independent reference: mirror first, then turn clockwise. */
    private fun expected(source: Bitmap, orientation: Orientation): List<List<Int>> {
        var grid = pixels(source)
        if (orientation.mirrored) grid = grid.map { it.reversed() }
        repeat(orientation.quarterTurns) { grid = rotateRight(grid) }
        return grid
    }

    @Test
    fun allEightOrientationsMovePixelsExactly() {
        val source = numbered(8, 4)
        val untouched = pixels(source)
        for (turns in 0..3) for (mirrored in listOf(false, true)) {
            val orientation = Orientation(turns, mirrored)
            val result = GeometryRenderer.render(source, EditState(orientation))
            assertEquals("$orientation", expected(source, orientation), pixels(result))
        }
        assertEquals("source must never change", untouched, pixels(source))
    }

    @Test
    fun cropTakesTheRightWindowAfterRotation() {
        val source = numbered(8, 4)
        val orientation = Orientation.RotateRight
        val crop = CropRect(0f, 0.25f, 1f, 0.75f)
        val result = GeometryRenderer.render(source, EditState(orientation, crop))
        val full = expected(source, orientation)
        assertEquals(4, result.width)
        assertEquals(4, result.height)
        assertEquals(full.subList(2, 6), pixels(result))
    }

    @Test
    fun transparentPixelsBecomeWhiteWhenFlattened() {
        val source = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.TRANSPARENT)
        source.setPixel(0, 0, Color.RED)
        val flat = GeometryRenderer.render(source, EditState.Original, Color.WHITE)
        assertEquals(Color.RED, flat.getPixel(0, 0))
        assertEquals(Color.WHITE, flat.getPixel(1, 1))
        assertFalse(flat.hasAlpha())
    }
}
