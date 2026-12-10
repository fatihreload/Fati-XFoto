package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.AspectRatio
import com.fatih.photoeditor.domain.model.Orientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorDocumentAdjustTest {

    private val document = EditorDocument.open(4000, 3000)

    private fun EditorDocument.run(vararg actions: EditAction) =
        actions.fold(this) { doc, action -> doc.reduce(action) }

    private fun live(kind: AdjustmentKind, value: Int) = EditAction.AdjustLive(kind, value)

    @Test
    fun draggingShowsAtOnceButCreatesNoHistory() {
        val dragging = document.run(
            live(AdjustmentKind.EXPOSURE, 10),
            live(AdjustmentKind.EXPOSURE, 25),
            live(AdjustmentKind.EXPOSURE, 40),
        )
        assertEquals(40, dragging.effectiveAdjustments.exposure)
        assertEquals(40, dragging.effectiveState.adjustments.exposure)
        assertEquals(0, dragging.state.adjustments.exposure)
        assertFalse(dragging.history.canUndo)
    }

    @Test
    fun releasingTheSliderCreatesExactlyOneUndoStep() {
        val done = document.run(
            live(AdjustmentKind.CONTRAST, 5),
            live(AdjustmentKind.CONTRAST, 60),
            EditAction.AdjustCommit,
        )
        assertNull(done.adjustDraft)
        assertEquals(60, done.state.adjustments.contrast)
        val undone = done.reduce(EditAction.Undo)
        assertTrue(undone.state.isOriginal)
        assertFalse(undone.history.canUndo)
        assertEquals(60, undone.reduce(EditAction.Redo).state.adjustments.contrast)
    }

    @Test
    fun differentSlidersKeepTheirOwnValues() {
        val done = document.run(
            live(AdjustmentKind.SATURATION, 30), EditAction.AdjustCommit,
            live(AdjustmentKind.TINT, -15), EditAction.AdjustCommit,
        )
        assertEquals(Adjustments(saturation = 30, tint = -15), done.state.adjustments)
        assertEquals(Adjustments(saturation = 30), done.reduce(EditAction.Undo).state.adjustments)
    }

    @Test
    fun committingWithoutMovingAddsNothing() {
        assertEquals(document, document.reduce(EditAction.AdjustCommit))
        val settled = document.run(live(AdjustmentKind.TINT, 20), EditAction.AdjustCommit)
        val again = settled.run(live(AdjustmentKind.TINT, 20), EditAction.AdjustCommit)
        assertEquals(1, again.history.past.size)
    }

    @Test
    fun resetOneSliderOrAllIsUndoable() {
        val edited = document.run(
            live(AdjustmentKind.EXPOSURE, 20), EditAction.AdjustCommit,
            live(AdjustmentKind.VIBRANCE, 50), EditAction.AdjustCommit,
        )
        val one = edited.reduce(EditAction.ResetAdjustment(AdjustmentKind.EXPOSURE))
        assertEquals(Adjustments(vibrance = 50), one.state.adjustments)
        val all = edited.reduce(EditAction.ResetAdjustments)
        assertTrue(all.state.adjustments.isNone)
        assertEquals(edited.state, all.reduce(EditAction.Undo).state)
    }

    @Test
    fun resetAllKeepsGeometryAndFullResetClearsEverything() {
        val edited = document.run(
            EditAction.RotateRight,
            live(AdjustmentKind.EXPOSURE, 20), EditAction.AdjustCommit,
        )
        val adjustmentsGone = edited.reduce(EditAction.ResetAdjustments)
        assertEquals(Orientation.RotateRight, adjustmentsGone.state.orientation)
        assertTrue(edited.reduce(EditAction.Reset).state.isOriginal)
    }

    @Test
    fun geometryEditsKeepAdjustments() {
        val edited = document.run(
            live(AdjustmentKind.SHADOWS, 35), EditAction.AdjustCommit,
            EditAction.RotateLeft, EditAction.FlipHorizontal,
        )
        assertEquals(35, edited.state.adjustments.shadows)
        val cropped = edited.run(
            EditAction.StartCrop, EditAction.SelectAspect(AspectRatio.SQUARE), EditAction.ApplyCrop,
        )
        assertEquals(35, cropped.state.adjustments.shadows)
    }

    @Test
    fun adjustmentsAreIgnoredWhileCropping() {
        val cropping = document.reduce(EditAction.StartCrop)
        val result = cropping.run(
            live(AdjustmentKind.EXPOSURE, 80), EditAction.AdjustCommit,
            EditAction.ResetAdjustments, EditAction.ResetAdjustment(AdjustmentKind.TINT),
        )
        assertEquals(cropping, result)
    }

    @Test
    fun undoWhileDraggingDropsTheDraft() {
        val edited = document.run(live(AdjustmentKind.EXPOSURE, 20), EditAction.AdjustCommit)
        val dragging = edited.reduce(live(AdjustmentKind.EXPOSURE, 70))
        val undone = dragging.reduce(EditAction.Undo)
        assertNull(undone.adjustDraft)
        assertTrue(undone.effectiveAdjustments.isNone)
    }

    @Test
    fun sliderValuesStayInRange() {
        val pushed = document.reduce(live(AdjustmentKind.BLACKS, 9999))
        assertEquals(100, pushed.effectiveAdjustments.blacks)
    }

    @Test
    fun resetButtonStateFollowsAdjustments() {
        assertTrue(document.state.isOriginal)
        val edited = document.run(live(AdjustmentKind.TINT, 5), EditAction.AdjustCommit)
        assertFalse(edited.state.isOriginal)
    }

    @Test
    fun reopeningASavedEditKeepsItsAdjustments() {
        val saved = com.fatih.photoeditor.domain.model.EditState(
            adjustments = Adjustments(exposure = 12, vibrance = -30),
        )
        val reopened = EditorDocument.open(100, 50, saved)
        assertEquals(saved.adjustments, reopened.effectiveAdjustments)
        assertTrue(reopened.reduce(EditAction.Undo).state.isOriginal)
    }
}
