package com.fatih.photoeditor.domain.model

/**
 * Every editing decision, stored apart from the source file (non-destructive editing).
 * Render order: source -> [retouch] (on the upright photo) -> [layers] (also on the upright photo) ->
 * [orientation] -> [crop] -> noise reduction -> [adjustments] -> [grading] -> [filter] -> clarity /
 * texture / sharpness / dehaze -> vignette -> grain.
 * Layers sit on the upright photo, so turning and cropping take them along, and every pixel edit
 * after them works on the photo and its layers together.
 * Adjustments, grading and the filter act on each pixel on its own, so they give the same result
 * before or after turning and cropping. Effects look at neighbouring pixels or at the position
 * inside the finished frame, so they are always calculated for the cropped, turned picture.
 *
 * The [overlay] (snow, rain, hearts and the like) is laid over the finished picture right before the [design], so
 * it is never graded either and is placed relative to the picture the person sees.
 *
 * The [design] (text, stickers, shapes, drawing, frame, border, watermark) is drawn last, over the finished,
 * turned and cropped picture, so its colours are never graded and its place is relative to the picture the
 * person sees. Turning or cropping after adding design elements leaves them where they are on the new picture.
 *
 * Later stages add the AI tools and so on here.
 */
data class EditState(
    val orientation: Orientation = Orientation.Identity,
    val crop: CropRect = CropRect.Full,
    val adjustments: Adjustments = Adjustments.None,
    val grading: ColorGrading = ColorGrading.None,
    val effects: Effects = Effects.None,
    val filter: FilterSelection? = null,
    val retouch: Retouch = Retouch.None,
    val layers: Layers = Layers.None,
    val design: Design = Design.None,
    val overlay: Overlay = Overlay.None,
) {
    val isOriginal: Boolean
        get() = orientation.isIdentity && crop.isFull && hasNoPixelEdits && design.isNone && overlay.isNone

    /**
     * Nothing here changes a pixel of the edited photo: no retouching, layers, adjustments, grading, effects or
     * filter (turning and cropping aside). The [design] is not counted: it is drawn over the finished picture,
     * after all of these (see [hasNoDesign]).
     */
    val hasNoPixelEdits: Boolean
        get() = adjustments.isNone && grading.isNone && effects.isNone && filter == null && retouch.isNone && layers.isNone

    val hasNoDesign: Boolean get() = design.isNone

    /** The [overlay] is drawn over the finished picture just before the design, so it is no pixel edit either. */
    val hasNoOverlay: Boolean get() = overlay.isNone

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
