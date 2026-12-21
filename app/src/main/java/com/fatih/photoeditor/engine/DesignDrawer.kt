package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.fatih.photoeditor.domain.design.DesignScene
import com.fatih.photoeditor.domain.design.DrawOp
import com.fatih.photoeditor.domain.design.LineCap
import com.fatih.photoeditor.domain.design.LineJoin
import com.fatih.photoeditor.domain.design.PathData
import com.fatih.photoeditor.domain.design.PathOp
import com.fatih.photoeditor.domain.design.TextMeasurer
import com.fatih.photoeditor.domain.design.TextOp
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.FontFamily
import com.fatih.photoeditor.domain.design.OverlayScene
import com.fatih.photoeditor.domain.model.Overlay
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** The typefaces of the phone: asked for by family name, so nothing is bundled and a missing one falls back to the default. */
internal object Typefaces {
    private val cache = ConcurrentHashMap<Triple<FontFamily, Boolean, Boolean>, Typeface>()

    fun of(font: FontFamily, bold: Boolean, italic: Boolean): Typeface =
        cache.getOrPut(Triple(font, bold, italic)) {
            val style = when {
                bold && italic -> Typeface.BOLD_ITALIC
                bold -> Typeface.BOLD
                italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            Typeface.create(font.systemName, style) ?: Typeface.defaultFromStyle(style)
        }
}

/** Measures text with the same typefaces [DesignDrawer] draws with. */
object AndroidTextMeasurer : TextMeasurer {
    private const val REFERENCE_SIZE = 100f
    private val paint = ThreadLocal.withInitial { Paint(Paint.ANTI_ALIAS_FLAG) }

    private fun paintFor(font: FontFamily, bold: Boolean, italic: Boolean, size: Float): Paint =
        paint.get()!!.also {
            it.typeface = Typefaces.of(font, bold, italic)
            it.textSize = size
        }

    override fun width(text: String, font: FontFamily, bold: Boolean, italic: Boolean, size: Float): Float =
        paintFor(font, bold, italic, size).measureText(text)

    override fun ascent(font: FontFamily, bold: Boolean, italic: Boolean): Float =
        -paintFor(font, bold, italic, REFERENCE_SIZE).fontMetrics.ascent / REFERENCE_SIZE

    override fun descent(font: FontFamily, bold: Boolean, italic: Boolean): Float =
        paintFor(font, bold, italic, REFERENCE_SIZE).fontMetrics.descent / REFERENCE_SIZE
}

/**
 * Plays the draw operations of [DesignScene] on an Android canvas. The preview calls it with the canvas
 * of the screen and the export with the canvas of the finished bitmap; both get the same operations.
 * Not thread safe: use one per thread.
 */
class DesignDrawer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val matrix = Matrix()

    // An overlay draws hundreds of operations that share a few shapes; each shape is converted only once.
    // Shapes are compared by identity and forgotten when the scene that used them is.
    private val androidPaths = WeakHashMap<PathData, Path>()

    fun draw(canvas: Canvas, ops: List<DrawOp>) {
        for (op in ops) {
            val saved = canvas.save()
            matrix.setValues(op.transform.toMatrixValues())
            canvas.concat(matrix)
            when (op) {
                is PathOp -> drawPath(canvas, op)
                is TextOp -> drawText(canvas, op)
            }
            canvas.restoreToCount(saved)
        }
    }

    private fun setColor(color: Int, opacity: Float) {
        paint.color = color or OPAQUE
        paint.alpha = (opacity.coerceIn(0f, 1f) * 255f).roundToInt()
    }

    private fun drawPath(canvas: Canvas, op: PathOp) {
        val path = androidPaths.getOrPut(op.path) { op.path.toAndroid() }
        val fill = op.fill
        if (fill != null) {
            paint.style = Paint.Style.FILL
            setColor(fill, op.opacity)
            canvas.drawPath(path, paint)
        }
        val stroke = op.stroke
        if (stroke != null && op.strokeWidth > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = op.strokeWidth
            paint.strokeCap = when (op.cap) {
                LineCap.ROUND -> Paint.Cap.ROUND
                LineCap.BUTT -> Paint.Cap.BUTT
                LineCap.SQUARE -> Paint.Cap.SQUARE
            }
            paint.strokeJoin = when (op.join) {
                LineJoin.ROUND -> Paint.Join.ROUND
                LineJoin.MITER -> Paint.Join.MITER
                LineJoin.BEVEL -> Paint.Join.BEVEL
            }
            paint.strokeMiter = MITER_LIMIT
            setColor(stroke, op.opacity)
            canvas.drawPath(path, paint)
        }
    }

    private fun drawText(canvas: Canvas, op: TextOp) {
        paint.typeface = Typefaces.of(op.font, op.bold, op.italic)
        paint.textSize = op.size
        // The paint is shared, so these are set for every piece of text, not only when they are on.
        paint.letterSpacing = op.letterSpacing
        paint.isUnderlineText = op.underline
        paint.isStrikeThruText = op.strikethrough
        val stroke = op.stroke
        if (stroke != null && op.strokeWidth > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = op.strokeWidth
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            setColor(stroke, op.opacity)
            canvas.drawText(op.text, op.x, op.y, paint)
        }
        val fill = op.fill
        if (fill != null) {
            paint.style = Paint.Style.FILL
            setColor(fill, op.opacity)
            canvas.drawText(op.text, op.x, op.y, paint)
        }
    }

    private fun PathData.toAndroid(): Path {
        val path = Path()
        path.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        var c = 0
        for (verb in verbs) {
            when (verb) {
                PathData.MOVE -> { path.moveTo(coords[c], coords[c + 1]); c += 2 }
                PathData.LINE -> { path.lineTo(coords[c], coords[c + 1]); c += 2 }
                PathData.QUAD -> { path.quadTo(coords[c], coords[c + 1], coords[c + 2], coords[c + 3]); c += 4 }
                PathData.CUBIC -> {
                    path.cubicTo(coords[c], coords[c + 1], coords[c + 2], coords[c + 3], coords[c + 4], coords[c + 5])
                    c += 6
                }
                PathData.CLOSE -> path.close()
            }
        }
        return path
    }

    private companion object {
        const val OPAQUE = 0xFF shl 24
        const val MITER_LIMIT = 8f
    }
}

/** Draws the overlay (snow, rain and so on) into a finished picture at its full size, before the design. */
object OverlayExporter {

    /** [target] must be mutable. Nothing is drawn for no overlay. */
    fun apply(target: Bitmap, overlay: Overlay) {
        if (overlay.isNone) return
        val ops = OverlayScene.build(overlay, target.width, target.height)
        DesignDrawer().draw(Canvas(target), ops)
    }
}

/** Draws the design into a finished picture at its full size (the export, and the collage preview of it). */
object DesignExporter {

    /** [target] must be mutable. Nothing is drawn for an empty design. */
    fun apply(target: Bitmap, design: Design) {
        if (design.isNone) return
        val ops = DesignScene.build(design, target.width, target.height, AndroidTextMeasurer)
        DesignDrawer().draw(Canvas(target), ops)
    }
}
