package com.fatih.photoeditor.domain.model

import kotlin.math.abs

/**
 * A crop region in fractions (0..1) of the picture as currently oriented.
 * Fractions keep the crop independent of resolution: the same value drives the
 * small on-screen preview and the full-resolution export.
 */
data class CropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    val isFull: Boolean
        get() = abs(left) < EPSILON && abs(top) < EPSILON &&
            abs(right - 1f) < EPSILON && abs(bottom - 1f) < EPSILON

    val isValid: Boolean
        get() = left >= -EPSILON && top >= -EPSILON &&
            right <= 1f + EPSILON && bottom <= 1f + EPSILON &&
            width > 0f && height > 0f

    /** The same picture content after the picture is reoriented by [orientation]. */
    fun transformedBy(orientation: Orientation): CropRect {
        var rect = this
        if (orientation.mirrored) {
            rect = CropRect(1f - rect.right, rect.top, 1f - rect.left, rect.bottom)
        }
        repeat(orientation.quarterTurns) {
            rect = CropRect(1f - rect.bottom, rect.left, 1f - rect.top, rect.right)
        }
        return rect
    }

    companion object {
        private const val EPSILON = 1e-4f
        val Full = CropRect(0f, 0f, 1f, 1f)
    }
}
