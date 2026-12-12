package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.lut.Lut3D
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.ColorGrading

/**
 * Everything that changes pixel colours, in render order: the Stage 2 adjustments first,
 * then the Stage 3 colour grading. The preview and the export both run exactly this.
 *
 * [lut] is the table [ColorGrading.lut] points to, already loaded; null when none is
 * selected or the file is missing (then the LUT step is skipped).
 */
class PixelPipeline(
    adjustments: Adjustments = Adjustments.None,
    grading: ColorGrading = ColorGrading.None,
    lut: Lut3D? = null,
    /** Runs on the result of this one: the chosen filter sits on top of the person's own edits. */
    private val next: PixelPipeline? = null,
) {
    private val adjust = AdjustmentPipeline(adjustments)
    private val grade = ColorGradePipeline(grading, lut)

    val isIdentity: Boolean get() = adjust.isIdentity && grade.isIdentity && (next?.isIdentity ?: true)

    /** Processes [count] pixels from [offset], in place. Safe to call from several threads. */
    fun process(pixels: IntArray, offset: Int = 0, count: Int = pixels.size - offset) {
        adjust.process(pixels, offset, count)
        grade.process(pixels, offset, count)
        next?.process(pixels, offset, count)
    }
}
