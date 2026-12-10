package com.fatih.photoeditor.domain.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryTest {

    @Test
    fun undoAndRedoWalkTheStack() {
        val history = History(0).push(1).push(2)
        assertEquals(1, history.undo().present)
        assertEquals(0, history.undo().undo().present)
        assertEquals(2, history.undo().undo().redo().redo().present)
    }

    @Test
    fun newStepDiscardsRedo() {
        val history = History(0).push(1).undo().push(5)
        assertFalse(history.canRedo)
        assertEquals(0, history.undo().present)
    }

    @Test
    fun edgesAreSafe() {
        val history = History(0)
        assertEquals(history, history.undo())
        assertEquals(history, history.redo())
        assertEquals(history, history.push(0))
    }

    @Test
    fun depthIsLimited() {
        var history = History(0, limit = 3)
        for (i in 1..10) history = history.push(i)
        assertEquals(listOf(7, 8, 9), history.past)
        assertTrue(history.canUndo)
    }
}
