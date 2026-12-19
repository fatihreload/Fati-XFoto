package com.fatih.photoeditor.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RetouchTest {

    private val point = RetouchPoint(0.5f, 0.5f)

    private fun brush(tool: RetouchTool = RetouchTool.SMOOTH, points: Int = 1) = RetouchOp(
        tool, List(points) { point }, 0.05f, 50,
    )

    private fun rejects(block: () -> Unit) {
        try {
            block()
            fail("expected the operation to be refused")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    // ---- tools ----------------------------------------------------------------------------

    @Test
    fun everyToolHasItsOwnSavedName() {
        val ids = RetouchTool.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(24, ids.size)
    }

    @Test
    fun aSavedNameFindsItsToolAndAnUnknownOneFindsNothing() {
        RetouchTool.entries.forEach { assertEquals(it, RetouchTool.fromId(it.id)) }
        assertNull(RetouchTool.fromId("nope"))
    }

    @Test
    fun theSavedNamesAreFixedForever() {
        assertEquals(
            listOf("smooth", "acne", "blemish", "wrinkle", "teeth", "eyes", "face", "clone", "heal", "eraser",
                "dodge", "burn", "lip_tint", "blush", "skin_tone", "hair", "brighten", "hide_face", "push", "twirl_ccw", "twirl_cw", "shrink", "grow", "restore"),
            RetouchTool.entries.map { it.id },
        )
    }

    @Test
    fun onlyTheCopyingToolsUseASource() {
        val copying = RetouchTool.entries.filter { it.usesSource }.toSet()
        assertEquals(
            setOf(RetouchTool.BLEMISH, RetouchTool.CLONE, RetouchTool.HEAL, RetouchTool.ERASER),
            copying,
        )
    }

    // ---- points and faces -----------------------------------------------------------------

    @Test
    fun aPointMustBeOnThePhoto() {
        assertTrue(RetouchPoint(0f, 1f).isValid)
        assertFalse(RetouchPoint(-0.01f, 0.5f).isValid)
        assertFalse(RetouchPoint(0.5f, 1.01f).isValid)
        assertFalse(RetouchPoint(Float.NaN, 0.5f).isValid)
        assertFalse(RetouchPoint(0.5f, Float.POSITIVE_INFINITY).isValid)
    }

    @Test
    fun aFaceMustHaveARealSize() {
        assertTrue(FaceRegion(0.5f, 0.5f, 0.2f, 0.3f).isValid)
        assertFalse(FaceRegion(0.5f, 0.5f, 0f, 0.3f).isValid)
        assertFalse(FaceRegion(0.5f, 0.5f, 0.2f, 1.5f).isValid)
        assertFalse(FaceRegion(1.2f, 0.5f, 0.2f, 0.3f).isValid)
        assertFalse(FaceRegion(0.5f, Float.NaN, 0.2f, 0.3f).isValid)
    }

    // ---- an operation ---------------------------------------------------------------------

    @Test
    fun aPlainBrushStrokeIsValid() {
        assertTrue(brush().isValid)
        assertTrue(brush(points = RetouchOp.MAX_POINTS).isValid)
    }

    @Test
    fun aStrokeNeedsPointsButNotTooMany() {
        rejects { brush(points = 0) }
        rejects { brush(points = RetouchOp.MAX_POINTS + 1) }
    }

    @Test
    fun theRadiusAndStrengthHaveLimits() {
        rejects { RetouchOp(RetouchTool.SMOOTH, listOf(point), 0.0001f, 50) }
        rejects { RetouchOp(RetouchTool.SMOOTH, listOf(point), 0.5f, 50) }
        rejects { RetouchOp(RetouchTool.SMOOTH, listOf(point), Float.NaN, 50) }
        rejects { RetouchOp(RetouchTool.SMOOTH, listOf(point), 0.05f, -1) }
        rejects { RetouchOp(RetouchTool.SMOOTH, listOf(point), 0.05f, 101) }
        assertTrue(RetouchOp(RetouchTool.SMOOTH, listOf(point), RetouchOp.MIN_RADIUS, 0).isValid)
        assertTrue(RetouchOp(RetouchTool.SMOOTH, listOf(point), RetouchOp.MAX_RADIUS, 100).isValid)
    }

    @Test
    fun aToolThatCopiesNeedsAnOffsetAndOthersMustNotHaveOne() {
        rejects { RetouchOp(RetouchTool.CLONE, listOf(point), 0.05f, 100) }
        rejects { RetouchOp(RetouchTool.SMOOTH, listOf(point), 0.05f, 50, offsetX = 0.1f) }
        assertTrue(RetouchOp(RetouchTool.CLONE, listOf(point), 0.05f, 100, offsetX = 0.1f).isValid)
        assertTrue(RetouchOp(RetouchTool.ERASER, listOf(point), 0.05f, 100, offsetY = -0.2f).isValid)
    }

    @Test
    fun anOffsetCannotLeaveThePhotoWidth() {
        rejects { RetouchOp(RetouchTool.CLONE, listOf(point), 0.05f, 100, offsetX = 1.5f) }
        rejects { RetouchOp(RetouchTool.HEAL, listOf(point), 0.05f, 100, offsetY = Float.NaN) }
    }

    @Test
    fun aFaceOperationHasFacesAndNoStroke() {
        val face = FaceRegion(0.5f, 0.4f, 0.2f, 0.25f)
        assertTrue(RetouchOp(RetouchTool.FACE, emptyList(), 0.05f, 60, faces = listOf(face)).isValid)
        rejects { RetouchOp(RetouchTool.FACE, emptyList(), 0.05f, 60) }
        rejects { RetouchOp(RetouchTool.FACE, listOf(point), 0.05f, 60, faces = listOf(face)) }
        rejects {
            RetouchOp(RetouchTool.FACE, emptyList(), 0.05f, 60, faces = List(RetouchOp.MAX_FACES + 1) { face })
        }
        rejects { RetouchOp(RetouchTool.FACE, emptyList(), 0.05f, 60, faces = listOf(face), offsetX = 0.1f) }
    }

    @Test
    fun aBrushToolCannotCarryFaces() {
        val face = FaceRegion(0.5f, 0.4f, 0.2f, 0.25f)
        rejects { RetouchOp(RetouchTool.SMOOTH, listOf(point), 0.05f, 60, faces = listOf(face)) }
    }

    @Test
    fun createRoundsAndClampsEverything() {
        val op = RetouchOp.create(
            RetouchTool.CLONE,
            listOf(RetouchPoint(0.123456f, 1.7f), RetouchPoint(-0.3f, 0.99999f)),
            radius = 9f,
            strength = 250,
            offsetX = 0.123456f,
            offsetY = 0f,
        )
        assertEquals(RetouchPoint(0.1235f, 1f), op.points[0])
        assertEquals(RetouchPoint(0f, 1f), op.points[1])
        assertEquals(RetouchOp.MAX_RADIUS, op.radius, 0f)
        assertEquals(100, op.strength)
        assertEquals(0.1235f, op.offsetX, 0f)
        val tiny = RetouchOp.create(RetouchTool.SMOOTH, listOf(point), radius = 0f, strength = -5)
        assertEquals(RetouchOp.MIN_RADIUS, tiny.radius, 0f)
        assertEquals(0, tiny.strength)
    }

    @Test
    fun roundingKeepsFourDecimals() {
        assertEquals(0.3333f, RetouchOp.round(1f / 3f), 0f)
        assertEquals(0.5f, RetouchOp.round(0.5f), 0f)
    }

    // ---- the list of steps ----------------------------------------------------------------

    @Test
    fun noRetouchingIsNone() {
        assertTrue(Retouch.None.isNone)
        assertEquals(0, Retouch.None.totalPoints)
        assertFalse(Retouch.None.plus(brush()).isNone)
    }

    @Test
    fun stepsKeepTheirOrder() {
        val a = brush(RetouchTool.SMOOTH)
        val b = brush(RetouchTool.WRINKLE)
        assertEquals(listOf(a, b), Retouch.None.plus(a).plus(b).ops)
    }

    @Test
    fun thePointsOfAllStepsAreCounted() {
        val r = Retouch.None.plus(brush(points = 3)).plus(brush(points = 5))
        assertEquals(8, r.totalPoints)
    }

    @Test
    fun tooManyStepsAreRefusedAndTheListIsLeftAsItWas() {
        var r = Retouch.None
        repeat(Retouch.MAX_OPS) { r = r.plus(brush()) }
        assertEquals(Retouch.MAX_OPS, r.ops.size)
        assertFalse(r.canAdd(brush()))
        assertTrue(r === r.plus(brush()))
    }

    @Test
    fun tooManyPointsAreRefused() {
        var r = Retouch.None
        repeat(Retouch.MAX_TOTAL_POINTS / RetouchOp.MAX_POINTS) { r = r.plus(brush(points = RetouchOp.MAX_POINTS)) }
        assertEquals(Retouch.MAX_TOTAL_POINTS / RetouchOp.MAX_POINTS * RetouchOp.MAX_POINTS, r.totalPoints)
        val room = Retouch.MAX_TOTAL_POINTS - r.totalPoints
        assertTrue(r.canAdd(brush(points = room.coerceAtLeast(1))) == (room >= 1))
        assertFalse(r.canAdd(brush(points = room + 1)))
    }

    @Test
    fun fromOpsRefusesWhatIsOverTheLimits() {
        assertEquals(Retouch(listOf(brush())), Retouch.fromOps(listOf(brush())))
        assertNull(Retouch.fromOps(List(Retouch.MAX_OPS + 1) { brush() }))
        assertNull(Retouch.fromOps(List(30) { brush(points = RetouchOp.MAX_POINTS) }))
    }

    @Test
    fun aRetouchedPhotoIsNoLongerTheOriginal() {
        assertTrue(EditState.Original.isOriginal)
        assertTrue(EditState.Original.hasNoPixelEdits)
        val s = EditState(retouch = Retouch.None.plus(brush()))
        assertFalse(s.isOriginal)
        assertFalse(s.hasNoPixelEdits)
    }
}
