package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.design.DesignFixtures.rich
import com.fatih.photoeditor.domain.model.Border
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.Frame
import com.fatih.photoeditor.domain.model.FrameStyle
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.ShapeElement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StickerElement
import com.fatih.photoeditor.domain.model.StrokeElement
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.domain.model.Watermark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignModelTest {

    private fun filled(count: Int): Design {
        var design = Design.None
        repeat(count) { design = design.added(DesignFixtures.sticker()) }
        return design
    }

    @Test
    fun anEmptyDesignIsNothing() {
        assertTrue(Design.None.isNone)
        assertTrue(Design.None.isValid)
        assertFalse(Design.None.copy(border = Border()).isNone)
    }

    @Test
    fun addedElementsGetNewIdsInOrder() {
        val design = Design.None.added(DesignFixtures.text()).added(DesignFixtures.sticker())
        assertEquals(listOf("E1", "E2"), design.elements.map { it.id })
        assertEquals(3, design.nextId)
        assertTrue(design.isValid)
    }

    @Test
    fun anIdIsNeverReusedAfterARemoval() {
        val design = Design.None.added(DesignFixtures.text()).removed("E1").added(DesignFixtures.text())
        assertEquals(listOf("E2"), design.elements.map { it.id })
    }

    @Test
    fun anInvalidElementIsNotAdded() {
        assertEquals(Design.None, Design.None.added(DesignFixtures.text("   ")))
        assertEquals(Design.None, Design.None.added(DesignFixtures.text("")))
        assertEquals(Design.None, Design.None.added(DesignFixtures.text("a".repeat(TextElement.MAX_LENGTH + 1))))
        assertEquals(Design.None, Design.None.added(DesignFixtures.text("x", Placement(size = 0f))))
        assertEquals(Design.None, Design.None.added(DesignFixtures.sticker("Not Valid!")))
        assertEquals(Design.None, Design.None.added(DesignFixtures.stroke()))
    }

    @Test
    fun aSinglePointIsAValidDot() {
        val design = Design.None.added(DesignFixtures.stroke(0.5f, 0.5f))
        assertEquals(1, design.strokes.size)
        assertEquals(1, design.pointCount)
    }

    @Test
    fun aLineNeedsAStrokeAndAShapeNeedsAFillOrAStroke() {
        val noStroke = DesignFixtures.shape(ShapeKind.LINE).copy(stroke = null)
        assertFalse(noStroke.isValid)
        assertFalse(DesignFixtures.shape(ShapeKind.RECTANGLE).copy(fill = null, stroke = null).isValid)
        assertFalse(DesignFixtures.shape(ShapeKind.RECTANGLE).copy(fill = null, stroke = 0xFF000000.toInt(), strokeWidth = 0f).isValid)
        assertTrue(DesignFixtures.shape(ShapeKind.RECTANGLE).copy(fill = null, stroke = 0xFF000000.toInt(), strokeWidth = 0.01f).isValid)
    }

    @Test
    fun theNumberOfObjectsAndStrokesIsLimited() {
        val full = filled(Design.MAX_OBJECTS + 5)
        assertEquals(Design.MAX_OBJECTS, full.placed.size)
        assertFalse(full.canAdd(DesignFixtures.text()))
        assertEquals(full, full.duplicated("E1"))

        var lines = Design.None
        repeat(Design.MAX_STROKES + 3) { lines = lines.added(DesignFixtures.stroke(0.1f, 0.1f, 0.2f, 0.2f)) }
        assertEquals(Design.MAX_STROKES, lines.strokes.size)
        assertTrue(lines.isValid)
    }

    @Test
    fun theTotalNumberOfStrokePointsIsLimited() {
        val points = FloatArray(StrokeElement.MAX_POINTS * 2) { 0.5f }
        var design = Design.None
        repeat(20) { design = design.added(DesignFixtures.stroke(*points)) }
        assertTrue(design.pointCount <= Design.MAX_TOTAL_POINTS)
        assertEquals(Design.MAX_TOTAL_POINTS / StrokeElement.MAX_POINTS, design.strokes.size)
        assertTrue(design.isValid)
    }

    @Test
    fun aStrokeWithTooManyPointsOrBadNumbersIsInvalid() {
        assertFalse(DesignFixtures.stroke(*FloatArray((StrokeElement.MAX_POINTS + 1) * 2) { 0.5f }).isValid)
        assertFalse(DesignFixtures.stroke(Float.NaN, 0.5f).isValid)
        assertFalse(DesignFixtures.stroke(0.5f, 9f).isValid)
        assertFalse(DesignFixtures.stroke(0.5f, 0.5f, 0.1f).isValid)
    }

    @Test
    fun changedKeepsTheKindAndRejectsInvalidResults() {
        val design = Design.None.added(DesignFixtures.text("Halo"))
        val moved = design.changed("E1") { it.withPlacement(it.placement.copy(cx = 0.9f)) }
        assertEquals(0.9f, moved.findPlaced("E1")?.placement?.cx)
        assertEquals(design, design.changed("E1") { (it as TextElement).copy(text = "") })
        assertEquals(design, design.changed("E1") { StickerElement("E1", it.placement, "star") })
        assertEquals(design, design.changed("E9") { it })
    }

    @Test
    fun duplicatingPutsTheCopyRightAboveAndNextToTheOriginal() {
        val design = Design.None.added(DesignFixtures.text("a")).added(DesignFixtures.text("b")).duplicated("E1")
        assertEquals(listOf("E1", "E3", "E2"), design.elements.map { it.id })
        val copy = design.findPlaced("E3")!!
        assertEquals(0.5f + Design.DUPLICATE_SHIFT, copy.placement.cx, 0.0001f)
        assertEquals("a", (copy as TextElement).text)
    }

    @Test
    fun movingChangesTheOrderOfPlacedElementsOnlyAndStaysInRange() {
        val line = DesignFixtures.stroke(0.1f, 0.1f, 0.2f, 0.2f)
        var design = Design.None.added(DesignFixtures.text("a")).added(line).added(DesignFixtures.text("b")).added(DesignFixtures.text("c"))
        assertEquals(listOf("E1", "E2", "E3", "E4"), design.elements.map { it.id })
        design = design.moved("E1", 2)
        // The drawing keeps its slot; the texts are reordered round it.
        assertEquals(listOf("E3", "E2", "E4", "E1"), design.elements.map { it.id })
        assertEquals(design, design.moved("E1", 5))
        assertEquals(listOf("E1", "E2", "E3", "E4"), design.moved("E1", -9).elements.map { it.id })
        assertEquals(design, design.moved("E2", 1))
    }

    @Test
    fun removingAnUnknownIdChangesNothing() {
        val design = Design.None.added(DesignFixtures.text())
        assertEquals(design, design.removed("E7"))
        assertTrue(design.removed("E1").isNone)
    }

    @Test
    fun withoutStrokesKeepsTheRest() {
        val design = rich().withoutStrokes()
        assertTrue(design.strokes.isEmpty())
        assertEquals(3, design.placed.size)
        assertNotNull(design.frame)
    }

    @Test
    fun placementIsClampedRoundedAndTurnedIntoRange() {
        val p = Placement(cx = 9f, cy = -9f, size = 100f, rotation = 190f, opacity = 400).normalized()
        assertEquals(Placement.MAX_CENTRE, p.cx, 0f)
        assertEquals(Placement.MIN_CENTRE, p.cy, 0f)
        assertEquals(Placement.MAX_SIZE, p.size, 0f)
        assertEquals(-170f, p.rotation, 0.0001f)
        assertEquals(100, p.opacity)
        assertEquals(180f, Placement(rotation = -180f).normalized().rotation, 0f)
        assertEquals(0f, Placement(rotation = 720f).normalized().rotation, 0f)
        assertTrue(Placement(Float.NaN, 0.5f).normalized().isValid)
        assertFalse(Placement(Float.NaN, 0.5f).isValid)
        assertEquals(0.1235f, Placement(cx = 0.123456f).normalized().cx, 0.00001f)
    }

    @Test
    fun framesBordersAndWatermarksKeepToTheirLimits() {
        assertFalse(Frame(FrameStyle.MAT, 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f).isValid)
        assertFalse(Frame(FrameStyle.MAT, 0x00000000, 0xFFFFFFFF.toInt(), 0.05f).isValid)
        assertEquals(Frame.MAX_THICKNESS, Frame(FrameStyle.MAT, 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 5f).normalized().thickness, 0f)
        assertFalse(Border(thickness = 0f, radius = 0f).isValid)
        assertTrue(Border(thickness = 0f, radius = 0.05f).isValid)
        assertFalse(Border(thickness = 0.5f).isValid)
        assertFalse(Watermark("").isValid)
        assertFalse(Watermark("a\nb").isValid)
        assertFalse(Watermark("x".repeat(Watermark.MAX_LENGTH + 1)).isValid)
        assertFalse(Watermark("x", opacity = 0).isValid)
        assertTrue(Watermark("© Saya").isValid)
    }

    @Test
    fun partsFromOutsideAreCheckedAgainstTheLimits() {
        val good = rich()
        assertNotNull(Design.fromParts(good.elements, good.frame, good.border, good.watermark, good.nextId))
        // An id as high as nextId, or two with the same id, cannot come from this model.
        assertNull(Design.fromParts(good.elements, good.frame, good.border, good.watermark, 1))
        assertNull(Design.fromParts(good.elements + good.elements.first(), null, null, null, good.nextId + 1))
    }
}
