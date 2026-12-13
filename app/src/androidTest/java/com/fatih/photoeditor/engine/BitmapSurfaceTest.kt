package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The retouching reads and writes a bitmap through [BitmapSurface], one rectangle at a time. */
@RunWith(AndroidJUnit4::class)
class BitmapSurfaceTest {

    private fun picture(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) for (x in 0 until width) {
            bitmap.setPixel(x, y, Color.rgb(x * 7 % 256, y * 11 % 256, (x + y) * 5 % 256))
        }
        return bitmap
    }

    private fun pixelsOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels
    }

    @Test
    fun reportsTheBitmapSize() {
        val surface = BitmapSurface(picture(30, 20))
        assertEquals(30, surface.width)
        assertEquals(20, surface.height)
    }

    @Test
    fun readsARectangleRowByRow() {
        val bitmap = picture(30, 20)
        val surface = BitmapSurface(bitmap)
        val into = IntArray(5 * 4)
        surface.read(10, 6, 5, 4, into)
        for (y in 0 until 4) for (x in 0 until 5) {
            assertEquals("($x,$y)", bitmap.getPixel(10 + x, 6 + y), into[y * 5 + x])
        }
    }

    @Test
    fun writesARectangleAndLeavesTheRestAlone() {
        val bitmap = picture(30, 20)
        val before = pixelsOf(bitmap)
        val surface = BitmapSurface(bitmap)
        val patch = IntArray(6 * 3) { Color.rgb(250, it * 10, 5) }
        surface.write(4, 8, 6, 3, patch)

        val after = pixelsOf(bitmap)
        for (y in 0 until 20) for (x in 0 until 30) {
            val inside = x in 4 until 10 && y in 8 until 11
            val expected = if (inside) patch[(y - 8) * 6 + (x - 4)] else before[y * 30 + x]
            assertEquals("($x,$y)", expected, after[y * 30 + x])
        }
    }

    @Test
    fun whatIsWrittenCanBeReadBack() {
        val surface = BitmapSurface(picture(40, 40))
        val patch = IntArray(12 * 9) { Color.rgb(it % 256, 255 - it % 256, 77) }
        surface.write(20, 25, 12, 9, patch)
        val back = IntArray(patch.size)
        surface.read(20, 25, 12, 9, back)
        assertArrayEquals(patch, back)
    }

    @Test
    fun theWholeBitmapRoundTripsExactlyWhenOpaque() {
        val bitmap = picture(33, 17)
        val before = pixelsOf(bitmap)
        val surface = BitmapSurface(bitmap)
        val all = IntArray(33 * 17)
        surface.read(0, 0, 33, 17, all)
        surface.write(0, 0, 33, 17, all)
        assertArrayEquals(before, pixelsOf(bitmap))
    }
}
