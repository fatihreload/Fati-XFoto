package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.geometry.CropHandle
import com.fatih.photoeditor.domain.geometry.CropMath
import com.fatih.photoeditor.domain.history.History
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.AspectRatio
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState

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
}

/** The complete editing session for one photo, as an immutable value. */
data class EditorDocument(
    val imageWidth: Int,
    val imageHeight: Int,
    val history: History<EditState> = History(EditState.Original),
    val cropDraft: CropDraft? = null,
    val adjustDraft: Adjustments? = null,
) {
    val state: EditState get() = history.present
    val isCropping: Boolean get() = cropDraft != null

    /** What the sliders show: the value being dragged, otherwise the committed one. */
    val effectiveAdjustments: Adjustments get() = adjustDraft ?: state.adjustments

    /** What the preview should draw. */
    val effectiveState: EditState
        get() = if (adjustDraft == null) state else state.copy(adjustments = adjustDraft)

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
        EditAction.Undo -> copy(history = history.undo(), adjustDraft = null)
        EditAction.Redo -> copy(history = history.redo(), adjustDraft = null)
        EditAction.Reset ->
            if (state.isOriginal) copy(adjustDraft = null) else commit(EditState.Original)
        EditAction.StartCrop -> copy(cropDraft = CropDraft(state.crop), adjustDraft = null)
        is EditAction.AdjustLive ->
            copy(adjustDraft = effectiveAdjustments.withValue(action.kind, action.value))
        EditAction.AdjustCommit -> adjustDraft?.let { commitAdjustments(it) } ?: this
        is EditAction.ResetAdjustment ->
            commitAdjustments(effectiveAdjustments.withValue(action.kind, 0))
        EditAction.ResetAdjustments -> commitAdjustments(Adjustments.None)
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
            -> this
        }

    private fun commit(next: EditState): EditorDocument =
        copy(history = history.push(next), adjustDraft = null)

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
