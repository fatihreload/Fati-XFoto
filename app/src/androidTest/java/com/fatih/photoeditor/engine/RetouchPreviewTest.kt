package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/**
 * The retouched copy kept for the preview. The decoded picture is never changed; a new stroke is
 * added to the kept copy; undo and reset go back to what the original gives.
 */
@RunWith(AndroidJUnit4::class)
class RetouchPreviewTest {

    private val width = 160
    private val height = 120

    /** Skin-coloured and noisy, so smoothing has something to do. */
    private fun skin(): Bitmap {
        val random = Random(7)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) for (x in 0 until width) {
            fun c(base: Int) = (base + random.nextInt(-14, 15)).coerceIn(0, 255)
            bitmap.setPixel(x, y, Color.rgb(c(205), c(155), c(130)))
        }
        return bitmap
    }

    private fun pixelsOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels
    }

    private fun smooth(x: Float, y: Float) = RetouchOp.create(
        tool = RetouchTool.SMOOTH,
        points = listOf(RetouchPoint(x, y), RetouchPoint(x + 0.1f, y)),
        radius = 0.08f,
        strength = 100,
    )

    private fun retouchOf(vararg ops: RetouchOp): Retouch = Retouch.fromOps(ops.toList())!!

    private fun changedPixels(a: IntArray, b: IntArray): Int = a.indices.count { a[it] != b[it] }

    @Test
    fun noRetouchGivesTheOriginalItself() {
        val original = skin()
        val preview = RetouchPreview(original)
        assertSame(original, runBlocking { preview.bitmapFor(Retouch.None) })
        assertSame(original, preview.latest)
    }

    @Test
    fun aStrokeChangesACopyAndNeverTheOriginal() {
        val original = skin()
        val before = pixelsOf(original)
        val preview = RetouchPreview(original)
        val result = runBlocking { preview.bitmapFor(retouchOf(smooth(0.4f, 0.5f))) }

        assertNotSame(original, result)
        assertArrayEquals("the original must stay untouched", before, pixelsOf(original))
        val after = pixelsOf(result)
        assertTrue("some pixels changed", changedPixels(before, after) > 100)
        // Well outside the brush nothing moves: the top-left corner and the bottom-right corner.
        for (y in 0 until 10) for (x in 0 until 10) {
            assertEquals("($x,$y)", before[y * width + x], after[y * width + x])
            val bx = width - 1 - x
            val by = height - 1 - y
            assertEquals("($bx,$by)", before[by * width + bx], after[by * width + bx])
        }
    }

    @Test
    fun theSameRetouchIsNotRenderedTwice() {
        val preview = RetouchPreview(skin())
        val retouch = retouchOf(smooth(0.4f, 0.5f))
        val first = runBlocking { preview.bitmapFor(retouch) }
        val second = runBlocking { preview.bitmapFor(retouch) }
        assertSame(first, second)
        assertSame(first, preview.latest)
    }

    @Test
    fun anExtraStrokeGivesWhatRenderingBothFromScratchGives() {
        val original = skin()
        val one = smooth(0.25f, 0.3f)
        val two = smooth(0.35f, 0.7f)

        val incremental = RetouchPreview(original)
        runBlocking { incremental.bitmapFor(retouchOf(one)) }
        val both = runBlocking { incremental.bitmapFor(retouchOf(one, two)) }

        val fresh = runBlocking { RetouchPreview(original).bitmapFor(retouchOf(one, two)) }
        assertArrayEquals(pixelsOf(fresh), pixelsOf(both))
    }

    @Test
    fun undoGoesBackToTheEarlierPictureAndResetToTheOriginal() {
        val original = skin()
        val one = smooth(0.25f, 0.3f)
        val two = smooth(0.35f, 0.7f)
        val preview = RetouchPreview(original)

        val afterOne = pixelsOf(runBlocking { preview.bitmapFor(retouchOf(one)) }).copyOf()
        runBlocking { preview.bitmapFor(retouchOf(one, two)) }

        val undone = runBlocking { preview.bitmapFor(retouchOf(one)) }
        assertArrayEquals(afterOne, pixelsOf(undone))

        val reset = runBlocking { preview.bitmapFor(Retouch.None) }
        assertSame(original, reset)
        assertSame(original, preview.latest)
    }

    @Test
    fun aDifferentStrokeListStartsAgainFromTheOriginal() {
        val original = skin()
        val a = smooth(0.2f, 0.2f)
        val b = smooth(0.6f, 0.6f)
        val preview = RetouchPreview(original)
        runBlocking { preview.bitmapFor(retouchOf(a)) }
        // Not an extension of what is kept (the first stroke is another one), so rebuilt.
        val result = runBlocking { preview.bitmapFor(retouchOf(b)) }
        val expected = runBlocking { RetouchPreview(original).bitmapFor(retouchOf(b)) }
        assertArrayEquals(pixelsOf(expected), pixelsOf(result))
    }

    @Test
    fun theCopyIsFullColourAndTheSameSize() {
        val result = runBlocking { RetouchPreview(skin()).bitmapFor(retouchOf(smooth(0.4f, 0.5f))) }
        assertEquals(width, result.width)
        assertEquals(height, result.height)
        assertEquals(Bitmap.Config.ARGB_8888, result.config)
    }
}
