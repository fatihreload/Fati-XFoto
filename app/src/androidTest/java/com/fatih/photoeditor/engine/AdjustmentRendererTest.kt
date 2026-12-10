package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.adjust.AdjustmentPipeline
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The renderer splits the picture into bands and runs them on several threads. Whatever
 * the split, the result must equal the plain single-pass pipeline, pixel for pixel.
 */
@RunWith(AndroidJUnit4::class)
class AdjustmentRendererTest {

    private val busy = Adjustments.None
        .withValue(AdjustmentKind.EXPOSURE, 35)
        .withValue(AdjustmentKind.CONTRAST, 20)
        .withValue(AdjustmentKind.HIGHLIGHTS, -40)
        .withValue(AdjustmentKind.SHADOWS, 50)
        .withValue(AdjustmentKind.SATURATION, -25)
        .withValue(AdjustmentKind.VIBRANCE, 60)
        .withValue(AdjustmentKind.TEMPERATURE, 30)
        .withValue(AdjustmentKind.TINT, -15)

    /** Opaque, smoothly varying colours that touch shadows, mid-tones and highlights. */
    private fun gradient(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val dx = maxOf(1, width - 1)
        val dy = maxOf(1, height - 1)
        val dxy = maxOf(1, width + height - 2)
        for (y in 0 until height) for (x in 0 until width) {
            bitmap.setPixel(x, y, Color.rgb(x * 255 / dx, y * 255 / dy, (x + y) * 255 / dxy))
        }
        return bitmap
    }

    private fun pixelsOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels
    }

    private fun expected(source: Bitmap, adjustments: Adjustments): IntArray =
        pixelsOf(source).also { AdjustmentPipeline(adjustments).process(it) }

    private fun blank(source: Bitmap): Bitmap =
        Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)

    @Test
    fun renderEqualsThePipelineForEveryShapeOfPicture() {
        // Wide, narrow and tall, tiny, and sizes that do not divide into whole bands.
        for ((w, h) in listOf(301 to 157, 64 to 1000, 5 to 3, 1 to 1, 1000 to 7)) {
            val source = gradient(w, h)
            val target = blank(source)
            runBlocking { AdjustmentRenderer.render(source, target, busy) }
            assertArrayEquals("${w}x$h", expected(source, busy), pixelsOf(target))
        }
    }

    @Test
    fun applyInPlaceGivesTheSameResultAsRender() {
        val source = gradient(120, 90)
        val copy = source.copy(Bitmap.Config.ARGB_8888, true)!!
        runBlocking { AdjustmentRenderer.applyInPlace(copy, busy) }
        assertArrayEquals(expected(source, busy), pixelsOf(copy))
    }

    @Test
    fun renderNeverChangesTheSource() {
        val source = gradient(80, 60)
        val before = pixelsOf(source)
        runBlocking { AdjustmentRenderer.render(source, blank(source), busy) }
        assertArrayEquals(before, pixelsOf(source))
    }

    @Test
    fun noAdjustmentsCopiesThePicture() {
        val source = gradient(50, 40)
        val target = blank(source)
        runBlocking { AdjustmentRenderer.render(source, target, Adjustments.None) }
        assertArrayEquals(pixelsOf(source), pixelsOf(target))
    }

    @Test
    fun aTargetOfAnotherSizeIsRefused() {
        val source = gradient(10, 10)
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { AdjustmentRenderer.render(source, gradient(10, 11), busy) }
        }
    }

    @Test
    fun anImmutableTargetIsRefused() {
        val source = gradient(10, 10)
        val frozen = source.copy(Bitmap.Config.ARGB_8888, false)!!
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { AdjustmentRenderer.render(source, frozen, busy) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { AdjustmentRenderer.applyInPlace(frozen, busy) }
        }
    }
}
