package com.fatih.photoeditor.domain.model

/**
 * Every editing decision, stored apart from the source file (non-destructive editing).
 * Render order: source -> [retouch] (on the upright photo) -> [orientation] -> [crop] -> noise
 * reduction -> [adjustments] -> [grading] -> [filter] -> clarity / texture / sharpness / dehaze ->
 * vignette -> grain.
 * Adjustments, grading and the filter act on each pixel on its own, so they give the same result
 * before or after turning and cropping. Effects look at neighbouring pixels or at the position
 * inside the finished frame, so they are always calculated for the cropped, turned picture.
 *
 * Later stages add layers and so on here.
 */
data class EditState(
    val orientation: Orientation = Orientation.Identity,
    val crop: CropRect = CropRect.Full,
    val adjustments: Adjustments = Adjustments.None,
    val grading: ColorGrading = ColorGrading.None,
    val effects: Effects = Effects.None,
    val filter: FilterSelection? = null,
    val retouch: Retouch = Retouch.None,
) {
    val isOriginal: Boolean
        get() = orientation.isIdentity && crop.isFull && hasNoPixelEdits

    /** Nothing here changes a pixel: no retouching, adjustments, grading, effects or filter (turning and cropping aside). */
    val hasNoPixelEdits: Boolean
        get() = adjustments.isNone && grading.isNone && effects.isNone && filter == null && retouch.isNone

    fun rotateLeft(): EditState = reoriented(Orientation.RotateLeft)
    fun rotateRight(): EditState = reoriented(Orientation.RotateRight)
    fun flipHorizontal(): EditState = reoriented(Orientation.FlipHorizontal)
    fun flipVertical(): EditState = reoriented(Orientation.FlipVertical)

    /** The crop follows the picture so the same content stays selected. */
    private fun reoriented(step: Orientation): EditState =
        copy(orientation = orientation.then(step), crop = crop.transformedBy(step))

    companion object {
        val Original = EditState()
    }
}
