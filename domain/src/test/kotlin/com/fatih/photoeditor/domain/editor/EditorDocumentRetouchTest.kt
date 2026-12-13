package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorDocumentRetouchTest {

    private val doc = EditorDocument.open(100, 50)
    private fun op(tool: RetouchTool = RetouchTool.SMOOTH, points: Int = 2) =
        RetouchOp(tool, List(points) { RetouchPoint(0.2f + it * 0.01f, 0.3f) }, 0.04f, 70)

    @Test
    fun aStrokeIsOneUndoStep() {
        val d = doc.reduce(EditAction.AddRetouch(op()))
        assertEquals(1, d.state.retouch.ops.size)
        assertTrue(d.history.canUndo)
        val undone = d.reduce(EditAction.Undo)
        assertTrue(undone.state.retouch.isNone)
        assertFalse(undone.history.canUndo)
        assertEquals(1, undone.reduce(EditAction.Redo).state.retouch.ops.size)
    }

    @Test
    fun strokesPileUpInOrderAndUndoOneByOne() {
        val a = op(RetouchTool.SMOOTH)
        val b = op(RetouchTool.WRINKLE)
        val d = doc.reduce(EditAction.AddRetouch(a)).reduce(EditAction.AddRetouch(b))
        assertEquals(listOf(a, b), d.state.retouch.ops)
        assertEquals(listOf(a), d.reduce(EditAction.Undo).state.retouch.ops)
    }

    @Test
    fun aStrokeOverTheLimitIsIgnoredAndLeavesNoHistory() {
        var d = doc
        repeat(Retouch.MAX_OPS) { d = d.reduce(EditAction.AddRetouch(op(points = 1))) }
        val before = d
        val after = d.reduce(EditAction.AddRetouch(op(points = 1)))
        assertEquals(before, after)
        assertEquals(Retouch.MAX_OPS, after.state.retouch.ops.size)
    }

    @Test
    fun resetRetouchClearsEveryStrokeInOneStep() {
        val d = doc.reduce(EditAction.AddRetouch(op())).reduce(EditAction.AddRetouch(op()))
            .reduce(EditAction.ResetRetouch)
        assertTrue(d.state.retouch.isNone)
        val back = d.reduce(EditAction.Undo)
        assertEquals(2, back.state.retouch.ops.size)
    }

    @Test
    fun resetRetouchWithNothingToResetDoesNothing() {
        assertEquals(doc, doc.reduce(EditAction.ResetRetouch))
    }

    @Test
    fun resetEverythingAlsoClearsRetouching() {
        val d = doc.reduce(EditAction.AddRetouch(op())).reduce(EditAction.Reset)
        assertEquals(EditState.Original, d.state)
    }

    @Test
    fun retouchingIsIgnoredWhileCropping() {
        val cropping = doc.reduce(EditAction.StartCrop)
        assertEquals(cropping, cropping.reduce(EditAction.AddRetouch(op())))
        assertEquals(cropping, cropping.reduce(EditAction.ResetRetouch))
    }

    @Test
    fun retouchingKeepsEveryOtherEdit() {
        val d = doc.reduce(EditAction.AddRetouch(op()))
        assertEquals(doc.state.copy(retouch = d.state.retouch), d.state)
    }

    @Test
    fun aSavedRetouchOpensAgain() {
        val saved = EditState(retouch = Retouch.None.plus(op()))
        val reopened = EditorDocument.open(100, 50, saved)
        assertEquals(saved.retouch, reopened.state.retouch)
        // Undo still leads back to the untouched original, as for every other saved edit.
        assertTrue(reopened.reduce(EditAction.Undo).state.retouch.isNone)
    }
}
