package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.geometry.CropHandle
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.model.AspectRatio
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorDocumentTest {

    private val document = EditorDocument.open(4000, 3000)

    private fun EditorDocument.run(vararg actions: EditAction) =
        actions.fold(this) { doc, action -> doc.reduce(action) }

    @Test
    fun applyCropCreatesOneUndoStep() {
        val cropped = document.run(
            EditAction.StartCrop,
            EditAction.DragCrop(CropRect.Full, CropHandle.TOP_LEFT, 0.25f, 0.25f),
            EditAction.DragCrop(CropRect.Full, CropHandle.TOP_LEFT, 0.5f, 0.5f),
            EditAction.ApplyCrop,
        )
        assertFalse(cropped.isCropping)
        assertEquals(CropRect(0.5f, 0.5f, 1f, 1f), cropped.state.crop)
        assertTrue(cropped.reduce(EditAction.Undo).state.isOriginal)
    }

    @Test
    fun cancelCropChangesNothing() {
        val result = document.run(
            EditAction.StartCrop,
            EditAction.SelectAspect(AspectRatio.SQUARE),
            EditAction.CancelCrop,
        )
        assertTrue(result.state.isOriginal)
        assertFalse(result.history.canUndo)
    }

    @Test
    fun aspectRatioUsesTheRotatedPicture() {
        val cropped = document.run(
            EditAction.RotateRight,
            EditAction.StartCrop,
            EditAction.SelectAspect(AspectRatio.LANDSCAPE_16_9),
            EditAction.ApplyCrop,
        )
        val plan = RenderGeometry.plan(4000, 3000, cropped.state)
        assertEquals(3000, plan.outputWidth)
        assertEquals(16f / 9f, plan.outputWidth.toFloat() / plan.outputHeight, 0.01f)
    }

    @Test
    fun otherToolsAreIgnoredWhileCropping() {
        val cropping = document.reduce(EditAction.StartCrop)
        assertEquals(cropping, cropping.run(EditAction.RotateRight, EditAction.Undo, EditAction.Reset))
    }

    @Test
    fun resetIsUndoable() {
        val edited = document.run(EditAction.RotateRight, EditAction.FlipHorizontal)
        val reset = edited.reduce(EditAction.Reset)
        assertTrue(reset.state.isOriginal)
        assertEquals(edited.state, reset.reduce(EditAction.Undo).state)
        assertEquals(document, document.reduce(EditAction.Reset))
    }

    @Test
    fun reopeningASavedEditCanStillUndoToTheOriginal() {
        val saved = EditState.Original.rotateRight()
        val reopened = EditorDocument.open(100, 50, saved)
        assertEquals(saved, reopened.state)
        assertTrue(reopened.reduce(EditAction.Undo).state.isOriginal)
        assertFalse(EditorDocument.open(100, 50, EditState.Original).history.canUndo)
    }
}
