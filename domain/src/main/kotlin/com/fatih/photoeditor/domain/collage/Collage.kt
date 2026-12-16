package com.fatih.photoeditor.domain.collage

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A cell as fractions of the whole collage: left, top, right, bottom. */
data class CellRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** How the cells divide the collage. The cells together cover it exactly. */
class CollageLayout(val id: String, val cells: List<CellRect>) {
    val count: Int get() = cells.size
}

object CollageLayouts {
    const val MIN_PHOTOS = 2
    const val MAX_PHOTOS = 9

    /** Rows from top to bottom, each cut into [counts] equal cells. */
    private fun rows(id: String, vararg counts: Int, heights: FloatArray? = null): CollageLayout {
        val total = heights?.sum() ?: counts.size.toFloat()
        var top = 0f
        val cells = ArrayList<CellRect>()
        for ((row, n) in counts.withIndex()) {
            val h = (heights?.get(row) ?: 1f) / total
            for (i in 0 until n) cells += CellRect(i / n.toFloat(), top, (i + 1) / n.toFloat(), top + h)
            top += h
        }
        return CollageLayout(id, cells.map { it.snapped() })
    }

    /** Columns from left to right, each cut into [counts] equal cells. */
    private fun columns(id: String, vararg counts: Int, widths: FloatArray? = null): CollageLayout {
        val total = widths?.sum() ?: counts.size.toFloat()
        var left = 0f
        val cells = ArrayList<CellRect>()
        for ((col, n) in counts.withIndex()) {
            val w = (widths?.get(col) ?: 1f) / total
            for (i in 0 until n) cells += CellRect(left, i / n.toFloat(), left + w, (i + 1) / n.toFloat())
            left += w
        }
        return CollageLayout(id, cells.map { it.snapped() })
    }

    /** Float noise from adding up widths would leave hair-line gaps; the last edge is exactly 1. */
    private fun CellRect.snapped(): CellRect {
        fun s(v: Float) = if (kotlin.math.abs(v - 1f) < 0.0001f) 1f else if (kotlin.math.abs(v) < 0.0001f) 0f else v
        return CellRect(s(left), s(top), s(right), s(bottom))
    }

    private val all: List<CollageLayout> = listOf(
        // 2
        columns("2-side", 1, 1),
        rows("2-stack", 1, 1),
        columns("2-wide-left", 1, 1, widths = floatArrayOf(0.62f, 0.38f)),
        rows("2-wide-top", 1, 1, heights = floatArrayOf(0.62f, 0.38f)),
        // 3
        columns("3-side", 1, 1, 1),
        rows("3-stack", 1, 1, 1),
        columns("3-big-left", 1, 2, widths = floatArrayOf(0.6f, 0.4f)),
        rows("3-big-top", 1, 2, heights = floatArrayOf(0.6f, 0.4f)),
        // 4
        rows("4-grid", 2, 2),
        rows("4-big-top", 1, 3, heights = floatArrayOf(0.58f, 0.42f)),
        columns("4-big-left", 1, 3, widths = floatArrayOf(0.58f, 0.42f)),
        columns("4-side", 1, 1, 1, 1),
        // 5
        rows("5-3-2", 3, 2),
        rows("5-2-3", 2, 3),
        columns("5-big-left", 1, 4, widths = floatArrayOf(0.5f, 0.5f)).let { big ->
            // The right half is a 2 x 2 grid, not four tall strips.
            val half = listOf(CellRect(0f, 0f, 0.5f, 1f)) + (0 until 4).map { i ->
                val x = 0.5f + (i % 2) * 0.25f
                val y = (i / 2) * 0.5f
                CellRect(x, y, x + 0.25f, y + 0.5f)
            }
            CollageLayout(big.id, half)
        },
        // 6
        rows("6-3x2", 3, 3),
        rows("6-2x3", 2, 2, 2),
        rows("6-pyramid", 1, 2, 3),
        // 7
        rows("7-3-4", 3, 4),
        rows("7-4-3", 4, 3),
        rows("7-2-3-2", 2, 3, 2),
        // 8
        rows("8-4x2", 4, 4),
        rows("8-2x4", 2, 2, 2, 2),
        rows("8-3-2-3", 3, 2, 3),
        // 9
        rows("9-3x3", 3, 3, 3),
        rows("9-4-5", 4, 5),
        rows("9-2-3-4", 2, 3, 4),
    )

    fun forCount(count: Int): List<CollageLayout> = all.filter { it.count == count }

    fun find(id: String): CollageLayout? = all.firstOrNull { it.id == id }
}

/** The shape of the finished picture. [ratio] is width divided by height. */
enum class CollageAspect(val id: String, val ratio: Float) {
    SQUARE("1:1", 1f),
    PORTRAIT("4:5", 4f / 5f),
    TALL("9:16", 9f / 16f),
    LANDSCAPE("4:3", 4f / 3f),
    WIDE("16:9", 16f / 9f);

    companion object {
        fun fromId(id: String): CollageAspect? = entries.firstOrNull { it.id == id }
    }
}

/** How big the finished collage is: the length of its longer side in pixels. */
enum class CollageQuality(val longEdge: Int) { SMALL(1200), MEDIUM(2000), LARGE(3000) }

/**
 * Where a photo sits inside its cell: it fills the cell (nothing is left empty), [zoom] makes it bigger, and
 * [panX]/[panY] (-1..1) slide the visible part about over the free space that is left.
 */
data class CellAdjust(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f) {
    val isValid: Boolean
        get() = zoom.isFinite() && panX.isFinite() && panY.isFinite() && zoom in MIN_ZOOM..MAX_ZOOM &&
            panX in -1f..1f && panY in -1f..1f

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 4f
    }
}

object CollageMath {
    const val MAX_GAP = 0.05f
    const val MAX_CORNER = 0.08f

    /** The size of a collage whose longer side is [longEdge] pixels. */
    fun canvasSize(aspect: CollageAspect, longEdge: Int): Pair<Int, Int> =
        if (aspect.ratio >= 1f) {
            longEdge to max(1, (longEdge / aspect.ratio).roundToInt())
        } else {
            max(1, (longEdge * aspect.ratio).roundToInt()) to longEdge
        }

    /**
     * The cells in pixels (left, top, right, bottom). A gap of [gap] pixels runs round the edge and between
     * the cells: a side on the edge of the collage is pulled in by [gap], a side shared with another cell by
     * half of it.
     */
    fun cellRects(layout: CollageLayout, width: Int, height: Int, gap: Float): List<FloatArray> =
        layout.cells.map { c ->
            fun pull(edge: Float) = if (edge <= 0.0001f || edge >= 0.9999f) gap else gap / 2f
            floatArrayOf(
                c.left * width + pull(c.left),
                c.top * height + pull(c.top),
                c.right * width - pull(c.right),
                c.bottom * height - pull(c.bottom),
            )
        }

    /**
     * The part of the photo (left, top, right, bottom in its own pixels) that fills a cell of
     * [cellWidth] x [cellHeight] with the given [adjust].
     */
    fun sourceRect(photoWidth: Int, photoHeight: Int, cellWidth: Float, cellHeight: Float, adjust: CellAdjust): FloatArray {
        val scale = max(cellWidth / photoWidth, cellHeight / photoHeight) * adjust.zoom.coerceIn(CellAdjust.MIN_ZOOM, CellAdjust.MAX_ZOOM)
        val visibleWidth = min(photoWidth.toFloat(), cellWidth / scale)
        val visibleHeight = min(photoHeight.toFloat(), cellHeight / scale)
        val freeX = photoWidth - visibleWidth
        val freeY = photoHeight - visibleHeight
        val left = (freeX / 2f + adjust.panX.coerceIn(-1f, 1f) * freeX / 2f).coerceIn(0f, freeX)
        val top = (freeY / 2f + adjust.panY.coerceIn(-1f, 1f) * freeY / 2f).coerceIn(0f, freeY)
        return floatArrayOf(left, top, left + visibleWidth, top + visibleHeight)
    }

    /**
     * An adjustment after a finger moved ([dx], [dy]) cell pixels: the photo follows the finger, so the visible
     * part moves the other way. Cannot move past the photo's edges.
     */
    fun panned(adjust: CellAdjust, photoWidth: Int, photoHeight: Int, cellWidth: Float, cellHeight: Float, dx: Float, dy: Float): CellAdjust {
        val scale = max(cellWidth / photoWidth, cellHeight / photoHeight) * adjust.zoom
        val freeX = photoWidth - min(photoWidth.toFloat(), cellWidth / scale)
        val freeY = photoHeight - min(photoHeight.toFloat(), cellHeight / scale)
        val panX = if (freeX <= 0.5f) 0f else (adjust.panX - (dx / scale) / (freeX / 2f)).coerceIn(-1f, 1f)
        val panY = if (freeY <= 0.5f) 0f else (adjust.panY - (dy / scale) / (freeY / 2f)).coerceIn(-1f, 1f)
        return adjust.copy(panX = panX, panY = panY)
    }

    fun zoomed(adjust: CellAdjust, factor: Float): CellAdjust =
        if (!factor.isFinite() || factor <= 0f) adjust else adjust.copy(zoom = (adjust.zoom * factor).coerceIn(CellAdjust.MIN_ZOOM, CellAdjust.MAX_ZOOM))

    /** The photo numbers in the cells after the photos in cells [a] and [b] swap places. */
    fun swapped(order: List<Int>, a: Int, b: Int): List<Int> {
        if (a !in order.indices || b !in order.indices || a == b) return order
        return order.toMutableList().apply { val t = this[a]; this[a] = this[b]; this[b] = t }
    }

    /**
     * How much a photo may be reduced while decoding (a power of two) and still have at least [needed] pixels
     * along its longer side, so a small cell never decodes a huge photo in full.
     */
    fun sampleSize(photoLongSide: Int, needed: Int): Int {
        var sample = 1
        while (photoLongSide / (sample * 2) >= needed) sample *= 2
        return sample
    }
}
