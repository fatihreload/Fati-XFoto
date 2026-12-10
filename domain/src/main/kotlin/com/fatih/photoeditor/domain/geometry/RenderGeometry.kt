package com.fatih.photoeditor.domain.geometry

import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation
import kotlin.math.roundToInt

/**
 * How to turn a source bitmap into the edited result.
 *
 * @property sourceRect the part of the source that ends up in the output
 * @property transform maps source pixel coordinates to output pixel coordinates
 */
data class RenderPlan(
    val outputWidth: Int,
    val outputHeight: Int,
    val sourceRect: PixelRect,
    val transform: Affine,
)

/** The single source of truth for geometry, shared by the preview and the exporter. */
object RenderGeometry {

    fun plan(sourceWidth: Int, sourceHeight: Int, state: EditState): RenderPlan {
        require(sourceWidth > 0 && sourceHeight > 0) { "Source must not be empty" }
        val orientation = state.orientation
        val orientedWidth = if (orientation.swapsAxes) sourceHeight else sourceWidth
        val orientedHeight = if (orientation.swapsAxes) sourceWidth else sourceHeight

        // Round the size first so aspect-locked crops keep their exact proportions.
        val outputWidth = (state.crop.width * orientedWidth).roundToInt().coerceIn(1, orientedWidth)
        val outputHeight =
            (state.crop.height * orientedHeight).roundToInt().coerceIn(1, orientedHeight)
        val left = (state.crop.left * orientedWidth).roundToInt()
            .coerceIn(0, orientedWidth - outputWidth)
        val top = (state.crop.top * orientedHeight).roundToInt()
            .coerceIn(0, orientedHeight - outputHeight)

        val oriented = orientationTransform(sourceWidth, sourceHeight, orientation)
        val transform = oriented.copy(
            transX = oriented.transX - left,
            transY = oriented.transY - top,
        )
        return RenderPlan(
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            sourceRect = sourceRect(
                sourceWidth,
                sourceHeight,
                orientation,
                PixelRect(left, top, left + outputWidth, top + outputHeight),
            ),
            transform = transform,
        )
    }

    private fun orientationTransform(width: Int, height: Int, orientation: Orientation): Affine {
        val w = width.toFloat()
        val h = height.toFloat()
        val sx = if (orientation.mirrored) -1f else 1f
        val tx = if (orientation.mirrored) w else 0f
        return when (orientation.quarterTurns) {
            0 -> Affine(sx, 0f, tx, 0f, 1f, 0f)
            1 -> Affine(0f, -1f, h, sx, 0f, tx)
            2 -> Affine(-sx, 0f, w - tx, 0f, -1f, h)
            else -> Affine(0f, 1f, 0f, -sx, 0f, w - tx)
        }
    }

    /** Inverse-maps a rectangle in oriented pixels back onto the source. */
    private fun sourceRect(
        width: Int,
        height: Int,
        orientation: Orientation,
        rect: PixelRect,
    ): PixelRect {
        val unrotated = when (orientation.quarterTurns) {
            0 -> rect
            1 -> PixelRect(rect.top, height - rect.right, rect.bottom, height - rect.left)
            2 -> PixelRect(
                width - rect.right,
                height - rect.bottom,
                width - rect.left,
                height - rect.top,
            )
            else -> PixelRect(width - rect.bottom, rect.left, width - rect.top, rect.right)
        }
        return if (orientation.mirrored) {
            PixelRect(width - unrotated.right, unrotated.top, width - unrotated.left, unrotated.bottom)
        } else {
            unrotated
        }
    }
}
