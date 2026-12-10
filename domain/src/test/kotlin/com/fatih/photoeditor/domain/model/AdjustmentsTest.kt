package com.fatih.photoeditor.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdjustmentsTest {

    @Test
    fun noneMeansEveryoneSliderIsAtZero() {
        assertTrue(Adjustments.None.isNone)
        for (kind in AdjustmentKind.entries) {
            assertEquals(0, Adjustments.None[kind])
            assertFalse("$kind", Adjustments.None.withValue(kind, 1).isNone)
        }
    }

    @Test
    fun withValueChangesExactlyOneSlider() {
        for (kind in AdjustmentKind.entries) {
            val changed = Adjustments.None.withValue(kind, 37)
            for (other in AdjustmentKind.entries) {
                assertEquals("$kind/$other", if (other == kind) 37 else 0, changed[other])
            }
        }
    }

    @Test
    fun valuesArePulledBackIntoRange() {
        assertEquals(100, Adjustments.None.withValue(AdjustmentKind.CONTRAST, 500).contrast)
        assertEquals(-100, Adjustments.None.withValue(AdjustmentKind.TINT, -500).tint)
    }

    @Test(expected = IllegalArgumentException::class)
    fun constructorRejectsOutOfRange() {
        Adjustments(exposure = 101)
    }

    @Test
    fun editStateIsOriginalOnlyWithoutAdjustments() {
        assertTrue(EditState.Original.isOriginal)
        assertFalse(EditState(adjustments = Adjustments(exposure = 5)).isOriginal)
    }

    @Test
    fun geometryActionsKeepAdjustments() {
        val state = EditState(adjustments = Adjustments(saturation = 40, tint = -10))
        assertEquals(state.adjustments, state.rotateRight().flipHorizontal().adjustments)
    }
}
