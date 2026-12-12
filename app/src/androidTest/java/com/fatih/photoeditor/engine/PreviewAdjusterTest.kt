package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.adjust.AdjustmentPipeline
import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.lut.BuiltInLuts
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.FilterSelection
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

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

    // ---- Stage 4: effects and filters -------------------------------------------------------

    private fun flat(width: Int, height: Int, level: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(Color.rgb(level, level, level))
        }

    private fun spec(state: EditState) = RenderSpec.of(state) { BuiltInLuts.lut(it) }

    @Test
    fun aVignetteDarkensTheCornersOfTheWholePhotoAtEverySize() {
        val state = EditState(effects = Effects.None.with(EffectKind.VIGNETTE, -80))
        for ((w, h) in listOf(64 to 48, 1500 to 1000)) {
            val adjuster = PreviewAdjuster(flat(w, h, 150))
            for (quality in PreviewQuality.entries) {
                val result = runBlocking { adjuster.render(spec(state), quality) }
                val centre = result.getPixel(result.width / 2, result.height / 2) and 0xFF
                val corner = result.getPixel(0, 0) and 0xFF
                assertTrue("${w}x$h $quality: corner $corner centre $centre", corner < centre - 30)
            }
        }
    }

    @Test
    fun theVignetteFollowsTheCropOfTheStateNotTheWholePhoto() {
        // With a crop, the corner of the whole photo is no longer a corner of the picture.
        val wholeSpec = spec(EditState(effects = Effects.None.with(EffectKind.VIGNETTE, -80)))
        val cropped = spec(
            EditState(
                effects = Effects.None.with(EffectKind.VIGNETTE, -80),
                crop = CropRect(0.25f, 0.25f, 0.75f, 0.75f),
            ),
        )
        val adjuster = PreviewAdjuster(flat(100, 100, 150))
        val whole = runBlocking { adjuster.render(wholeSpec, PreviewQuality.FULL) }
        val wholeCorner = whole.getPixel(25, 25) and 0xFF
        val withCrop = runBlocking { adjuster.render(cropped, PreviewQuality.FULL) }
        val cropCorner = withCrop.getPixel(25, 25) and 0xFF
        assertTrue("the crop corner ($cropCorner) is darker than the same spot without a crop ($wholeCorner)", cropCorner < wholeCorner)
    }

    @Test
    fun aFilterRendersAtBothQualities() {
        val state = EditState(filter = FilterSelection("bw", 100))
        val adjuster = PreviewAdjuster(gradient(2000, 1000))
        for (quality in PreviewQuality.entries) {
            val result = runBlocking { adjuster.render(spec(state), quality) }
            val pixel = result.getPixel(result.width / 2, result.height / 2)
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            assertTrue("black and white at $quality", abs(r - g) <= 2 && abs(g - b) <= 2)
        }
    }

    @Test
    fun anIdentitySpecKeepsThePicture() {
        val source = gradient(40, 30)
        val result = runBlocking { PreviewAdjuster(source).render(spec(EditState()), PreviewQuality.FULL) }
        assertArrayEquals(pixelsOf(source), pixelsOf(result))
        assertFalse(spec(EditState(filter = FilterSelection("bw", 100))).isIdentity)
    }
}
