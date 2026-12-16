package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.design.DesignFixtures
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignActionsTest {

    private val open = EditorDocument.open(4000, 3000)
    private val one = Design.None.added(DesignFixtures.text("Halo"))

    @Test
    fun aDesignIsOneUndoStep() {
        val doc = open.reduce(EditAction.SetDesign(one))
        assertEquals(one, doc.state.design)
        assertFalse(doc.state.isOriginal)
        assertTrue(doc.history.canUndo)
        val undone = doc.reduce(EditAction.Undo)
        assertTrue(undone.state.design.isNone)
        assertEquals(one, undone.reduce(EditAction.Redo).state.design)
    }

    @Test
    fun theSameDesignAgainIsNoNewStep() {
        val doc = open.reduce(EditAction.SetDesign(one))
        assertEquals(doc.history, doc.reduce(EditAction.SetDesign(one)).history)
    }

    @Test
    fun aDesignThatBreaksTheLimitsIsIgnored() {
        val broken = one.copy(nextId = 1)
        assertFalse(broken.isValid)
        val doc = open.reduce(EditAction.SetDesign(broken))
        assertTrue(doc.state.design.isNone)
        assertFalse(doc.history.canUndo)
        assertNull(open.reduce(EditAction.DesignLive(broken)).designDraft)
    }

    @Test
    fun aDragShowsAtOnceButIsOneStepAndNeverCountsAsDragging() {
        var doc = open.reduce(EditAction.SetDesign(one))
        val before = doc.history
        for (x in listOf(0.4f, 0.5f, 0.6f)) {
            val moved = doc.effectiveDesign.changed("E1") { it.withPlacement(it.placement.copy(cx = x)) }
            doc = doc.reduce(EditAction.DesignLive(moved))
            assertEquals(x, doc.effectiveDesign.findPlaced("E1")?.placement?.cx)
            assertEquals(x, doc.effectiveState.design.findPlaced("E1")?.placement?.cx)
        }
        assertEquals("the history is untouched during the drag", before, doc.history)
        assertFalse("the picture underneath must not render again", doc.isDragging)
        doc = doc.reduce(EditAction.DesignCommit)
        assertNull(doc.designDraft)
        assertEquals(0.6f, doc.state.design.findPlaced("E1")?.placement?.cx)
        assertEquals(before.past.size + 1, doc.history.past.size)
    }

    @Test
    fun undoDropsADraft() {
        val doc = open.reduce(EditAction.SetDesign(one))
            .reduce(EditAction.DesignLive(one.changed("E1") { it.withPlacement(Placement(cx = 0.1f, size = 0.1f)) }))
            .reduce(EditAction.Undo)
        assertNull(doc.designDraft)
        assertTrue(doc.state.design.isNone)
    }

    @Test
    fun resetDesignKeepsTheOtherEdits() {
        val withEffects = open.reduce(EditAction.EffectLive(EffectKind.GRAIN, 40)).reduce(EditAction.EffectCommit)
        val doc = withEffects.reduce(EditAction.SetDesign(one)).reduce(EditAction.ResetDesign)
        assertTrue(doc.state.design.isNone)
        assertFalse(doc.state.effects.isNone)
        assertEquals(doc.state, doc.reduce(EditAction.ResetDesign).state)
    }

    @Test
    fun resetEverythingRemovesTheDesignToo() {
        val doc = open.reduce(EditAction.SetDesign(one)).reduce(EditAction.Reset)
        assertTrue(doc.state.isOriginal)
    }

    @Test
    fun aDesignIsAnEditEvenWithoutPixelEdits() {
        val state = EditState(design = one)
        assertFalse(state.isOriginal)
        assertTrue("the base picture needs no work for a design", state.hasNoPixelEdits)
        assertFalse(state.hasNoDesign)
    }

    @Test
    fun whileCroppingTheDesignCannotBeChanged() {
        val cropping = open.reduce(EditAction.StartCrop)
        assertTrue(cropping.reduce(EditAction.SetDesign(one)).state.design.isNone)
        assertNull(cropping.reduce(EditAction.DesignLive(one)).designDraft)
        assertEquals(cropping, cropping.reduce(EditAction.ResetDesign))
    }

    @Test
    fun theDesignNeverMakesThePreviewRenderAgain() {
        val plain = EditState(effects = Effects.None.with(EffectKind.GRAIN, 30))
        val designed = plain.copy(design = DesignFixtures.rich())
        assertEquals(RenderSpec.previewKey(plain), RenderSpec.previewKey(designed))
        assertTrue(RenderSpec.previewKey(designed).design.isNone)
    }

    @Test
    fun theDesignIsKeptWhenTurningAndCropping() {
        val doc = open.reduce(EditAction.SetDesign(one)).reduce(EditAction.RotateRight)
        assertEquals(one, doc.state.design)
    }
}
