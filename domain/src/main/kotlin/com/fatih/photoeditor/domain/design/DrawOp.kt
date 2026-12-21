package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.geometry.Affine
import com.fatih.photoeditor.domain.model.FontFamily
import kotlin.math.cos
import kotlin.math.sin

enum class LineCap { ROUND, BUTT, SQUARE }
enum class LineJoin { ROUND, MITER, BEVEL }

/**
 * One thing to draw. The design is first turned into a list of these (by [DesignScene]) and a backend
 * then plays the list: Android's canvas in the app, plain Java 2D in the visual checks. Keeping all the
 * decisions (layout, shadows, frame geometry) in the list builder is what makes the preview and the
 * export draw the same picture.
 *
 * Every operation is in picture pixels after its [transform] has been applied; [opacity] (0..1) covers
 * the whole operation.
 */
sealed interface DrawOp {
    val transform: Affine
    val opacity: Float
}

/**
 * A path, filled and/or stroked (the fill first, then the stroke centred on the outline). Colours are
 * 0xFFRRGGBB.
 */
data class PathOp(
    override val transform: Affine,
    override val opacity: Float,
    val path: PathData,
    val fill: Int?,
    val stroke: Int? = null,
    val strokeWidth: Float = 0f,
    val cap: LineCap = LineCap.ROUND,
    val join: LineJoin = LineJoin.ROUND,
) : DrawOp

/**
 * One line of text whose baseline starts at [x], [y] (in the space of [transform]). When both [stroke]
 * and [fill] are given, the stroke is drawn first and the fill over it, so only the outer half of the
 * stroke shows: an outline outside the letters.
 */
data class TextOp(
    override val transform: Affine,
    override val opacity: Float,
    val text: String,
    val x: Float,
    val y: Float,
    val font: FontFamily,
    val bold: Boolean,
    val italic: Boolean,
    val size: Float,
    val fill: Int?,
    val stroke: Int? = null,
    val strokeWidth: Float = 0f,
    /** Extra space after every letter, in font sizes. */
    val letterSpacing: Float = 0f,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
) : DrawOp

/**
 * What the graphics system says about text. The domain cannot ask Android, so the app (and the tests)
 * supply this. Ascent and descent are per 1 unit of font size and positive.
 */
interface TextMeasurer {
    fun width(text: String, font: FontFamily, bold: Boolean, italic: Boolean, size: Float): Float
    fun ascent(font: FontFamily, bold: Boolean, italic: Boolean): Float
    fun descent(font: FontFamily, bold: Boolean, italic: Boolean): Float
}

/** Small helpers for the transforms of draw operations. */
object Transforms {
    val Identity = Affine(1f, 0f, 0f, 0f, 1f, 0f)

    /** Rotates by [degrees] about the origin, then moves the origin to ([tx], [ty]). */
    fun placed(tx: Float, ty: Float, degrees: Float): Affine {
        val r = Math.toRadians(degrees.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return Affine(c, -s, tx, s, c, ty)
    }

    /** Maps a point of the picture back into the space of [t]; null when [t] cannot be undone. */
    fun inverse(t: Affine): Affine? {
        val det = t.scaleX * t.scaleY - t.skewX * t.skewY
        if (det == 0f || !det.isFinite()) return null
        val a = t.scaleY / det
        val b = -t.skewX / det
        val c = -t.skewY / det
        val d = t.scaleX / det
        return Affine(a, b, -(a * t.transX + b * t.transY), c, d, -(c * t.transX + d * t.transY))
    }
}
