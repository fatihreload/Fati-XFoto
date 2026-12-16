package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.model.BrushKind
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StrokeElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignDefaultsTest {

    @Test
    fun thePaletteIsOpaqueAndHasNoRepeats() {
        assertTrue(DesignDefaults.PALETTE.all { (it ushr 24) == 0xFF })
        assertEquals(DesignDefaults.PALETTE.size, DesignDefaults.PALETTE.toSet().size)
        assertEquals(DesignDefaults.WHITE, DesignDefaults.PALETTE[0])
        assertEquals(DesignDefaults.BLACK, DesignDefaults.PALETTE[1])
    }

    @Test
    fun newElementsAreValidWhenAdded() {
        var design = Design.None
        design = design.added(DesignDefaults.text("Halo"))
        design = design.added(DesignDefaults.sticker("star"))
        for (kind in ShapeKind.entries) design = design.added(DesignDefaults.shape(kind, 0xFFE63946.toInt()))
        assertEquals(2 + ShapeKind.entries.size, design.elements.size)
        assertTrue(design.isValid)
    }

    @Test
    fun everyFrameStyleHasValidStartingColoursAndABorderAndWatermarkToo() {
        for (style in com.fatih.photoeditor.domain.model.FrameStyle.entries) {
            val frame = DesignDefaults.frame(style)
            assertEquals(style, frame.style)
            assertTrue("$style", frame.isValid)
        }
        assertTrue(DesignDefaults.border().isValid)
        assertTrue(DesignDefaults.watermark("© Saya").isValid)
        assertTrue(Design(frame = DesignDefaults.frame(com.fatih.photoeditor.domain.model.FrameStyle.FILM), border = DesignDefaults.border(), watermark = DesignDefaults.watermark("x")).isValid)
    }

    @Test
    fun brushSizesGrowWithTheSliderAndStayInRange() {
        for (brush in BrushKind.entries) {
            var last = 0f
            for (size in DesignDefaults.MIN_BRUSH_SIZE..DesignDefaults.MAX_BRUSH_SIZE) {
                val width = DesignDefaults.brushWidth(brush, size)
                assertTrue("$brush $size", width > last && width in StrokeElement.MIN_WIDTH..StrokeElement.MAX_WIDTH)
                last = width
            }
        }
        assertTrue(DesignDefaults.brushWidth(BrushKind.HIGHLIGHTER, 25) > DesignDefaults.brushWidth(BrushKind.PEN, 25))
        assertEquals(DesignDefaults.brushWidth(BrushKind.PEN, 1), DesignDefaults.brushWidth(BrushKind.PEN, -5), 0f)
    }

    @Test
    fun aLongScribbleIsCutDownToTheLimitAndStaysValid() {
        val n = 5000
        val xs = FloatArray(n) { 0.1f + 0.8f * it / n }
        val ys = FloatArray(n) { 0.5f + 0.3f * kotlin.math.sin(it / 7.0).toFloat() }
        val stroke = DesignDefaults.stroke(BrushKind.PEN, 0xFFFF0000.toInt(), 25, 100, xs, ys, 1000, 800)!!
        assertTrue(stroke.pointCount in 2..StrokeElement.MAX_POINTS)
        assertTrue(Design.None.added(stroke).strokes.size == 1)
    }

    @Test
    fun aStraightFingerLineKeepsJustItsEnds() {
        val xs = FloatArray(100) { 0.1f + it * 0.008f }
        val ys = FloatArray(100) { 0.4f }
        val stroke = DesignDefaults.stroke(BrushKind.MARKER, 0xFF00FF00.toInt(), 10, 100, xs, ys, 1000, 1000)!!
        assertEquals(2, stroke.pointCount)
        assertEquals(0.1f, stroke.points[0], 0.0001f)
        assertEquals(0.892f, stroke.points[2], 0.0001f)
    }

    @Test
    fun aTapIsADotAndNothingIsNothing() {
        val dot = DesignDefaults.stroke(BrushKind.NEON, 0xFFFFFFFF.toInt(), 25, 100, floatArrayOf(0.5f), floatArrayOf(0.5f), 1000, 800)
        assertEquals(1, dot?.pointCount)
        assertNull(DesignDefaults.stroke(BrushKind.PEN, 0xFFFFFFFF.toInt(), 25, 100, floatArrayOf(), floatArrayOf(), 1000, 800))
        assertNull(DesignDefaults.stroke(BrushKind.PEN, 0xFFFFFFFF.toInt(), 25, 100, floatArrayOf(0.5f), floatArrayOf(), 1000, 800))
        assertNull(DesignDefaults.stroke(BrushKind.PEN, 0xFFFFFFFF.toInt(), 25, 100, floatArrayOf(Float.NaN), floatArrayOf(0.5f), 1000, 800))
    }

    @Test
    fun pointsFarOutsideThePictureAreHeldInRange() {
        val stroke = DesignDefaults.stroke(BrushKind.PEN, 0xFFFFFFFF.toInt(), 25, 100, floatArrayOf(-9f, 9f), floatArrayOf(0.5f, 0.5f), 1000, 800)
        assertNotNull(stroke)
        assertEquals(listOf(-0.5f, 0.5f, 1.5f, 0.5f), stroke!!.points)
        assertTrue(stroke.copy(id = "E1").isValid)
    }
}
