package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.geometry.RenderPlan
import com.fatih.photoeditor.domain.model.EditState

fun RenderPlan.toMatrix(): Matrix = Matrix().also { it.setValues(transform.toMatrixValues()) }

/** Bakes an [EditState] into pixels. */
object GeometryRenderer {

    /**
     * Returns a new bitmap; [source] is left untouched. Right-angle turns with
     * whole-pixel offsets copy every pixel exactly.
     *
     * @param background fill used behind transparent pixels, or null to keep alpha
     */
    fun render(source: Bitmap, state: EditState, background: Int? = null): Bitmap {
        val plan = RenderGeometry.plan(source.width, source.height, state)
        val output = Bitmap.createBitmap(plan.outputWidth, plan.outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        if (background != null) canvas.drawColor(background)
        canvas.drawBitmap(source, plan.toMatrix(), null)
        output.setHasAlpha(background == null && source.hasAlpha())
        return output
    }
}
