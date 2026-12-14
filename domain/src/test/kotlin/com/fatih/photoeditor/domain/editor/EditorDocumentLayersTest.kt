package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.LayerTransform
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.MaskPoint
import com.fatih.photoeditor.domain.geometry.CropHandle
import com.fatih.photoeditor.domain.model.CropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorDocumentLayersTest {

    private val doc = EditorDocument.open(400, 300)
    private val image = LayerSource.Image("abcdefgh12", 200, 200)

    private fun withLayer(source: LayerSource = image): EditorDocument = doc.reduce(EditAction.AddLayer(source))

    private fun stroke() = MaskOp.Stroke(MaskMode.REVEAL, listOf(MaskPoint(0.2f, 0.2f), MaskPoint(0.4f, 0.4f)), 0.05f, 80, 100)

    @Test
    fun aNewLayerIsFittedInTheMiddleAndIsOneUndoStep() {
        val d = withLayer()
        val layer = d.state.layers.items.single()
        assertEquals("L1", layer.id)
        // A square picture on a 4:3 photo is as tall as the photo: 300 / 400 of its width.
        assertEquals(0.75f, layer.transform.scale, 1e-4f)
        assertEquals(0.5f, layer.transform.cx, 0f)
        assertEquals(100, layer.opacity)
        assertEquals(BlendMode.NORMAL, layer.blend)
        assertTrue(d.history.canUndo)
        assertTrue(d.reduce(EditAction.Undo).state.layers.isNone)
        assertEquals(1, d.reduce(EditAction.Undo).reduce(EditAction.Redo).state.layers.items.size)
    }

    @Test
    fun aCopyOfThePhotoStartsExactlyOverIt() {
        val layer = withLayer(LayerSource.BaseCopy).state.layers.items.single()
        assertEquals(LayerTransform(), layer.transform)
    }

    @Test
    fun anInvalidPictureOrTooManyLayersAreIgnored() {
        assertSame(doc, doc.reduce(EditAction.AddLayer(LayerSource.Image("x", 10, 10))))
        var d = doc
        repeat(Layers.MAX_LAYERS) { d = d.reduce(EditAction.AddLayer(image)) }
        assertEquals(Layers.MAX_LAYERS, d.state.layers.items.size)
        assertSame(d, d.reduce(EditAction.AddLayer(image)))
        assertFalse(d.state.layers.canAddLayer)
    }

    @Test
    fun duplicateDeleteAndMoveEachAreOneUndoStep() {
        var d = withLayer().reduce(EditAction.AddLayer(LayerSource.BaseCopy))
        d = d.reduce(EditAction.DuplicateLayer("L1"))
        assertEquals(listOf("L1", "L3", "L2"), d.state.layers.items.map { it.id })
        d = d.reduce(EditAction.MoveLayer("L1", 2))
        assertEquals(listOf("L3", "L2", "L1"), d.state.layers.items.map { it.id })
        d = d.reduce(EditAction.DeleteLayer("L2"))
        assertEquals(listOf("L3", "L1"), d.state.layers.items.map { it.id })
        d = d.reduce(EditAction.Undo)
        assertEquals(listOf("L3", "L2", "L1"), d.state.layers.items.map { it.id })
        d = d.reduce(EditAction.Undo)
        assertEquals(listOf("L1", "L3", "L2"), d.state.layers.items.map { it.id })
    }

    @Test
    fun movingAtTheEndOrUnknownLayersLeavesNoHistory() {
        val d = withLayer()
        assertEquals(d, d.reduce(EditAction.MoveLayer("L1", 1)))
        assertSame(d.history, d.reduce(EditAction.MoveLayer("L1", -1)).history)
        assertSame(d.history, d.reduce(EditAction.DeleteLayer("L9")).history)
        assertSame(d.history, d.reduce(EditAction.DuplicateLayer("L9")).history)
    }

    @Test
    fun visibilityAndBlendModeAreUndoSteps() {
        var d = withLayer()
        d = d.reduce(EditAction.SetLayerVisible("L1", false)).reduce(EditAction.SetLayerBlend("L1", BlendMode.MULTIPLY))
        assertFalse(d.state.layers.find("L1")!!.visible)
        assertEquals(BlendMode.MULTIPLY, d.state.layers.find("L1")!!.blend)
        assertTrue(d.state.layers.shown.isEmpty())
        d = d.reduce(EditAction.Undo)
        assertEquals(BlendMode.NORMAL, d.state.layers.find("L1")!!.blend)
        // Setting what is already set makes no history.
        assertSame(d.history, d.reduce(EditAction.SetLayerBlend("L1", BlendMode.NORMAL)).history)
    }

    @Test
    fun anOpacityDragIsOneStepAndShowsAtOnce() {
        var d = withLayer()
        val steps = d.history.canUndo
        d = d.reduce(EditAction.LayerOpacityLive("L1", 80)).reduce(EditAction.LayerOpacityLive("L1", 60))
        assertTrue(d.isDragging)
        assertEquals(60, d.effectiveLayers.find("L1")!!.opacity)
        assertEquals(60, d.effectiveState.layers.find("L1")!!.opacity)
        // Not in the history yet.
        assertEquals(100, d.state.layers.find("L1")!!.opacity)
        d = d.reduce(EditAction.LayerCommit)
        assertFalse(d.isDragging)
        assertEquals(60, d.state.layers.find("L1")!!.opacity)
        assertTrue(steps)
        // One undo takes back the whole drag.
        assertEquals(100, d.reduce(EditAction.Undo).state.layers.find("L1")!!.opacity)
    }

    @Test
    fun opacityIsKeptInRangeAndABackAndForthDragMakesNoStep() {
        var d = withLayer()
        d = d.reduce(EditAction.LayerOpacityLive("L1", 500))
        assertEquals(100, d.effectiveLayers.find("L1")!!.opacity)
        // Nothing differs from what is committed, so there is no draft and nothing to commit.
        assertFalse(d.isDragging)
        val before = d.history
        d = d.reduce(EditAction.LayerOpacityLive("L1", 40)).reduce(EditAction.LayerOpacityLive("L1", 100))
        d = d.reduce(EditAction.LayerCommit)
        assertSame(before, d.history)
        assertFalse(d.isDragging)
    }

    @Test
    fun aMoveGestureIsOneStep() {
        var d = withLayer()
        val moved = LayerTransform.create(0.3f, 0.6f, 0.5f, 25f)
        d = d.reduce(EditAction.LayerTransformLive("L1", LayerTransform.create(0.4f, 0.5f, 0.7f, 5f)))
            .reduce(EditAction.LayerTransformLive("L1", moved))
        assertTrue(d.isDragging)
        assertEquals(moved, d.effectiveState.layers.find("L1")!!.transform)
        d = d.reduce(EditAction.LayerCommit)
        assertEquals(moved, d.state.layers.find("L1")!!.transform)
        val back = d.reduce(EditAction.Undo)
        assertEquals(0.75f, back.state.layers.find("L1")!!.transform.scale, 1e-4f)
    }

    @Test
    fun anInvalidTransformIsRefused() {
        val d = withLayer()
        val bad = d.reduce(EditAction.LayerTransformLive("L1", LayerTransform(scale = 100f)))
        assertSame(d, bad)
        assertFalse(bad.isDragging)
    }

    @Test
    fun flipsAndResetOfThePlacement() {
        var d = withLayer()
        d = d.reduce(EditAction.FlipLayer("L1", horizontal = true))
        assertTrue(d.state.layers.find("L1")!!.transform.flipH)
        d = d.reduce(EditAction.FlipLayer("L1", horizontal = false))
        assertTrue(d.state.layers.find("L1")!!.transform.flipV)
        d = d.reduce(EditAction.FlipLayer("L1", horizontal = true))
        assertFalse(d.state.layers.find("L1")!!.transform.flipH)
        d = d.reduce(EditAction.LayerTransformLive("L1", LayerTransform.create(0.1f, 0.9f, 2f, 40f, flipV = true)))
            .reduce(EditAction.LayerCommit)
        d = d.reduce(EditAction.ResetLayerTransform("L1"))
        val t = d.state.layers.find("L1")!!.transform
        assertEquals(0.75f, t.scale, 1e-4f)
        assertEquals(0.5f, t.cx, 0f)
        assertEquals(0f, t.rotation, 0f)
        assertFalse(t.flipV)
        // Resetting a layer that is in place already changes nothing.
        assertSame(d.history, d.reduce(EditAction.ResetLayerTransform("L1")).history)
    }

    @Test
    fun resettingACopyOfThePhotoPutsItBackOverThePhoto() {
        var d = withLayer(LayerSource.BaseCopy)
        d = d.reduce(EditAction.LayerTransformLive("L1", LayerTransform.create(0.2f, 0.2f, 0.3f, 0f))).reduce(EditAction.LayerCommit)
        d = d.reduce(EditAction.ResetLayerTransform("L1"))
        assertEquals(LayerTransform(), d.state.layers.find("L1")!!.transform)
    }

    @Test
    fun aMaskIsAddedOnceAndStepsAreAddedToIt() {
        var d = withLayer()
        d = d.reduce(EditAction.AddMask("L1", hideAll = true))
        assertTrue(d.state.layers.find("L1")!!.mask!!.hideAll)
        // A second AddMask does not replace what is there.
        assertSame(d, d.reduce(EditAction.AddMask("L1", hideAll = false)))
        d = d.reduce(EditAction.AddMaskOp("L1", stroke()))
        assertEquals(1, d.state.layers.find("L1")!!.mask!!.ops.size)
        d = d.reduce(EditAction.AddMaskOp("L1", MaskOp.Invert))
        assertEquals(2, d.state.layers.find("L1")!!.mask!!.ops.size)
        assertEquals(1, d.reduce(EditAction.Undo).state.layers.find("L1")!!.mask!!.ops.size)
        d = d.reduce(EditAction.RemoveMask("L1"))
        assertNull(d.state.layers.find("L1")!!.mask)
        assertNotNull(d.reduce(EditAction.Undo).state.layers.find("L1")!!.mask)
    }

    @Test
    fun aMaskStepOnALayerWithoutMaskStartsAPlainOne() {
        val d = withLayer().reduce(EditAction.AddMaskOp("L1", stroke()))
        val mask = d.state.layers.find("L1")!!.mask!!
        assertFalse(mask.hideAll)
        assertEquals(1, mask.ops.size)
    }

    @Test
    fun maskStepsOverTheLimitsAreIgnored() {
        var d = withLayer().reduce(EditAction.AddMask("L1", false))
        repeat(com.fatih.photoeditor.domain.model.LayerMask.MAX_OPS) { d = d.reduce(EditAction.AddMaskOp("L1", MaskOp.Invert)) }
        assertFalse(d.state.layers.canAddMaskOp("L1", MaskOp.Invert))
        assertSame(d, d.reduce(EditAction.AddMaskOp("L1", MaskOp.Invert)))
        // An invalid step never gets in.
        val e = withLayer()
        assertSame(e, e.reduce(EditAction.AddMaskOp("L1", MaskOp.Stroke(MaskMode.HIDE, emptyList(), 0.1f, 50, 50))))
        assertSame(e, e.reduce(EditAction.AddMaskOp("L9", stroke())))
    }

    @Test
    fun resetLayersRemovesAllInOneStepAndKeepsOtherEdits() {
        val d = withLayer().reduce(EditAction.AddLayer(LayerSource.BaseCopy)).reduce(EditAction.RotateRight)
        val reset = d.reduce(EditAction.ResetLayers)
        assertTrue(reset.state.layers.isNone)
        assertEquals(d.state.orientation, reset.state.orientation)
        assertEquals(2, reset.reduce(EditAction.Undo).state.layers.items.size)
        assertSame(doc, doc.reduce(EditAction.ResetLayers))
    }

    @Test
    fun layersCountAsAPixelEdit() {
        val d = withLayer()
        assertFalse(d.state.hasNoPixelEdits)
        assertFalse(d.state.isOriginal)
        assertTrue(EditState.Original.isOriginal)
        // Reset takes them away with everything else.
        assertTrue(d.reduce(EditAction.Reset).state.isOriginal)
    }

    @Test
    fun layersAreLeftAloneWhileCropping() {
        val d = withLayer().reduce(EditAction.StartCrop)
        assertTrue(d.isCropping)
        for (action in listOf(
            EditAction.AddLayer(image),
            EditAction.DuplicateLayer("L1"),
            EditAction.DeleteLayer("L1"),
            EditAction.MoveLayer("L1", 1),
            EditAction.SetLayerVisible("L1", false),
            EditAction.SetLayerBlend("L1", BlendMode.SCREEN),
            EditAction.FlipLayer("L1", true),
            EditAction.ResetLayerTransform("L1"),
            EditAction.LayerOpacityLive("L1", 10),
            EditAction.LayerTransformLive("L1", LayerTransform.create(0.1f, 0.1f, 0.5f, 0f)),
            EditAction.LayerCommit,
            EditAction.AddMask("L1", true),
            EditAction.AddMaskOp("L1", stroke()),
            EditAction.RemoveMask("L1"),
            EditAction.ResetLayers,
        )) {
            assertSame("$action", d, d.reduce(action))
        }
        // Applying the crop afterwards keeps the layers.
        val applied = d.reduce(EditAction.DragCrop(CropRect.Full, CropHandle.TOP_LEFT, 0.1f, 0.1f)).reduce(EditAction.ApplyCrop)
        assertEquals(1, applied.state.layers.items.size)
        assertFalse(applied.state.crop.isFull)
    }

    @Test
    fun undoDuringADragThrowsTheDragAway() {
        var d = withLayer()
        d = d.reduce(EditAction.LayerOpacityLive("L1", 30))
        d = d.reduce(EditAction.Undo)
        assertFalse(d.isDragging)
        assertNull(d.layersDraft)
    }

    @Test
    fun aSavedEditReopensWithItsLayersAndUndoLeadsBackToTheOriginal() {
        val saved = withLayer().reduce(EditAction.AddMaskOp("L1", stroke())).state
        val reopened = EditorDocument.open(400, 300, saved)
        assertEquals(saved.layers, reopened.state.layers)
        assertTrue(reopened.reduce(EditAction.Undo).state.layers.isNone)
    }
}
