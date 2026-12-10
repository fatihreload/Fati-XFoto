package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.adjust.AdjustmentPipeline
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreviewAdjusterTest {

    private fun gradient(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) for (x in 0 until width) {
            bitmap.setPixel(x, y, Color.rgb(x * 255 / (width - 1), y * 255 / (height - 1), 90))
        }
        return bitmap
    }

    private fun pixelsOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels
    }

    private fun exposure(value: Int) = Adjustments.None.withValue(AdjustmentKind.EXPOSURE, value)

    @Test
    fun fullQualityEqualsThePipeline() {
        val source = gradient(64, 48)
        val adjustments = exposure(40).withValue(AdjustmentKind.CONTRAST, 25)
        val result = runBlocking { PreviewAdjuster(source).render(adjustments, PreviewQuality.FULL) }
        val expected = pixelsOf(source).also { AdjustmentPipeline(adjustments).process(it) }
        assertEquals(64, result.width)
        assertArrayEquals(expected, pixelsOf(result))
    }

    @Test
    fun aSmallPictureIsNotReducedWhileDragging() {
        val adjuster = PreviewAdjuster(gradient(100, 60))
        val live = runBlocking { adjuster.render(exposure(20), PreviewQuality.LIVE) }
        assertEquals(100, live.width)
        assertEquals(60, live.height)
    }

    @Test
    fun aLargePictureIsReducedWhileDraggingAndFullAfterwards() {
        val adjuster = PreviewAdjuster(gradient(2000, 1000))
        val live = runBlocking { adjuster.render(exposure(20), PreviewQuality.LIVE) }
        assertEquals(1024, live.width)
        assertEquals(512, live.height)
        val full = runBlocking { adjuster.render(exposure(20), PreviewQuality.FULL) }
        assertEquals(2000, full.width)
        assertEquals(1000, full.height)
    }

    @Test
    fun theBitmapOnScreenIsNeverOverwritten() {
        val adjuster = PreviewAdjuster(gradient(64, 48))
        val first = runBlocking { adjuster.render(exposure(10), PreviewQuality.FULL) }
        adjuster.markShown(first)
        val firstPixels = pixelsOf(first)

        val second = runBlocking { adjuster.render(exposure(60), PreviewQuality.FULL) }
        assertNotSame(first, second)
        assertArrayEquals("first is on screen and must stay as it was", firstPixels, pixelsOf(first))
        adjuster.markShown(second)
        val secondPixels = pixelsOf(second)

        val third = runBlocking { adjuster.render(exposure(-60), PreviewQuality.FULL) }
        assertNotSame(second, third)
        assertArrayEquals(secondPixels, pixelsOf(second))
    }

    @Test
    fun aRenderThatNeverReachedTheScreenDoesNotProtectTheOldPicture() {
        // A render finished but was dropped before it was shown (a newer request came in).
        val adjuster = PreviewAdjuster(gradient(64, 48))
        val shown = runBlocking { adjuster.render(exposure(10), PreviewQuality.FULL) }
        adjuster.markShown(shown)
        val shownPixels = pixelsOf(shown)

        val dropped = runBlocking { adjuster.render(exposure(50), PreviewQuality.FULL) }
        // Not marked as shown. The next render must still avoid the picture that is.
        val next = runBlocking { adjuster.render(exposure(-50), PreviewQuality.FULL) }
        assertNotSame(shown, next)
        assertSame("the dropped buffer is free to reuse", dropped, next)
        assertArrayEquals(shownPixels, pixelsOf(shown))
    }

    @Test
    fun aBitmapFromElsewhereIsIgnored() {
        val adjuster = PreviewAdjuster(gradient(32, 32))
        adjuster.markShown(gradient(32, 32))
        val result = runBlocking { adjuster.render(exposure(30), PreviewQuality.FULL) }
        assertEquals(32, result.width)
    }
}
