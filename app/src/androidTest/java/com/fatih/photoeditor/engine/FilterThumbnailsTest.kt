package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.filter.FilterCatalog
import com.fatih.photoeditor.domain.lut.BuiltInLuts
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.Orientation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FilterThumbnailsTest {

    private fun photo(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) for (x in 0 until width) {
            bitmap.setPixel(
                x, y,
                (0xFF shl 24) or ((60 + 150 * x / width) shl 16) or ((90 + 100 * y / height) shl 8) or 120,
            )
        }
        return bitmap
    }

    private fun build(bitmap: Bitmap, orientation: Orientation = Orientation(), crop: CropRect = CropRect.Full) =
        runBlocking { FilterThumbnailBuilder.build(bitmap, orientation, crop) { BuiltInLuts.lut(it) } }

    private fun pixelsOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels
    }

    @Test
    fun everyFilterOfTheCatalogueGetsASquareThumbnail() {
        val thumbnails = build(photo(300, 200))
        assertEquals(FilterCatalog.all.map { it.id }, thumbnails.byId.keys.toList())
        val edge = FilterThumbnailBuilder.EDGE
        assertEquals(edge, thumbnails.original.width)
        assertEquals(edge, thumbnails.original.height)
        for ((id, bitmap) in thumbnails.byId) {
            assertEquals(id, edge, bitmap.width)
            assertEquals(id, edge, bitmap.height)
        }
    }

    @Test
    fun aFilterThumbnailDiffersFromTheOriginal() {
        val thumbnails = build(photo(300, 200))
        val original = pixelsOf(thumbnails.original)
        for ((id, bitmap) in thumbnails.byId) {
            assertFalse("$id should look different", original.contentEquals(pixelsOf(bitmap)))
        }
    }

    @Test
    fun portraitAndLandscapePicturesBothWork() {
        for ((w, h) in listOf(200 to 800, 800 to 200, 1 to 1, 50 to 50)) {
            val thumbnails = build(photo(w, h))
            assertEquals("${w}x$h", FilterCatalog.all.size, thumbnails.byId.size)
        }
    }

    @Test
    fun turningAndCroppingChangeThePicture() {
        val bitmap = photo(300, 200)
        val plain = pixelsOf(build(bitmap).original)
        val turned = pixelsOf(build(bitmap, Orientation(1, false)).original)
        val cropped = pixelsOf(build(bitmap, crop = CropRect(0.5f, 0f, 1f, 1f)).original)
        assertFalse(plain.contentEquals(turned))
        assertFalse(plain.contentEquals(cropped))
    }

    @Test
    fun theSourceIsNotChanged() {
        val bitmap = photo(120, 80)
        val before = pixelsOf(bitmap)
        build(bitmap)
        assertTrue(before.contentEquals(pixelsOf(bitmap)))
    }
}
