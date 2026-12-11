package com.fatih.photoeditor.domain.model

/**
 * Every editing decision, stored apart from the source file (non-destructive editing).
 * Render order: source -> [orientation] -> [crop] -> [adjustments] -> [grading]. Both act on each
 * pixel on its own, so they give the same result before or after turning and cropping.
 *
 * Later stages add filters and so on here.
 */
data class EditState(
    val orientation: Orientation = Orientation.Identity,
    val crop: CropRect = CropRect.Full,
    val adjustments: Adjustments = Adjustments.None,
    val grading: ColorGrading = ColorGrading.None,
) {
    val isOriginal: Boolean
        get() = orientation.isIdentity && crop.isFull && adjustments.isNone && grading.isNone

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
