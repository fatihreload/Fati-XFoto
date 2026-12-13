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
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchOp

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

    /** All retouching removed as one undo step; everything else is kept. */
    data object ResetRetouch : EditAction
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

    /** Whether something is being dragged right now (the preview then renders at reduced size). */
    val isDragging: Boolean
        get() = adjustDraft != null || gradeDraft != null || effectsDraft != null || filterStrengthDraft != null

    /** What the preview should draw. */
    val effectiveState: EditState
        get() = if (!isDragging) {
            state
        } else {
            state.copy(
                adjustments = effectiveAdjustments,
                grading = effectiveGrading,
                effects = effectiveEffects,
                filter = effectiveFilter,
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
        EditAction.ResetRetouch ->
            if (state.retouch.isNone) this else commit(state.copy(retouch = Retouch.None))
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
            EditAction.ResetRetouch,
            -> this
        }

    private fun withoutDrafts(): EditorDocument =
        copy(adjustDraft = null, gradeDraft = null, effectsDraft = null, filterStrengthDraft = null)

    private fun commit(next: EditState): EditorDocument =
        copy(history = history.push(next), adjustDraft = null, gradeDraft = null, effectsDraft = null, filterStrengthDraft = null)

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
