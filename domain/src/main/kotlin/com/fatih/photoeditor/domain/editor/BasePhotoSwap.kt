package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation

/**
 * Which edits stay when a picture made from the edited photo (an AI result) becomes the new main photo.
 *
 * The AI works on the picture the editor shows, so retouching, layers, adjustments, colour grading, the
 * filter and the effects are already in it and must not be applied a second time. Two things are not:
 * - the [EditState.design] (text, stickers, frame...) is always drawn over the finished picture, so it stays;
 * - turning and cropping are part of the shown picture only while an effect is on (see [RenderSpec.previewKey]).
 *   Otherwise the new photo still has to be turned and cropped, so they stay.
 */
object BasePhotoSwap {

    fun carriedState(state: EditState): EditState {
        val shown = RenderSpec.previewKey(state)
        // The shown picture already has the turn and the crop in it exactly when the key kept them.
        val baked = shown.orientation == state.orientation && shown.crop == state.crop
        return EditState(
            orientation = if (baked) Orientation.Identity else state.orientation,
            crop = if (baked) CropRect.Full else state.crop,
            design = state.design,
        )
    }
}
