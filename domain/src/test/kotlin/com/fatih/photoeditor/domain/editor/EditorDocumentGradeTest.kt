package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.ColorWheels
import com.fatih.photoeditor.domain.model.Curve
import com.fatih.photoeditor.domain.model.CurvePoint
import com.fatih.photoeditor.domain.model.Curves
import com.fatih.photoeditor.domain.model.HslBand
import com.fatih.photoeditor.domain.model.HslChannel
import com.fatih.photoeditor.domain.model.HslSettings
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.Wheel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorDocumentGradeTest {

    private val doc = EditorDocument.open(100, 50)
    private val warm = ColorGrading(wheels = ColorWheels(global = Wheel(30, 40)))
    private val cool = ColorGrading(wheels = ColorWheels(global = Wheel(220, 40)))

    @Test
    fun aLiveChangeShowsAtOnceButStaysOutOfTheHistory() {
        val live = doc.reduce(EditAction.GradeLive(warm))
        assertEquals(warm, live.effectiveGrading)
        assertEquals(warm, live.effectiveState.grading)
        assertEquals(ColorGrading.None, live.state.grading)
        assertFalse(live.history.canUndo)
    }

    @Test
    fun aWholeDragIsOneUndoStep() {
        var d = doc
        for (strength in listOf(10, 20, 30, 40)) {
            d = d.reduce(EditAction.GradeLive(ColorGrading(wheels = ColorWheels(global = Wheel(30, strength)))))
        }
        d = d.reduce(EditAction.GradeCommit)
        assertEquals(40, d.state.grading.wheels.global.saturation)
        assertNull(d.gradeDraft)
        d = d.reduce(EditAction.Undo)
        assertEquals(ColorGrading.None, d.state.grading)
        assertFalse(d.history.canUndo)
        d = d.reduce(EditAction.Redo)
        assertEquals(40, d.state.grading.wheels.global.saturation)
    }

    @Test
    fun committingWithoutADragDoesNothing() {
        assertEquals(doc, doc.reduce(EditAction.GradeCommit))
    }

    @Test
    fun undoWhileDraggingDropsTheDraft() {
        val d = doc.reduce(EditAction.SetGrading(warm)).reduce(EditAction.GradeLive(cool)).reduce(EditAction.Undo)
        assertNull(d.gradeDraft)
        assertEquals(ColorGrading.None, d.effectiveGrading)
    }

    @Test
    fun settingAGradingIsOneStepAndTheSameValueAddsNoStep() {
        val once = doc.reduce(EditAction.SetGrading(warm))
        assertEquals(warm, once.state.grading)
        assertTrue(once.history.canUndo)
        val twice = once.reduce(EditAction.SetGrading(warm))
        assertEquals(once.history, twice.history)
    }

    @Test
    fun resetGradingKeepsAdjustmentsAndGeometry() {
        val d = doc
            .reduce(EditAction.RotateRight)
            .reduce(EditAction.AdjustLive(com.fatih.photoeditor.domain.model.AdjustmentKind.EXPOSURE, 30))
            .reduce(EditAction.AdjustCommit)
            .reduce(EditAction.SetGrading(warm))
            .reduce(EditAction.ResetGrading)
        assertEquals(ColorGrading.None, d.state.grading)
        assertEquals(30, d.state.adjustments.exposure)
        assertEquals(Orientation.RotateRight, d.state.orientation)
        val back = d.reduce(EditAction.Undo)
        assertEquals(warm, back.state.grading)
    }

    @Test
    fun invalidGradingIsNeverStoredOrShown() {
        val broken = ColorGrading(curves = Curves(master = Curve(listOf(CurvePoint(0, 0)))))
        assertEquals(doc, doc.reduce(EditAction.GradeLive(broken)))
        assertEquals(doc, doc.reduce(EditAction.SetGrading(broken)))
        val badLut = ColorGrading(lut = LutSelection("a;b"))
        assertEquals(doc, doc.reduce(EditAction.SetGrading(badLut)))
    }

    @Test
    fun gradingIsIgnoredWhileCropping() {
        val cropping = doc.reduce(EditAction.StartCrop)
        assertEquals(cropping, cropping.reduce(EditAction.GradeLive(warm)))
        assertEquals(cropping, cropping.reduce(EditAction.SetGrading(warm)))
        assertEquals(cropping, cropping.reduce(EditAction.ResetGrading))
    }

    @Test
    fun startingACropDropsTheDraft() {
        val d = doc.reduce(EditAction.GradeLive(warm)).reduce(EditAction.StartCrop)
        assertNull(d.gradeDraft)
        assertEquals(ColorGrading.None, d.effectiveGrading)
    }

    @Test
    fun theTopResetClearsGradingToo() {
        val d = doc.reduce(EditAction.SetGrading(warm))
        assertFalse(d.state.isOriginal)
        assertTrue(d.reduce(EditAction.Reset).state.isOriginal)
        // A draft alone is cleared without adding a step.
        val live = doc.reduce(EditAction.GradeLive(warm)).reduce(EditAction.Reset)
        assertNull(live.gradeDraft)
        assertFalse(live.history.canUndo)
    }

    @Test
    fun adjustmentAndGradingDraftsAreShownTogether() {
        val d = doc
            .reduce(EditAction.AdjustLive(com.fatih.photoeditor.domain.model.AdjustmentKind.CONTRAST, 20))
            .reduce(EditAction.GradeLive(ColorGrading(hsl = HslSettings.None.with(HslBand.RED, HslChannel.HUE, 10))))
        assertEquals(20, d.effectiveState.adjustments.contrast)
        assertEquals(10, d.effectiveState.grading.hsl[HslBand.RED, HslChannel.HUE])
        assertEquals(Adjustments.None, d.state.adjustments)
    }

    @Test
    fun aResumedEditKeepsItsGrading() {
        val saved = com.fatih.photoeditor.domain.model.EditState(grading = warm)
        val d = EditorDocument.open(100, 50, saved)
        assertEquals(warm, d.state.grading)
        assertEquals(ColorGrading.None, d.reduce(EditAction.Undo).state.grading)
    }
}
