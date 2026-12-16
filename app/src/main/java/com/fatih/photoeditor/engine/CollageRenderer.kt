package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import com.fatih.photoeditor.domain.collage.CellAdjust
import com.fatih.photoeditor.domain.collage.CollageLayout
import com.fatih.photoeditor.domain.collage.CollageMath
import kotlin.math.min

/**
 * Draws the pieces of a collage. The preview calls it with the canvas of the screen and the export with the
 * canvas of the finished bitmap, so both look the same: sizes are fractions of the collage's shorter side and
 * the part of each photo that shows comes from [CollageMath].
 *
 * A photo is painted with a bitmap shader into a rounded rectangle, which keeps the rounded corners smooth on
 * a software canvas too (a clip would leave them jagged). Not thread safe: use one per thread.
 */
class CollageDrawer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val from = RectF()
    private val to = RectF()

    /** Fills the whole collage with [color] (always opaque: the result is saved as a JPEG). */
    fun background(canvas: Canvas, color: Int) {
        canvas.drawColor(color or OPAQUE)
    }

    /** The cells in pixels for a collage of [width] x [height]; [gap] and the like are fractions of its shorter side. */
    fun cells(layout: CollageLayout, width: Int, height: Int, gap: Float): List<FloatArray> =
        CollageMath.cellRects(layout, width, height, gap * min(width, height))

    /** The corner radius in pixels for a cell that is [rect], from the [corner] fraction of the shorter side. */
    fun radius(rect: FloatArray, width: Int, height: Int, corner: Float): Float =
        (corner * min(width, height)).coerceAtMost(min(rect[2] - rect[0], rect[3] - rect[1]) / 2f).coerceAtLeast(0f)

    /** Paints the visible part of [bitmap] (as chosen by [adjust]) so that it fills [rect]. */
    fun cell(canvas: Canvas, rect: FloatArray, radius: Float, bitmap: Bitmap, adjust: CellAdjust) {
        val cellWidth = rect[2] - rect[0]
        val cellHeight = rect[3] - rect[1]
        if (cellWidth <= 0f || cellHeight <= 0f) return
        val source = CollageMath.sourceRect(bitmap.width, bitmap.height, cellWidth, cellHeight, adjust)
        from.set(source[0], source[1], source[2], source[3])
        to.set(rect[0], rect[1], rect[2], rect[3])
        matrix.setRectToRect(from, to, Matrix.ScaleToFit.FILL)
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        canvas.drawRoundRect(to, radius, radius, paint)
        paint.shader = null
    }

    private companion object {
        const val OPAQUE = 0xFF shl 24
    }
}
