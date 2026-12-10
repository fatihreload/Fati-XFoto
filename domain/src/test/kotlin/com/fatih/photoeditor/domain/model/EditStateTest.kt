package com.fatih.photoeditor.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditStateTest {

    private val crop = CropRect(0.1f, 0.2f, 0.5f, 0.9f)

    private fun assertRect(expected: CropRect, actual: CropRect) {
        assertEquals(expected.left, actual.left, 1e-5f)
        assertEquals(expected.top, actual.top, 1e-5f)
        assertEquals(expected.right, actual.right, 1e-5f)
        assertEquals(expected.bottom, actual.bottom, 1e-5f)
    }

    @Test
    fun cropFollowsRotation() {
        val rotated = EditState(crop = crop).rotateRight()
        assertRect(CropRect(0.1f, 0.1f, 0.8f, 0.5f), rotated.crop)
    }

    @Test
    fun cropFollowsFlips() {
        assertRect(CropRect(0.5f, 0.2f, 0.9f, 0.9f), EditState(crop = crop).flipHorizontal().crop)
        assertRect(CropRect(0.1f, 0.1f, 0.5f, 0.8f), EditState(crop = crop).flipVertical().crop)
    }

    @Test
    fun fourRotationsReturnToOriginal() {
        var state = EditState.Original
        repeat(4) { state = state.rotateRight() }
        assertTrue(state.isOriginal)
        assertFalse(EditState.Original.rotateLeft().isOriginal)
    }

    @Test
    fun rotateLeftUndoesRotateRight() {
        val start = EditState(crop = crop)
        val back = start.rotateRight().rotateLeft()
        assertEquals(start.orientation, back.orientation)
        assertRect(start.crop, back.crop)
    }
}
