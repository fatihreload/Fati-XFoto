package com.fatih.photoeditor.domain.model

/** Crop shapes offered by the crop tool. */
enum class AspectRatio(val widthUnits: Int, val heightUnits: Int) {
    FREE(0, 0),
    ORIGINAL(0, 0),
    SQUARE(1, 1),
    PORTRAIT_4_5(4, 5),
    PORTRAIT_3_4(3, 4),
    LANDSCAPE_4_3(4, 3),
    PORTRAIT_2_3(2, 3),
    LANDSCAPE_3_2(3, 2),
    PORTRAIT_9_16(9, 16),
    LANDSCAPE_16_9(16, 9);

    /**
     * Width / height expressed in crop fractions for an image of the given pixel size,
     * or null when the shape is unconstrained.
     */
    fun fractionRatio(imageWidth: Int, imageHeight: Int): Float? = when (this) {
        FREE -> null
        ORIGINAL -> 1f
        else -> (widthUnits.toFloat() / heightUnits) / (imageWidth.toFloat() / imageHeight)
    }
}
