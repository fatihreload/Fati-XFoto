package com.fatih.photoeditor.domain.geometry

/** 2D affine transform: x' = scaleX*x + skewX*y + transX, y' = skewY*x + scaleY*y + transY. */
data class Affine(
    val scaleX: Float,
    val skewX: Float,
    val transX: Float,
    val skewY: Float,
    val scaleY: Float,
    val transY: Float,
) {
    fun mapX(x: Float, y: Float): Float = scaleX * x + skewX * y + transX
    fun mapY(x: Float, y: Float): Float = skewY * x + scaleY * y + transY

    /** Row-major 3x3 values, the layout expected by android.graphics.Matrix.setValues. */
    fun toMatrixValues(): FloatArray =
        floatArrayOf(scaleX, skewX, transX, skewY, scaleY, transY, 0f, 0f, 1f)
}

/** Integer pixel rectangle; right and bottom are exclusive. */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}
