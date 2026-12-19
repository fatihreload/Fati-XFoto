package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.geometry.CropHandle
import com.fatih.photoeditor.domain.geometry.CropMath
import com.fatih.photoeditor.domain.history.History
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.AspectRatio
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.layers.LayerGeometry
import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.LayerMask
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.LayerTransform
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.Overlay
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint

/** A crop being edited but not yet applied. */
data class CropDraft(val rect: CropRect, val aspect: AspectRatio = AspectRatio.FREE)

sealed interface EditAction {
    data object RotateLeft : EditAction
    data object RotateRight : EditAction
    data object FlipHorizontal : EditAction
    data object FlipVertical : EditAction
    data object Undo : EditAction
    data object Redo : EditAction
    data object Reset : EditAction

    data object StartCrop : EditAction
    data class SelectAspect(val aspect: AspectRatio) : EditAction

    /** [dx]/[dy] are measured from where the drag began, against [startRect]. */
    data class DragCrop(
        val startRect: CropRect,
        val handle: CropHandle,
        val dx: Float,
        val dy: Float,
    ) : EditAction

    data object ResetCrop : EditAction
    data object ApplyCrop : EditAction
    data object CancelCrop : EditAction

    /**
     * A slider is being dragged. Shows the result at once but does not touch the undo
     * history, so a whole drag becomes a single step once [AdjustCommit] arrives.
     */
    data class AdjustLive(val kind: AdjustmentKind, val value: Int) : EditAction
    data object AdjustCommit : EditAction

    /** One slider back to 0 as one undo step. */
    data class ResetAdjustment(val kind: AdjustmentKind) : EditAction

    /** Every slider back to 0 as one undo step; geometry is kept. */
    data object ResetAdjustments : EditAction

    /**
     * Stage 3: a colour control is being dragged (a curve point, a wheel, a slider). Works like
     * [AdjustLive]: shown at once, outside the undo history until [GradeCommit].
     */
    data class GradeLive(val grading: ColorGrading) : EditAction
    data object GradeCommit : EditAction

    /** One finished colour change (picking a LUT, resetting a section) as one undo step. */
    data class SetGrading(val grading: ColorGrading) : EditAction

    /** All colour grading back to nothing as one undo step; adjustments and geometry are kept. */
    data object ResetGrading : EditAction

    /**
     * Stage 4: an effect slider is being dragged. Like [AdjustLive]: shown at once, outside the
     * undo history until [EffectCommit].
     */
    data class EffectLive(val kind: EffectKind, val value: Int) : EditAction
    data object EffectCommit : EditAction

    /** One finished change of the effects (a section reset) as one undo step. */
    data class SetEffects(val effects: Effects) : EditAction

    /** All effects back to nothing as one undo step; filter, colour and geometry are kept. */
    data object ResetEffects : EditAction

    /** Picks a filter, or null for none, as one undo step. */
    data class SetFilter(val filter: FilterSelection?) : EditAction

    /** The strength slider of the chosen filter is being dragged; see [EffectLive]. */
    data class FilterStrengthLive(val strength: Int) : EditAction
    data object FilterStrengthCommit : EditAction

    /**
     * Stage 5: one finished retouching step (a stroke, a tap, the faces found) as one undo step.
     * Ignored when the limits of [Retouch] are reached; check [Retouch.canAdd] to tell the person.
     */
    data class AddRetouch(val op: RetouchOp) : EditAction

    /**
     * The restore brush of "Bentuk ulang": every reshaping step it touches is taken away, as one undo
     * step. [radius] is a fraction of the longer side of a photo [width] by [height].
     */
    data class RestoreReshape(
        val points: List<RetouchPoint>,
        val radius: Float,
        val width: Int,
        val height: Int,
    ) : EditAction

    /** All retouching removed as one undo step; everything else is kept. */
    data object ResetRetouch : EditAction

    /**
     * Stage 6: a new layer on top, as large as fits the photo and in its middle, as one undo step.
     * Ignored when there are already [Layers.MAX_LAYERS]; check [Layers.canAddLayer] to tell the person.
     */
    data class AddLayer(val source: LayerSource) : EditAction

    /** A copy of a layer right above it, with its mask, opacity and blend mode. */
    data class DuplicateLayer(val id: String) : EditAction
    data class DeleteLayer(val id: String) : EditAction

    /** Moves a layer [offset] places up (positive) or down (negative). */
    data class MoveLayer(val id: String, val offset: Int) : EditAction
    data class SetLayerVisible(val id: String, val visible: Boolean) : EditAction
    data class SetLayerBlend(val id: String, val blend: BlendMode) : EditAction

    /** Mirrors a layer, as one undo step. */
    data class FlipLayer(val id: String, val horizontal: Boolean) : EditAction

    /** A layer back to the middle of the photo, as large as fits, upright and not mirrored. */
    data class ResetLayerTransform(val id: String) : EditAction

    /**
     * An opacity slider or a move, pinch or twist is going on. Like [AdjustLive]: shown at once, outside
     * the undo history until [LayerCommit].
     */
    data class LayerOpacityLive(val id: String, val opacity: Int) : EditAction
    data class LayerTransformLive(val id: String, val transform: LayerTransform) : EditAction
    data object LayerCommit : EditAction

    /** Gives a layer a mask that shows all of it, or none of it. Ignored when it has one already. */
    data class AddMask(val id: String, val hideAll: Boolean) : EditAction

    /** One more step on a layer's mask (a brush stroke, a selection, a colour range, invert) as one undo step. */
    data class AddMaskOp(val id: String, val op: MaskOp) : EditAction
    data class RemoveMask(val id: String) : EditAction

    /** Every layer removed as one undo step; the photo and the other edits are kept. */
    data object ResetLayers : EditAction

    /**
     * Stage 7: a finished change of the design (an element added, edited, moved, removed; a frame, a border
     * or a watermark set) as one undo step. The new [Design] is built with its own functions; one that
     * breaks the limits of the model is ignored.
     */
    data class SetDesign(val design: Design) : EditAction

    /**
     * An element is being moved, turned or scaled, or a slider is being dragged. Like [AdjustLive]: shown
     * at once, outside the undo history until [DesignCommit]. The design is drawn over the preview, so
     * this never makes the picture render again.
     */
    data class DesignLive(val design: Design) : EditAction
    data object DesignCommit : EditAction

    /** All design elements, the frame, the border and the watermark removed as one undo step. */
    data object ResetDesign : EditAction

    /**
     * Picks an overlay (snow, rain and so on), or [Overlay.None] to remove it, as one undo step. An overlay that
     * breaks the limits of the model is ignored.
     */
    data class SetOverlay(val overlay: Overlay) : EditAction

    /**
     * The amount slider of the overlay is being dragged: shown at once, outside the undo history until
     * [OverlayCommit]. The overlay is drawn over the preview, so this never makes the picture render again.
     */
    data class OverlayLive(val overlay: Overlay) : EditAction
    data object OverlayCommit : EditAction
}

/** The complete editing session for one photo, as an immutable value. */
data class EditorDocument(
    val imageWidth: Int,
    val imageHeight: Int,
    val history: History<EditState> = History(EditState.Original),
    val cropDraft: CropDraft? = null,
    val adjustDraft: Adjustments? = null,
    val gradeDraft: ColorGrading? = null,
    val effectsDraft: Effects? = null,
    val filterStrengthDraft: Int? = null,
    val layersDraft: Layers? = null,
    val designDraft: Design? = null,
    val overlayDraft: Overlay? = null,
) {
    val state: EditState get() = history.present
    val isCropping: Boolean get() = cropDraft != null

    /** What the sliders show: the value being dragged, otherwise the committed one. */
    val effectiveAdjustments: Adjustments get() = adjustDraft ?: state.adjustments

    /** What the colour controls show: the value being dragged, otherwise the committed one. */
    val effectiveGrading: ColorGrading get() = gradeDraft ?: state.grading

    /** What the effect sliders show: the value being dragged, otherwise the committed one. */
    val effectiveEffects: Effects get() = effectsDraft ?: state.effects

    /** The chosen filter with the strength being dragged, if any. */
    val effectiveFilter: FilterSelection?
        get() {
            val chosen = state.filter ?: return null
            return filterStrengthDraft?.let { chosen.copy(strength = it) } ?: chosen
        }

    /** What the layer controls show: the opacity or position being dragged, otherwise the committed layers. */
    val effectiveLayers: Layers get() = layersDraft ?: state.layers

    /** What the design controls show: the position or slider being dragged, otherwise the committed design. */
    val effectiveDesign: Design get() = designDraft ?: state.design

    /** What the overlay controls show: the amount being dragged, otherwise the committed overlay. */
    val effectiveOverlay: Overlay get() = overlayDraft ?: state.overlay

    /**
     * Whether something is being dragged right now (the preview then renders at reduced size). A design drag is
     * not counted: the design is drawn over the preview, so the picture underneath stays as it is.
     */
    val isDragging: Boolean
        get() = adjustDraft != null || gradeDraft != null || effectsDraft != null || filterStrengthDraft != null ||
            layersDraft != null

    /** What the preview should draw. */
    val effectiveState: EditState
        get() = if (!isDragging && designDraft == null && overlayDraft == null) {
            state
        } else {
            state.copy(
                adjustments = effectiveAdjustments,
                grading = effectiveGrading,
                effects = effectiveEffects,
                filter = effectiveFilter,
                layers = effectiveLayers,
                design = effectiveDesign,
                overlay = effectiveOverlay,
            )
        }

    private val orientedWidth: Int
        get() = if (state.orientation.swapsAxes) imageHeight else imageWidth
    private val orientedHeight: Int
        get() = if (state.orientation.swapsAxes) imageWidth else imageHeight

    fun reduce(action: EditAction): EditorDocument {
        val draft = cropDraft
        return if (draft != null) reduceCropping(action, draft) else reduceIdle(action)
    }

    private fun reduceIdle(action: EditAction): EditorDocument = when (action) {
        EditAction.RotateLeft -> commit(state.rotateLeft())
        EditAction.RotateRight -> commit(state.rotateRight())
        EditAction.FlipHorizontal -> commit(state.flipHorizontal())
        EditAction.FlipVertical -> commit(state.flipVertical())
        EditAction.Undo -> withoutDrafts().copy(history = history.undo())
        EditAction.Redo -> withoutDrafts().copy(history = history.redo())
        EditAction.Reset ->
            if (state.isOriginal) withoutDrafts() else commit(EditState.Original)
        EditAction.StartCrop -> withoutDrafts().copy(cropDraft = CropDraft(state.crop))
        is EditAction.AdjustLive ->
            copy(adjustDraft = effectiveAdjustments.withValue(action.kind, action.value))
        EditAction.AdjustCommit -> adjustDraft?.let { commitAdjustments(it) } ?: this
        is EditAction.ResetAdjustment ->
            commitAdjustments(effectiveAdjustments.withValue(action.kind, 0))
        EditAction.ResetAdjustments -> commitAdjustments(Adjustments.None)
        is EditAction.GradeLive -> if (action.grading.isValid) copy(gradeDraft = action.grading) else this
        EditAction.GradeCommit -> gradeDraft?.let { commitGrading(it) } ?: this
        is EditAction.SetGrading -> commitGrading(action.grading)
        EditAction.ResetGrading -> commitGrading(ColorGrading.None)
        is EditAction.EffectLive -> copy(effectsDraft = effectiveEffects.with(action.kind, action.value))
        EditAction.EffectCommit -> effectsDraft?.let { commit(state.copy(effects = it)) } ?: this
        is EditAction.SetEffects -> commit(state.copy(effects = action.effects))
        EditAction.ResetEffects -> commit(state.copy(effects = Effects.None))
        is EditAction.SetFilter ->
            if (action.filter == null || action.filter.isValid) commit(state.copy(filter = action.filter)) else withoutDrafts()
        is EditAction.FilterStrengthLive ->
            if (state.filter != null) {
                copy(filterStrengthDraft = action.strength.coerceIn(0, FilterSelection.MAX_STRENGTH))
            } else {
                this
            }
        EditAction.FilterStrengthCommit -> commitFilterStrength()
        is EditAction.AddRetouch ->
            if (state.retouch.canAdd(action.op)) commit(state.copy(retouch = state.retouch.plus(action.op))) else this
        is EditAction.RestoreReshape -> {
            val next = state.retouch.withoutReshapeNear(action.points, action.radius, action.width, action.height)
            if (next == state.retouch) this else commit(state.copy(retouch = next))
        }
        EditAction.ResetRetouch ->
            if (state.retouch.isNone) this else commit(state.copy(retouch = Retouch.None))
        is EditAction.AddLayer -> addLayer(action.source)
        is EditAction.DuplicateLayer -> commitLayers(state.layers.duplicated(action.id))
        is EditAction.DeleteLayer -> commitLayers(state.layers.removed(action.id))
        is EditAction.MoveLayer -> commitLayers(state.layers.moved(action.id, action.offset))
        is EditAction.SetLayerVisible ->
            commitLayers(state.layers.changed(action.id) { it.copy(visible = action.visible) })
        is EditAction.SetLayerBlend ->
            commitLayers(state.layers.changed(action.id) { it.copy(blend = action.blend) })
        is EditAction.FlipLayer -> commitLayers(
            state.layers.changed(action.id) {
                val t = it.transform
                it.copy(transform = if (action.horizontal) t.copy(flipH = !t.flipH) else t.copy(flipV = !t.flipV))
            },
        )
        is EditAction.ResetLayerTransform -> commitLayers(
            state.layers.changed(action.id) { it.copy(transform = fittedTransform(it.source)) },
        )
        is EditAction.LayerOpacityLive ->
            layerDraft(effectiveLayers.changed(action.id) { it.copy(opacity = action.opacity.coerceIn(0, 100)) })
        is EditAction.LayerTransformLive ->
            if (action.transform.isValid) {
                layerDraft(effectiveLayers.changed(action.id) { it.copy(transform = action.transform) })
            } else {
                this
            }
        EditAction.LayerCommit -> layersDraft?.let { commitLayers(it) } ?: this
        is EditAction.AddMask ->
            if (state.layers.find(action.id)?.mask != null) {
                this
            } else {
                commitLayers(state.layers.changed(action.id) { it.copy(mask = LayerMask(action.hideAll)) })
            }
        is EditAction.AddMaskOp ->
            if (state.layers.canAddMaskOp(action.id, action.op)) {
                commitLayers(state.layers.changed(action.id) { it.copy(mask = (it.mask ?: LayerMask()).plus(action.op)) })
            } else {
                this
            }
        is EditAction.RemoveMask ->
            commitLayers(state.layers.changed(action.id) { it.copy(mask = null) })
        EditAction.ResetLayers ->
            if (state.layers.isNone) this else commit(state.copy(layers = Layers.None))
        is EditAction.SetDesign -> commitDesign(action.design)
        is EditAction.DesignLive ->
            if (!action.design.isValid || action.design == effectiveDesign) this else copy(designDraft = action.design)
        EditAction.DesignCommit -> designDraft?.let { commitDesign(it) } ?: this
        EditAction.ResetDesign ->
            if (state.design.isNone) withoutDrafts() else commit(state.copy(design = Design.None))
        is EditAction.SetOverlay -> commitOverlay(action.overlay)
        is EditAction.OverlayLive ->
            if (!action.overlay.isValid || action.overlay == effectiveOverlay) this else copy(overlayDraft = action.overlay)
        EditAction.OverlayCommit -> overlayDraft?.let { commitOverlay(it) } ?: this
        is EditAction.SelectAspect,
        is EditAction.DragCrop,
        EditAction.ResetCrop,
        EditAction.ApplyCrop,
        EditAction.CancelCrop,
        -> this
    }

    private fun reduceCropping(action: EditAction, draft: CropDraft): EditorDocument =
        when (action) {
            is EditAction.SelectAspect -> {
                val ratio = action.aspect.fractionRatio(orientedWidth, orientedHeight)
                val rect = if (ratio == null) draft.rect else CropMath.largestCentered(ratio)
                copy(cropDraft = CropDraft(rect, action.aspect))
            }
            is EditAction.DragCrop -> {
                val ratio = draft.aspect.fractionRatio(orientedWidth, orientedHeight)
                val rect = CropMath.drag(
                    action.startRect,
                    action.handle,
                    action.dx,
                    action.dy,
                    ratio,
                )
                copy(cropDraft = draft.copy(rect = rect))
            }
            EditAction.ResetCrop -> copy(cropDraft = CropDraft(CropRect.Full))
            EditAction.ApplyCrop -> copy(
                history = history.push(state.copy(crop = draft.rect)),
                cropDraft = null,
            )
            EditAction.CancelCrop -> copy(cropDraft = null)
            EditAction.RotateLeft,
            EditAction.RotateRight,
            EditAction.FlipHorizontal,
            EditAction.FlipVertical,
            EditAction.Undo,
            EditAction.Redo,
            EditAction.Reset,
            EditAction.StartCrop,
            is EditAction.AdjustLive,
            EditAction.AdjustCommit,
            is EditAction.ResetAdjustment,
            EditAction.ResetAdjustments,
            is EditAction.GradeLive,
            EditAction.GradeCommit,
            is EditAction.SetGrading,
            EditAction.ResetGrading,
            is EditAction.EffectLive,
            EditAction.EffectCommit,
            is EditAction.SetEffects,
            EditAction.ResetEffects,
            is EditAction.SetFilter,
            is EditAction.FilterStrengthLive,
            EditAction.FilterStrengthCommit,
            is EditAction.AddRetouch,
            is EditAction.RestoreReshape,
            EditAction.ResetRetouch,
            is EditAction.AddLayer,
            is EditAction.DuplicateLayer,
            is EditAction.DeleteLayer,
            is EditAction.MoveLayer,
            is EditAction.SetLayerVisible,
            is EditAction.SetLayerBlend,
            is EditAction.FlipLayer,
            is EditAction.ResetLayerTransform,
            is EditAction.LayerOpacityLive,
            is EditAction.LayerTransformLive,
            EditAction.LayerCommit,
            is EditAction.AddMask,
            is EditAction.AddMaskOp,
            is EditAction.RemoveMask,
            EditAction.ResetLayers,
            is EditAction.SetDesign,
            is EditAction.DesignLive,
            EditAction.DesignCommit,
            EditAction.ResetDesign,
            is EditAction.SetOverlay,
            is EditAction.OverlayLive,
            EditAction.OverlayCommit,
            -> this
        }

    private fun withoutDrafts(): EditorDocument =
        copy(
            adjustDraft = null,
            gradeDraft = null,
            effectsDraft = null,
            filterStrengthDraft = null,
            layersDraft = null,
            designDraft = null,
            overlayDraft = null,
        )

    private fun commit(next: EditState): EditorDocument =
        copy(
            history = history.push(next),
            adjustDraft = null,
            gradeDraft = null,
            effectsDraft = null,
            filterStrengthDraft = null,
            layersDraft = null,
            designDraft = null,
            overlayDraft = null,
        )

    /** An overlay that breaks the limits of the model is ignored, never stored. */
    private fun commitOverlay(overlay: Overlay): EditorDocument = when {
        !overlay.isValid -> copy(overlayDraft = null)
        overlay == state.overlay -> copy(overlayDraft = null)
        else -> commit(state.copy(overlay = overlay))
    }

    /** A design that breaks the limits of the model (a corrupt value from outside) is ignored, never stored. */
    private fun commitDesign(design: Design): EditorDocument = when {
        !design.isValid -> copy(designDraft = null)
        design == state.design -> copy(designDraft = null)
        else -> commit(state.copy(design = design))
    }

    private fun commitLayers(layers: Layers): EditorDocument =
        if (layers == state.layers) withoutDrafts() else commit(state.copy(layers = layers))

    /** The layers being dragged, or no draft at all when the change did not take. */
    private fun layerDraft(layers: Layers): EditorDocument =
        if (layers == effectiveLayers) this else copy(layersDraft = layers)

    /** Where a new layer goes: as large as fits and in the middle. A copy of the photo is the photo's own size. */
    private fun fittedTransform(source: LayerSource): LayerTransform = when (source) {
        is LayerSource.Image -> LayerGeometry.fit(imageWidth, imageHeight, source.width, source.height)
        LayerSource.BaseCopy -> LayerTransform()
    }

    private fun addLayer(source: LayerSource): EditorDocument {
        if (source is LayerSource.Image && !source.isValid) return this
        val layers = state.layers
        if (!layers.canAddLayer) return this
        return commitLayers(layers.added(source, fittedTransform(source)))
    }

    private fun commitFilterStrength(): EditorDocument {
        val strength = filterStrengthDraft ?: return this
        val chosen = state.filter ?: return withoutDrafts()
        return commit(state.copy(filter = chosen.copy(strength = strength)))
    }

    /** Grading that fails validation (a corrupt value from outside) is ignored, never stored. */
    private fun commitGrading(grading: ColorGrading): EditorDocument =
        if (grading.isValid) commit(state.copy(grading = grading)) else copy(gradeDraft = null)

    private fun commitAdjustments(adjustments: Adjustments): EditorDocument =
        commit(state.copy(adjustments = adjustments))

    companion object {
        /** Reopens a saved edit; Undo still leads back to the untouched original. */
        fun open(imageWidth: Int, imageHeight: Int, saved: EditState? = null): EditorDocument {
            val base = History(EditState.Original)
            return EditorDocument(
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                history = if (saved == null) base else base.push(saved),
            )
        }
    }
}
