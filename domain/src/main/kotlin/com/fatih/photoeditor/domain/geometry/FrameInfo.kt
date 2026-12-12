package com.fatih.photoeditor.domain.geometry

import kotlin.math.max

/**
 * Where a bitmap sits inside the finished picture, for effects that depend on position (vignette,
 * grain) or on the size of the picture (the radius of sharpening).
 *
 * The preview bitmap is the whole upright photo and is turned and cropped only when drawn, while
 * the exported bitmap already is the finished picture. Both describe themselves here, so the same
 * effect code gives the same result for either.
 *
 * @property affine maps a pixel of the bitmap to a pixel of the finished picture
 * @property region the pixels of the bitmap that end up in the finished picture
 */
class FrameInfo(
    val affine: Affine,
    val frameWidth: Int,
    val frameHeight: Int,
    val region: PixelRect,
) {
    /** The longer side of the finished picture, in the pixels of this bitmap's resolution. */
    val longSide: Int = max(frameWidth, frameHeight)

    companion object {
        /** A bitmap that already is the finished picture. */
        fun identity(width: Int, height: Int): FrameInfo =
            FrameInfo(Affine(1f, 0f, 0f, 0f, 1f, 0f), width, height, PixelRect(0, 0, width, height))

        fun of(plan: RenderPlan): FrameInfo =
            FrameInfo(plan.transform, plan.outputWidth, plan.outputHeight, plan.sourceRect)
    }
}
