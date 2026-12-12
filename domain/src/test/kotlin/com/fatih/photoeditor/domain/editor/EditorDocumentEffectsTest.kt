package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.Orientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorDocumentEffectsTest {

    private val doc = EditorDocument.open(100, 50)
    private val filter = FilterSelection("cinematic", 100)

    // ---- effects --------------------------------------------------------------------------

    @Test
    fun aLiveEffectShowsAtOnceButStaysOutOfTheHistory() {
        val live = doc.reduce(EditAction.EffectLive(EffectKind.CLARITY, 40))
        assertEquals(40, live.effectiveEffects[EffectKind.CLARITY])
        assertEquals(40, live.effectiveState.effects[EffectKind.CLARITY])
        assertEquals(Effects.None, live.state.effects)
        assertFalse(live.history.canUndo)
        assertTrue(live.isDragging)
    }

    @Test
    fun aWholeDragIsOneUndoStep() {
        var d = doc
        for (value in listOf(10, 25, 40, 55)) d = d.reduce(EditAction.EffectLive(EffectKind.GRAIN, value))
        d = d.reduce(EditAction.EffectCommit)
        assertEquals(55, d.state.effects[EffectKind.GRAIN])
        assertNull(d.effectsDraft)
        assertFalse(d.isDragging)
        d = d.reduce(EditAction.Undo)
        assertEquals(Effects.None, d.state.effects)
        assertFalse(d.history.canUndo)
        d = d.reduce(EditAction.Redo)
        assertEquals(55, d.state.effects[EffectKind.GRAIN])
    }

    @Test
    fun twoSlidersDraggedOneAfterTheOtherKeepTheFirstValue() {
        val d = doc
            .reduce(EditAction.EffectLive(EffectKind.CLARITY, 30)).reduce(EditAction.EffectCommit)
            .reduce(EditAction.EffectLive(EffectKind.SHARPNESS, 50)).reduce(EditAction.EffectCommit)
        assertEquals(30, d.state.effects[EffectKind.CLARITY])
        assertEquals(50, d.state.effects[EffectKind.SHARPNESS])
        val undone = d.reduce(EditAction.Undo)
        assertEquals(30, undone.state.effects[EffectKind.CLARITY])
        assertEquals(0, undone.state.effects[EffectKind.SHARPNESS])
        assertEquals(Effects.None, undone.reduce(EditAction.Undo).state.effects)
    }

    @Test
    fun committingWithoutADragDoesNothing() {
        assertEquals(doc, doc.reduce(EditAction.EffectCommit))
    }

    @Test
    fun aValueOutsideTheRangeIsPulledIntoIt() {
        val d = doc.reduce(EditAction.EffectLive(EffectKind.SHARPNESS, -50)).reduce(EditAction.EffectCommit)
        assertEquals(0, d.state.effects[EffectKind.SHARPNESS])
        val e = doc.reduce(EditAction.EffectLive(EffectKind.CLARITY, 900)).reduce(EditAction.EffectCommit)
        assertEquals(100, e.state.effects[EffectKind.CLARITY])
    }

    @Test
    fun undoWhileDraggingDropsTheDraft() {
        val d = doc.reduce(EditAction.SetEffects(Effects.None.with(EffectKind.DEHAZE, 20)))
            .reduce(EditAction.EffectLive(EffectKind.DEHAZE, 90))
            .reduce(EditAction.Undo)
        assertNull(d.effectsDraft)
        assertEquals(Effects.None, d.effectiveEffects)
    }

    @Test
    fun settingTheSameEffectsAgainAddsNoStep() {
        val effects = Effects.None.with(EffectKind.VIGNETTE, -30)
        val once = doc.reduce(EditAction.SetEffects(effects))
        val twice = once.reduce(EditAction.SetEffects(effects))
        assertEquals(once.history, twice.history)
    }

    @Test
    fun resettingEffectsIsOneStepAndKeepsTheFilter() {
        val d = doc
            .reduce(EditAction.SetFilter(filter))
            .reduce(EditAction.SetEffects(Effects.None.with(EffectKind.GRAIN, 40)))
            .reduce(EditAction.ResetEffects)
        assertEquals(Effects.None, d.state.effects)
        assertEquals(filter, d.state.filter)
        assertEquals(40, d.reduce(EditAction.Undo).state.effects[EffectKind.GRAIN])
    }

    // ---- filter ---------------------------------------------------------------------------

    @Test
    fun choosingAFilterIsOneStepAndRemovingItIsAnother() {
        val chosen = doc.reduce(EditAction.SetFilter(filter))
        assertEquals(filter, chosen.state.filter)
        assertTrue(chosen.history.canUndo)
        val removed = chosen.reduce(EditAction.SetFilter(null))
        assertNull(removed.state.filter)
        assertEquals(filter, removed.reduce(EditAction.Undo).state.filter)
    }

    @Test
    fun aBrokenFilterIsIgnoredNotStored() {
        val d = doc.reduce(EditAction.SetFilter(FilterSelection("a b", 50)))
        assertNull(d.state.filter)
        assertFalse(d.history.canUndo)
        val e = doc.reduce(EditAction.SetFilter(FilterSelection("bw", 500)))
        assertNull(e.state.filter)
    }

    @Test
    fun theStrengthSliderShowsAtOnceAndCommitsOnce() {
        var d = doc.reduce(EditAction.SetFilter(filter))
        for (strength in listOf(90, 70, 40)) d = d.reduce(EditAction.FilterStrengthLive(strength))
        assertEquals(40, d.effectiveFilter?.strength)
        assertEquals(40, d.effectiveState.filter?.strength)
        assertEquals(100, d.state.filter?.strength)
        assertTrue(d.isDragging)
        d = d.reduce(EditAction.FilterStrengthCommit)
        assertEquals(FilterSelection("cinematic", 40), d.state.filter)
        assertNull(d.filterStrengthDraft)
        d = d.reduce(EditAction.Undo)
        assertEquals(filter, d.state.filter)
        d = d.reduce(EditAction.Undo)
        assertNull(d.state.filter)
    }

    @Test
    fun theStrengthIsPulledIntoItsRange() {
        val d = doc.reduce(EditAction.SetFilter(filter)).reduce(EditAction.FilterStrengthLive(-30))
        assertEquals(0, d.effectiveFilter?.strength)
        assertEquals(100, doc.reduce(EditAction.SetFilter(filter)).reduce(EditAction.FilterStrengthLive(999)).effectiveFilter?.strength)
    }

    @Test
    fun withoutAFilterTheStrengthSliderDoesNothing() {
        assertEquals(doc, doc.reduce(EditAction.FilterStrengthLive(50)))
        assertEquals(doc, doc.reduce(EditAction.FilterStrengthCommit))
    }

    @Test
    fun choosingAnotherFilterWhileDraggingDropsTheStrengthDraft() {
        val d = doc.reduce(EditAction.SetFilter(filter))
            .reduce(EditAction.FilterStrengthLive(20))
            .reduce(EditAction.SetFilter(FilterSelection("bw", 100)))
        assertNull(d.filterStrengthDraft)
        assertEquals(FilterSelection("bw", 100), d.effectiveFilter)
    }

    @Test
    fun removingTheFilterWhileDraggingLeavesNoStaleDraft() {
        val d = doc.reduce(EditAction.SetFilter(filter))
            .reduce(EditAction.FilterStrengthLive(20))
            .reduce(EditAction.SetFilter(null))
        assertNull(d.filterStrengthDraft)
        assertNull(d.effectiveFilter)
        assertFalse(d.isDragging)
    }

    // ---- the rest of the editor -----------------------------------------------------------

    @Test
    fun resetClearsEffectsAndFilterInOneStep() {
        val d = doc
            .reduce(EditAction.SetFilter(filter))
            .reduce(EditAction.SetEffects(Effects.None.with(EffectKind.TEXTURE, 30)))
            .reduce(EditAction.RotateRight)
            .reduce(EditAction.Reset)
        assertTrue(d.state.isOriginal)
        assertNull(d.state.filter)
        assertEquals(Effects.None, d.state.effects)
        val undone = d.reduce(EditAction.Undo)
        assertEquals(filter, undone.state.filter)
        assertEquals(Orientation(1, false), undone.state.orientation)
    }

    @Test
    fun anOriginalStateNeedsNoEffectsAndNoFilter() {
        assertTrue(doc.state.isOriginal)
        assertFalse(doc.reduce(EditAction.SetFilter(filter)).state.isOriginal)
        assertFalse(doc.reduce(EditAction.SetEffects(Effects.None.with(EffectKind.GRAIN, 1))).state.isOriginal)
        // Only the shape of an effect, without an amount, is not an edit.
        assertTrue(doc.reduce(EditAction.SetEffects(Effects.None.with(EffectKind.GRAIN_SIZE, 90))).state.isOriginal)
    }

    @Test
    fun startingACropDropsAllDrafts() {
        val d = doc.reduce(EditAction.SetFilter(filter))
            .reduce(EditAction.FilterStrengthLive(10))
            .reduce(EditAction.EffectLive(EffectKind.CLARITY, 50))
            .reduce(EditAction.StartCrop)
        assertTrue(d.isCropping)
        assertNull(d.effectsDraft)
        assertNull(d.filterStrengthDraft)
    }

    @Test
    fun cropModeIgnoresEveryEffectAndFilterAction() {
        val cropping = doc.reduce(EditAction.StartCrop)
        val actions = listOf(
            EditAction.EffectLive(EffectKind.CLARITY, 50),
            EditAction.EffectCommit,
            EditAction.SetEffects(Effects.None.with(EffectKind.GRAIN, 30)),
            EditAction.ResetEffects,
            EditAction.SetFilter(filter),
            EditAction.FilterStrengthLive(30),
            EditAction.FilterStrengthCommit,
        )
        for (action in actions) assertEquals("$action", cropping, cropping.reduce(action))
    }

    @Test
    fun reopeningASavedEditKeepsItsEffectsAndFilter() {
        val saved = doc.reduce(EditAction.SetFilter(filter))
            .reduce(EditAction.SetEffects(Effects.None.with(EffectKind.DEHAZE, 25)))
            .state
        val reopened = EditorDocument.open(100, 50, saved)
        assertEquals(saved, reopened.state)
        assertEquals(filter, reopened.effectiveFilter)
        assertEquals(25, reopened.effectiveEffects[EffectKind.DEHAZE])
        // Undo still leads back to the untouched original.
        assertTrue(reopened.reduce(EditAction.Undo).state.isOriginal)
    }
}
