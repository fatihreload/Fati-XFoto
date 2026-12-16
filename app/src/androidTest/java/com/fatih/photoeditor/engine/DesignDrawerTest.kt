package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.domain.design.DesignDefaults
import com.fatih.photoeditor.domain.design.DesignScene
import com.fatih.photoeditor.domain.design.StickerCatalog
import com.fatih.photoeditor.domain.model.BrushKind
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.FontFamily
import com.fatih.photoeditor.domain.model.FrameStyle
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StickerElement
import com.fatih.photoeditor.domain.model.Watermark
import com.fatih.photoeditor.domain.model.WatermarkPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** The design drawn onto real bitmaps, the way the preview and the export do it. */
@RunWith(AndroidJUnit4::class)
class DesignDrawerTest {

    private val red = 0xFFFF0000.toInt()
    private val grey = 0xFF808080.toInt()

    private fun filled(width: Int, height: Int, color: Int = Color.WHITE): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }

    private fun differing(bitmap: Bitmap, from: Int, left: Int = 0, top: Int = 0, right: Int = bitmap.width, bottom: Int = bitmap.height): Int {
        var count = 0
        for (y in top until bottom) for (x in left until right) if (bitmap.getPixel(x, y) != from) count++
        return count
    }

    private fun disc(size: Float, opacity: Int = 100): Design {
        val shape = DesignDefaults.shape(ShapeKind.ELLIPSE, red).copy(
            placement = Placement(0.5f, 0.5f, size, 0f, opacity),
            aspect = 1f,
        )
        return Design.None.added(shape)
    }

    @Test
    fun anEmptyDesignLeavesEveryPixelAlone() {
        val bitmap = filled(60, 40, grey)
        DesignExporter.apply(bitmap, Design.None)
        assertEquals(0, differing(bitmap, grey))
    }

    @Test
    fun aFilledShapeColoursItsCentreAndNotTheCorners() {
        val bitmap = filled(100, 100)
        DesignExporter.apply(bitmap, disc(0.5f))
        assertEquals(red, bitmap.getPixel(50, 50))
        assertEquals(Color.WHITE, bitmap.getPixel(2, 2))
        assertEquals(Color.WHITE, bitmap.getPixel(97, 97))
    }

    @Test
    fun opacityMixesTheShapeWithThePhoto() {
        val bitmap = filled(100, 100)
        DesignExporter.apply(bitmap, disc(0.5f, opacity = 50))
        val pixel = bitmap.getPixel(50, 50)
        assertEquals(255, Color.red(pixel))
        assertTrue("green ${Color.green(pixel)}", abs(Color.green(pixel) - 128) <= 8)
        assertTrue("blue ${Color.blue(pixel)}", abs(Color.blue(pixel) - 128) <= 8)
    }

    @Test
    fun aTextDrawsItsLetters() {
        val bitmap = filled(200, 100)
        val text = DesignDefaults.text("HALO", Color.BLACK).let { it.copy(placement = it.placement.copy(size = 0.3f)) }
        DesignExporter.apply(bitmap, Design.None.added(text))
        val dark = differing(bitmap, Color.WHITE)
        assertTrue("dark pixels: $dark", dark > 40)
        // Centred: nothing in the outer corners.
        assertEquals(0, differing(bitmap, Color.WHITE, 0, 0, 20, 20))
    }

    @Test
    fun aLineFollowsItsPathAndNothingElse() {
        val bitmap = filled(200, 100)
        val stroke = DesignDefaults.stroke(
            BrushKind.PEN, red, size = 100, opacity = 100,
            xs = floatArrayOf(0.2f, 0.5f, 0.8f), ys = floatArrayOf(0.5f, 0.5f, 0.5f), width = 200, height = 100,
        )!!
        DesignExporter.apply(bitmap, Design.None.added(stroke))
        val on = bitmap.getPixel(100, 50)
        assertTrue("red channel", Color.red(on) > 200)
        assertTrue("green channel", Color.green(on) < 80)
        assertEquals(Color.WHITE, bitmap.getPixel(100, 10))
        assertEquals(Color.WHITE, bitmap.getPixel(10, 50))
    }

    @Test
    fun aFrameKeepsTheMiddleOfThePhoto() {
        val photo = 0xFF2244AA.toInt()
        val bitmap = filled(200, 150, photo)
        DesignExporter.apply(bitmap, Design.None.copy(frame = DesignDefaults.frame(FrameStyle.POLAROID)))
        assertEquals(photo, bitmap.getPixel(100, 70))
        assertFalse("the edge is painted", bitmap.getPixel(1, 1) == photo)
    }

    @Test
    fun aWatermarkAppearsWhereItWasAskedFor() {
        val bitmap = filled(200, 100)
        val mark = Watermark("WWWW", color = Color.BLACK, opacity = 100, size = 0.1f, position = WatermarkPosition.BOTTOM_RIGHT)
        DesignExporter.apply(bitmap, Design.None.copy(watermark = mark))
        assertTrue(differing(bitmap, Color.WHITE, 100, 50, 200, 100) > 10)
        assertEquals(0, differing(bitmap, Color.WHITE, 0, 0, 100, 50))
    }

    @Test
    fun aTiledWatermarkCoversTheWholePhoto() {
        val bitmap = filled(200, 100)
        val mark = Watermark("WWWW", color = Color.BLACK, opacity = 100, size = 0.1f, tiled = true)
        DesignExporter.apply(bitmap, Design.None.copy(watermark = mark))
        assertTrue(differing(bitmap, Color.WHITE, 0, 0, 100, 50) > 10)
        assertTrue(differing(bitmap, Color.WHITE, 100, 50, 200, 100) > 10)
    }

    @Test
    fun theDrawerAndTheExporterAgreePixelForPixel() {
        val design = disc(0.4f).let {
            it.added(DesignDefaults.text("Tes", Color.BLACK)).added(DesignDefaults.sticker("star"))
        }
        val viaExporter = filled(120, 90)
        DesignExporter.apply(viaExporter, design)
        val direct = filled(120, 90)
        DesignDrawer().draw(Canvas(direct), DesignScene.build(design, 120, 90, AndroidTextMeasurer))
        for (y in 0 until 90) for (x in 0 until 120) {
            assertEquals("($x,$y)", direct.getPixel(x, y), viaExporter.getPixel(x, y))
        }
    }

    @Test
    fun everyStickerDrawsSomething() {
        for (sticker in StickerCatalog.all) {
            val bitmap = filled(100, 100, grey)
            val element = StickerElement("E1", Placement(0.5f, 0.5f, 0.8f), sticker.id)
            DesignExporter.apply(bitmap, Design.None.added(element))
            assertTrue("${sticker.id} left no mark", differing(bitmap, grey) > 100)
        }
    }

    @Test
    fun longerTextMeasuresWider() {
        val narrow = AndroidTextMeasurer.width("iiiiiiiiii", FontFamily.SANS, bold = false, italic = false, size = 50f)
        val wide = AndroidTextMeasurer.width("WWWWWWWWWW", FontFamily.SANS, bold = false, italic = false, size = 50f)
        assertTrue("$narrow < $wide", narrow < wide)
        assertTrue(AndroidTextMeasurer.ascent(FontFamily.SANS, bold = false, italic = false) > 0f)
        assertTrue(AndroidTextMeasurer.descent(FontFamily.SANS, bold = false, italic = false) >= 0f)
    }

    @Test
    fun everyFontFamilyMeasuresText() {
        // A family this phone lacks falls back to the default one, so none may measure as nothing.
        for (font in FontFamily.entries) {
            val width = AndroidTextMeasurer.width("Halo dunia", font, bold = true, italic = true, size = 40f)
            assertTrue("$font measured $width", width > 0f)
        }
    }
}
