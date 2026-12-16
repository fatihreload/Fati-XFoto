package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.design.DesignFixtures.BLACK
import com.fatih.photoeditor.domain.design.DesignFixtures.RED
import com.fatih.photoeditor.domain.design.DesignFixtures.WHITE
import com.fatih.photoeditor.domain.model.Border
import com.fatih.photoeditor.domain.model.BrushKind
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.Frame
import com.fatih.photoeditor.domain.model.FrameStyle
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.TextAlign
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.domain.model.TextOutline
import com.fatih.photoeditor.domain.model.TextShadow
import com.fatih.photoeditor.domain.model.Watermark
import com.fatih.photoeditor.domain.model.WatermarkPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignSceneTest {

    private fun build(design: Design, w: Int = 1000, h: Int = 800) = DesignScene.build(design, w, h, FixedMeasurer)

    private fun text(vararg change: (TextElement) -> TextElement, text: String = "Halo"): Design {
        val element = change.fold(DesignFixtures.text(text, Placement(0.5f, 0.5f, 0.1f))) { e, f -> f(e) }
        return Design.None.added(element)
    }

    @Test
    fun anEmptyDesignDrawsNothing() {
        assertTrue(build(Design.None).isEmpty())
        assertTrue(DesignScene.build(DesignFixtures.rich(), 0, 100, FixedMeasurer).isEmpty())
    }

    @Test
    fun plainTextIsOneOperationPerLineAtTheRightSize() {
        val ops = build(text(text = "satu\ndua"))
        assertEquals(2, ops.size)
        val first = ops[0] as TextOp
        assertEquals("satu", first.text)
        // 0.1 of the shorter side (800).
        assertEquals(80f, first.size, 0.001f)
        assertEquals(WHITE, first.fill)
        assertNull(first.stroke)
        assertEquals(500f, first.transform.transX, 0.001f)
        assertEquals(400f, first.transform.transY, 0.001f)
        // The two lines are one line height apart.
        val second = ops[1] as TextOp
        assertEquals(80f * TextLayout.LINE_SPACING, second.y - first.y, 0.001f)
    }

    @Test
    fun theTextBlockIsCentredOnItsPoint() {
        val block = TextLayout.measure("ab\nabcd", com.fatih.photoeditor.domain.model.FontFamily.SANS, false, false, TextAlign.CENTER, 100f, FixedMeasurer)
        assertEquals(200f, block.width, 0.001f)
        assertEquals(236f, block.height, 0.001f)
        assertEquals(-50f, block.lefts[0], 0.001f)
        assertEquals(-100f, block.lefts[1], 0.001f)
        assertEquals(-block.height / 2f, block.baselines[0] - 0.8f * 100f - (118f - 100f) / 2f, 0.001f)
        val left = TextLayout.measure("ab\nabcd", com.fatih.photoeditor.domain.model.FontFamily.SANS, false, false, TextAlign.LEFT, 100f, FixedMeasurer)
        assertEquals(listOf(-100f, -100f), left.lefts)
        val right = TextLayout.measure("ab\nabcd", com.fatih.photoeditor.domain.model.FontFamily.SANS, false, false, TextAlign.RIGHT, 100f, FixedMeasurer)
        assertEquals(0f, right.lefts[0], 0.001f)
        assertEquals(-100f, right.lefts[1], 0.001f)
    }

    @Test
    fun anOutlineIsDrawnOutsideTheLetters() {
        val ops = build(text({ it.copy(outline = TextOutline(BLACK, 0.1f)) }))
        val op = ops.single() as TextOp
        assertEquals(BLACK, op.stroke)
        // Half of a centred stroke is hidden under the fill, so it is twice the wanted width.
        assertEquals(0.1f * 80f * 2f, op.strokeWidth, 0.001f)
    }

    @Test
    fun aHardShadowIsOneOffsetCopyUnderTheText() {
        val ops = build(text({ it.copy(shadow = TextShadow(BLACK, 50, 0.1f, 0.2f, 0f)) }))
        assertEquals(2, ops.size)
        val shadow = ops[0] as TextOp
        val main = ops[1] as TextOp
        assertEquals(BLACK, shadow.fill)
        assertEquals(0.5f, shadow.opacity, 0.001f)
        assertEquals(main.x + 8f, shadow.x, 0.001f)
        assertEquals(main.y + 16f, shadow.y, 0.001f)
    }

    @Test
    fun aSoftShadowStacksLayersThatAddUpToTheWantedOpacityAtTheCore() {
        val ops = build(text({ it.copy(shadow = TextShadow(BLACK, 60, 0f, 0f, 0.1f)) }))
        val shadows = ops.dropLast(1).map { it as TextOp }
        assertTrue(shadows.size >= 4)
        // Each layer is wider than the one before.
        assertEquals(shadows.map { it.strokeWidth }, shadows.map { it.strokeWidth }.sorted())
        assertTrue(shadows.last().strokeWidth > shadows.first().strokeWidth)
        var remaining = 1.0
        for (layer in shadows) remaining *= 1.0 - layer.opacity
        assertEquals(0.6, 1.0 - remaining, 0.001)
    }

    @Test
    fun theElementOpacityScalesEveryPartOfTheText() {
        val design = text(
            { it.copy(placement = it.placement.copy(opacity = 50), shadow = TextShadow(BLACK, 100, 0f, 0f, 0f), backdrop = RED) },
        )
        val ops = build(design)
        assertTrue(ops.first() is PathOp)
        assertEquals(0.5f, ops.first().opacity, 0.001f)
        assertEquals(0.5f, ops.last().opacity, 0.001f)
        assertEquals(0.5f, (ops[1] as TextOp).opacity, 0.001f)
    }

    @Test
    fun aBackdropIsABoxBehindTheTextBiggerThanIt() {
        val ops = build(text({ it.copy(backdrop = RED) }))
        val box = (ops.first() as PathOp).path.bounds()!!
        val block = TextLayout.measure("Halo", com.fatih.photoeditor.domain.model.FontFamily.SANS, false, false, TextAlign.CENTER, 80f, FixedMeasurer)
        assertTrue(box[2] - box[0] > block.width)
        assertTrue(box[3] - box[1] > block.height)
        assertEquals(RED, (ops.first() as PathOp).fill)
    }

    @Test
    fun theRotationAndPositionAreInTheTransform() {
        val ops = build(
            Design.None.added(DesignFixtures.text("x", Placement(0.25f, 0.75f, 0.1f, 90f))),
        )
        val t = ops.single().transform
        assertEquals(250f, t.transX, 0.001f)
        assertEquals(600f, t.transY, 0.001f)
        // A quarter turn maps the x axis onto the y axis.
        assertEquals(0f, t.mapX(10f, 0f) - t.transX, 0.001f)
        assertEquals(10f, t.mapY(10f, 0f) - t.transY, 0.001f)
    }

    @Test
    fun aStickerIsDrawnPartByPartAndSizedByTheShorterSide() {
        val heart = build(Design.None.added(DesignFixtures.sticker("heart")))
        assertEquals(StickerCatalog.find("heart")!!.parts.size, heart.size)
        val b = (heart.first() as PathOp).path.bounds()!!
        // 0.25 of 800 = 200 px wide box; the art stays inside it, centred on the origin.
        assertTrue(b[0] >= -100.5f && b[2] <= 100.5f && b[1] >= -100.5f && b[3] <= 100.5f)
    }

    @Test
    fun aTintReplacesTheTintablePartsOnly() {
        val untinted = build(Design.None.added(DesignFixtures.sticker("heart"))).map { (it as PathOp).fill }
        val tinted = build(Design.None.added(DesignFixtures.sticker("heart").copy(tint = 0xFF0000FF.toInt()))).map { (it as PathOp).fill }
        assertEquals(0xFF0000FF.toInt(), tinted[0])
        assertEquals("the white highlight stays", untinted[1], tinted[1])
        val shaded = StickerPart(PathParser.parse("M 0 0 L 1 0 L 1 1 Z")!!, 0xFF000000.toInt(), tintable = true, shade = 0.5f)
        assertEquals(0xFF7F7F7F.toInt(), shaded.colorFor(0xFFFFFFFF.toInt()))
    }

    @Test
    fun aFlippedStickerIsMirrored() {
        fun left(flipped: Boolean) =
            (build(Design.None.added(DesignFixtures.sticker("arrow").copy(flipped = flipped))).first() as PathOp).path.coords[0]
        assertEquals(-left(false), left(true), 0.001f)
    }

    @Test
    fun anUnknownStickerDrawsNothing() {
        assertTrue(build(Design.None.added(DesignFixtures.sticker("unknown"))).isEmpty())
    }

    @Test
    fun everyShapeMakesAPathInsideItsBox() {
        for (kind in ShapeKind.entries) {
            val ops = build(Design.None.added(DesignFixtures.shape(kind)))
            assertTrue("$kind", ops.isNotEmpty())
            val half = 0.3f * 800f / 2f + 1f
            for (op in ops) {
                val b = (op as PathOp).path.bounds()!!
                val limit = if (kind.isLinear) 0.4f * 800f / 2f + 1f else half
                assertTrue("$kind width ${b[0]}..${b[2]}", b[0] >= -limit && b[2] <= limit)
            }
        }
    }

    @Test
    fun anArrowIsAShaftAndAHead() {
        val ops = build(Design.None.added(DesignFixtures.shape(ShapeKind.ARROW)))
        assertEquals(2, ops.size)
        val shaft = ops[0] as PathOp
        val head = ops[1] as PathOp
        assertNull(shaft.fill)
        assertNotNull(shaft.stroke)
        assertEquals(RED, head.fill)
        assertTrue("the shaft stops inside the head", shaft.path.coords[2] < head.path.bounds()!![2])
    }

    @Test
    fun aRoundedShapeUsesTheCorner() {
        val sharp = DesignFixtures.shape(ShapeKind.ROUNDED).copy(corner = 0f)
        val pill = DesignFixtures.shape(ShapeKind.ROUNDED).copy(corner = 1f)
        assertEquals(5, (build(Design.None.added(sharp)).single() as PathOp).path.verbs.size)
        assertTrue((build(Design.None.added(pill)).single() as PathOp).path.verbs.size > 5)
    }

    @Test
    fun aDrawingIsDrawnInPicturePixelsWithTheBrushLook() {
        val points = floatArrayOf(0.1f, 0.1f, 0.5f, 0.2f, 0.9f, 0.1f)
        fun ops(brush: BrushKind) = build(Design.None.added(DesignFixtures.stroke(*points, brush = brush)))

        val pen = ops(BrushKind.PEN).single() as PathOp
        assertEquals(RED, pen.stroke)
        assertEquals(0.02f * 800f, pen.strokeWidth, 0.001f)
        assertEquals(LineCap.ROUND, pen.cap)
        assertEquals(1f, pen.opacity, 0f)
        assertEquals(100f, pen.path.coords[0], 0.001f)
        assertEquals(80f, pen.path.coords[1], 0.001f)

        val highlighter = ops(BrushKind.HIGHLIGHTER).single() as PathOp
        assertEquals(LineCap.SQUARE, highlighter.cap)
        assertEquals(0.4f, highlighter.opacity, 0.001f)
        assertEquals(0.85f, (ops(BrushKind.MARKER).single() as PathOp).opacity, 0.001f)

        val neon = ops(BrushKind.NEON)
        assertTrue(neon.size >= 4)
        assertEquals("the core is the brightest and white", WHITE, (neon.last() as PathOp).stroke)
        assertEquals("the glow is wider than the line", true, (neon.first() as PathOp).strokeWidth > (neon[3] as PathOp).strokeWidth)
    }

    @Test
    fun aTapMakesADotForEveryBrush() {
        for (brush in BrushKind.entries) {
            val ops = build(Design.None.added(DesignFixtures.stroke(0.5f, 0.5f, brush = brush)))
            assertTrue("$brush", ops.isNotEmpty())
            for (op in ops) {
                val b = (op as PathOp).path.bounds()!!
                assertEquals("$brush is centred", 500f, (b[0] + b[2]) / 2f, 0.01f)
                assertEquals("$brush is centred", 400f, (b[1] + b[3]) / 2f, 0.01f)
            }
        }
    }

    @Test
    fun aSmoothedLineStartsAndEndsOnItsFirstAndLastPoint() {
        val path = DesignScene.smooth(floatArrayOf(0f, 10f, 20f, 30f), floatArrayOf(0f, 10f, 0f, 10f))
        assertEquals(0f, path.coords[0], 0f)
        assertEquals(30f, path.coords[path.coords.size - 2], 0f)
        assertEquals(10f, path.coords[path.coords.size - 1], 0f)
    }

    @Test
    fun theElementsAreDrawnInOrderBetweenTheFrameAndTheWatermark() {
        val design = DesignFixtures.rich()
        val ops = build(design)
        val frameOps = FrameScene.frame(design.frame!!, 1000f, 800f).size
        val borderOps = FrameScene.border(design.border!!, 1000f, 800f).size
        assertEquals(BLACK, (ops.first() as PathOp).fill)
        assertTrue(ops.size > frameOps + borderOps + 4)
        val last = ops.last() as TextOp
        assertEquals("© Fati-X", last.text)
        assertEquals(WHITE, last.fill)
    }

    // ---- frames, borders, watermarks -----------------------------------------------------

    @Test
    fun everyFrameStyleStaysInsideThePictureAndDrawsSomething() {
        for (style in FrameStyle.entries) {
            for ((w, h) in listOf(1000 to 800, 600 to 1200, 400 to 400)) {
                for (thickness in listOf(Frame.MIN_THICKNESS, 0.08f, Frame.MAX_THICKNESS)) {
                    val ops = FrameScene.frame(Frame(style, BLACK, WHITE, thickness), w.toFloat(), h.toFloat())
                    assertTrue("$style", ops.isNotEmpty())
                    for (op in ops) {
                        val b = (op as PathOp).path.bounds()!!
                        val slack = (op.strokeWidth / 2f) + 1f
                        assertTrue("$style $w x $h bounds ${b.toList()}", b[0] >= -slack && b[1] >= -slack && b[2] <= w + slack && b[3] <= h + slack)
                    }
                }
            }
        }
    }

    @Test
    fun aPolaroidLeavesAWindowAndAHeavierBottom() {
        val ops = FrameScene.frame(Frame(FrameStyle.POLAROID, WHITE, BLACK, 0.05f), 1000f, 800f)
        val band = ops[0] as PathOp
        assertTrue(band.path.evenOdd)
        val window = (ops[1] as PathOp).path.bounds()!!
        assertEquals(40f, window[0], 0.001f)
        assertEquals(40f, window[1], 0.001f)
        assertEquals(960f, window[2], 0.001f)
        assertEquals(800f - 3 * 40f, window[3], 0.001f)
    }

    @Test
    fun aFilmStripHasHolesAlongBothEdges() {
        val ops = FrameScene.frame(Frame(FrameStyle.FILM, BLACK, WHITE, 0.05f), 1000f, 800f)
        val holes = ops[1] as PathOp
        assertEquals(WHITE, holes.fill)
        val perRow = holes.path.verbs.count { it == PathData.MOVE } / 2
        assertTrue("$perRow holes along each edge", perRow > 10)
    }

    @Test
    fun aBorderIsARingAndRoundsTheCorners() {
        val ring = FrameScene.border(Border(RED, 0.05f, 0f), 1000f, 800f).single() as PathOp
        assertTrue(ring.path.evenOdd)
        assertEquals(RED, ring.fill)
        val plain = ring.path.verbs.size
        val rounded = (FrameScene.border(Border(RED, 0.05f, 0.1f), 1000f, 800f).single() as PathOp).path.verbs.size
        assertTrue(rounded > plain)
        assertNotNull(FrameScene.border(Border(RED, 0f, 0.1f), 1000f, 800f).single())
    }

    @Test
    fun aWatermarkSitsInItsCornerWithAMargin() {
        fun at(position: WatermarkPosition): TextOp {
            val ops = FrameScene.watermark(Watermark("ABCD", position = position, size = 0.05f), 1000f, 800f, FixedMeasurer)
            return ops.last() as TextOp
        }
        val size = 40f
        val width = 4 * size * 0.5f
        assertEquals(24f, at(WatermarkPosition.TOP_LEFT).x, 0.001f)
        assertEquals(1000f - 24f - width, at(WatermarkPosition.BOTTOM_RIGHT).x, 0.001f)
        assertEquals((1000f - width) / 2f, at(WatermarkPosition.CENTER).x, 0.001f)
        assertEquals(24f + 0.8f * size, at(WatermarkPosition.TOP).y, 0.001f)
        assertEquals(800f - 24f - 0.2f * size, at(WatermarkPosition.BOTTOM).y, 0.001f)
        assertEquals(0.55f, at(WatermarkPosition.CENTER).opacity, 0.001f)
    }

    @Test
    fun aTiledWatermarkFillsThePictureWithTurnedCopiesButNeverTooMany() {
        val ops = FrameScene.watermark(Watermark("© Saya", tiled = true), 1000f, 800f, FixedMeasurer)
        assertTrue(ops.size > 10)
        assertTrue(ops.all { (it as TextOp).text == "© Saya" })
        assertEquals(1000f / 2f, ops.first().transform.transX, 0.001f)
        // A tiny mark on a huge picture would need thousands of copies; the spacing grows instead.
        val huge = FrameScene.watermark(Watermark("x", size = Watermark.MIN_SIZE, tiled = true), 8000f, 6000f, FixedMeasurer)
        assertTrue("${huge.size} copies", huge.size <= 700)
    }
}
