package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.filter.FilterCatalog
import com.fatih.photoeditor.domain.geometry.FrameInfo
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.lut.Lut3D
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.Orientation

/**
 * What the preview, the filter thumbnails and the export all render: one description of every
 * pixel-level edit, made from an [EditState]. Building it in one place is what keeps all three
 * identical.
 *
 * @property lutMissing the look-up table the person chose is gone, so that step is skipped
 */
class RenderSpec(
    val color: PixelPipeline,
    val effects: Effects,
    val orientation: Orientation,
    val crop: CropRect,
    val lutMissing: Boolean = false,
) {
    val isIdentity: Boolean get() = color.isIdentity && effects.isNone

    /**
     * Whether the result depends on how the picture is turned and cropped: effects sit relative to
     * the crop frame, and their radii follow its size. Only then does turning or cropping make the
     * preview render again.
     */
    val dependsOnFrame: Boolean get() = !effects.isNone

    /**
     * For an upright bitmap of the whole photo, like the preview: the picture is turned and cropped
     * only when drawn, so effects are placed relative to the crop frame.
     */
    fun forWholePhoto(width: Int, height: Int): ImagePipeline {
        val plan = RenderGeometry.plan(width, height, EditState(orientation, crop))
        return ImagePipeline(color, effects, FrameInfo.of(plan), width)
    }

    /** For a bitmap that already is the finished picture, like the export. */
    fun forFinishedPicture(width: Int, height: Int): ImagePipeline =
        ImagePipeline(color, effects, FrameInfo.identity(width, height), width)

    companion object {
        /**
         * @param lutFor finds a look-up table by id; null when it does not exist (any more)
         */
        fun of(state: EditState, lutFor: (String) -> Lut3D?): RenderSpec {
            val userLut = state.grading.lut?.let { lutFor(it.id) }
            val lutMissing = state.grading.lut != null && userLut == null

            val selection = state.filter?.takeIf { it.isValid }
            val preset = selection?.let { FilterCatalog.find(it.id) }
            if (selection == null || preset == null) {
                return RenderSpec(
                    PixelPipeline(state.adjustments, state.grading, userLut),
                    state.effects,
                    state.orientation,
                    state.crop,
                    lutMissing,
                )
            }
            // The filter is a look on top of the person's own edits.
            val look = preset.look.at(selection.strength)
            val filterLut = look.grading.lut?.let { lutFor(it.id) }
            val filter = PixelPipeline(look.adjustments, look.grading, filterLut)
            return RenderSpec(
                PixelPipeline(state.adjustments, state.grading, userLut, next = filter),
                state.effects + look.effects,
                state.orientation,
                state.crop,
                lutMissing,
            )
        }

        /** The built-in or imported look-up tables [state] needs: the person's own and the one inside its filter. */
        fun lutIdsOf(state: EditState): List<String> {
            val own = state.grading.lut?.id
            val inFilter = presetOf(state)?.look?.grading?.lut?.id
            return listOfNotNull(own, inFilter).distinct()
        }

        /**
         * What the preview picture depends on, and nothing else. Two states with the same key give the
         * same preview, so the editor renders again only when the key changes: turning or cropping
         * matters only while an effect is on, because effects sit relative to the crop frame. The design is left out.
         */
        fun previewKey(state: EditState): EditState {
            val effects = state.effects + (presetOf(state)?.let { it.look.at(state.filter?.strength ?: 0).effects } ?: Effects.None)
            val frame = !effects.isNone
            return state.copy(
                orientation = if (frame) state.orientation else Orientation(),
                crop = if (frame) state.crop else CropRect.Full,
                // The design is drawn over the picture as it is shown, so it never needs the preview redone.
                design = Design.None,
            )
        }

        private fun presetOf(state: EditState) =
            state.filter?.takeIf { it.isValid }?.let { FilterCatalog.find(it.id) }
    }
}
