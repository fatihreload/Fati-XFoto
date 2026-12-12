package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.adjust.ImagePipeline
import com.fatih.photoeditor.domain.adjust.PixelPipeline
import com.fatih.photoeditor.domain.geometry.FrameInfo
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/**
 * Effects look at the rows around a pixel, and the renderer cuts the picture into strips for
 * several threads and writes back into the same bitmap. Whatever the split, the result must equal
 * processing the whole picture at once, pixel for pixel.
 */
@RunWith(AndroidJUnit4::class)
class EffectsRendererTest {

    private val everything = Effects.None
        .with(EffectKind.NOISE_REDUCTION, 40)
        .with(EffectKind.CLARITY, 30)
        .with(EffectKind.TEXTURE, 25)
        .with(EffectKind.SHARPNESS, 50)
        .with(EffectKind.DEHAZE, 40)
        .with(EffectKind.VIGNETTE, -40)
        .with(EffectKind.GRAIN, 30)

    private val neighbours = Effects.None
        .with(EffectKind.NOISE_REDUCTION, 80)
        .with(EffectKind.TEXTURE, 80)
        .with(EffectKind.SHARPNESS, 80)

    private val colour = PixelPipeline(Adjustments(exposure = 10, contrast = 15, saturation = 10))

    /** A smooth picture with a little noise on top, so every effect has something to do. */
    private fun photo(width: Int, height: Int): Bitmap {
        val random = Random(width * 31 + height)
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            fun channel(base: Int) = (base + random.nextInt(-6, 7)).coerceIn(0, 255)
            val r = channel(40 + 170 * x / maxOf(1, width - 1))
            val g = channel(40 + 170 * y / maxOf(1, height - 1))
            val b = channel(if ((x / 7 + y / 7) % 2 == 0) 90 else 170)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            it.setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    private fun pixelsOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels
    }

    private fun blank(source: Bitmap): Bitmap =
        Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)

    private fun cases(width: Int, height: Int): List<Pair<String, ImagePipeline>> = listOf(
        "all effects" to ImagePipeline(colour, everything, FrameInfo.identity(width, height), width),
        // A frame far larger than the bitmap gives the widest halo, which is what strips must handle.
        "wide halo" to ImagePipeline(PixelPipeline(), neighbours, FrameInfo.identity(4000, 3000), width),
        "colour and sharpness" to ImagePipeline(
            colour, Effects.None.with(EffectKind.SHARPNESS, 60), FrameInfo.identity(width, height), width,
        ),
        "colour only" to ImagePipeline(colour, Effects.None, FrameInfo.identity(width, height), width),
    )

    @Test
    fun renderEqualsTheWholePictureForEveryShapeOfPicture() {
        // Wide, narrow and tall, tiny, and sizes that do not divide into whole bands or strips.
        for ((w, h) in listOf(301 to 157, 64 to 1000, 33 to 500, 5 to 3, 1 to 40, 640 to 480)) {
            val source = photo(w, h)
            val before = pixelsOf(source)
            for ((name, pipeline) in cases(w, h)) {
                val expected = if (pipeline.colorOnly) {
                    before.copyOf().also { colour.process(it) }
                } else {
                    pipeline.processAll(before.copyOf(), h)
                }
                val target = blank(source)
                runBlocking { EffectsRenderer.render(source, target, pipeline) }
                assertArrayEquals("$name ${w}x$h", expected, pixelsOf(target))
                assertArrayEquals("the source stays as it was: $name ${w}x$h", before, pixelsOf(source))
            }
        }
    }

    @Test
    fun applyInPlaceEqualsRender() {
        // Writing into the bitmap being read is where a neighbour row could already be replaced.
        for ((w, h) in listOf(301 to 157, 64 to 1000, 5 to 3, 640 to 480)) {
            for ((name, pipeline) in cases(w, h)) {
                val source = photo(w, h)
                val rendered = blank(source)
                runBlocking { EffectsRenderer.render(source, rendered, pipeline) }
                runBlocking { EffectsRenderer.applyInPlace(source, pipeline) }
                assertArrayEquals("$name ${w}x$h", pixelsOf(rendered), pixelsOf(source))
            }
        }
    }

    @Test
    fun anImmutableTargetIsRefused() {
        val source = photo(8, 8)
        val frozen = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, false)!!
        val pipeline = cases(8, 8).first().second
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { EffectsRenderer.render(source, frozen, pipeline) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { EffectsRenderer.applyInPlace(frozen, pipeline) }
        }
    }

    @Test
    fun aTargetOfAnotherSizeIsRefused() {
        val source = photo(8, 8)
        val pipeline = cases(8, 8).first().second
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { EffectsRenderer.render(source, Bitmap.createBitmap(9, 8, Bitmap.Config.ARGB_8888), pipeline) }
        }
    }
}
