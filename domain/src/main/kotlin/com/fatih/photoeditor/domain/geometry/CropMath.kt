package com.fatih.photoeditor.domain.geometry

import com.fatih.photoeditor.domain.model.CropRect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The part of the crop frame being dragged. */
enum class CropHandle(val horizontal: Int, val vertical: Int) {
    TOP_LEFT(-1, -1),
    TOP(0, -1),
    TOP_RIGHT(1, -1),
    RIGHT(1, 0),
    BOTTOM_RIGHT(1, 1),
    BOTTOM(0, 1),
    BOTTOM_LEFT(-1, 1),
    LEFT(-1, 0),
    MOVE(0, 0),
}

/** Pure crop-frame interaction maths. All values are fractions of the image. */
object CropMath {

    const val MIN_SIZE = 0.05f

    /** The largest centred rectangle with the given fraction ratio (width / height). */
    fun largestCentered(ratio: Float): CropRect {
        val width = if (ratio >= 1f) 1f else ratio
        val height = if (ratio >= 1f) 1f / ratio else 1f
        val left = (1f - width) / 2f
        val top = (1f - height) / 2f
        return CropRect(left, top, left + width, top + height)
    }

    /** Applies a drag of ([dx], [dy]) to [start]. A non-null [ratio] locks the shape. */
    fun drag(start: CropRect, handle: CropHandle, dx: Float, dy: Float, ratio: Float?): CropRect =
        when {
            handle == CropHandle.MOVE -> move(start, dx, dy)
            ratio == null -> dragFree(start, handle, dx, dy)
            handle.horizontal != 0 && handle.vertical != 0 ->
                dragCornerLocked(start, handle, dx, dy, ratio)
            else -> dragEdgeLocked(start, handle, dx, dy, ratio)
        }

    /**
     * Which handle sits under the point. [reachX]/[reachY] are the touch radius as
     * fractions of the displayed image. Returns null when the touch misses the frame.
     */
    fun hitTest(rect: CropRect, x: Float, y: Float, reachX: Float, reachY: Float): CropHandle? {
        val corners = listOf(
            Triple(CropHandle.TOP_LEFT, rect.left, rect.top),
            Triple(CropHandle.TOP_RIGHT, rect.right, rect.top),
            Triple(CropHandle.BOTTOM_RIGHT, rect.right, rect.bottom),
            Triple(CropHandle.BOTTOM_LEFT, rect.left, rect.bottom),
        )
        corners
            .map { (handle, cx, cy) ->
                handle to max(abs(x - cx) / reachX, abs(y - cy) / reachY)
            }
            .filter { it.second <= 1f }
            .minByOrNull { it.second }
            ?.let { return it.first }

        val withinX = x in rect.left..rect.right
        val withinY = y in rect.top..rect.bottom
        return when {
            withinX && abs(y - rect.top) <= reachY -> CropHandle.TOP
            withinX && abs(y - rect.bottom) <= reachY -> CropHandle.BOTTOM
            withinY && abs(x - rect.left) <= reachX -> CropHandle.LEFT
            withinY && abs(x - rect.right) <= reachX -> CropHandle.RIGHT
            withinX && withinY -> CropHandle.MOVE
            else -> null
        }
    }

    private fun move(start: CropRect, dx: Float, dy: Float): CropRect {
        val mx = dx.coerceIn(min(-start.left, 0f), max(1f - start.right, 0f))
        val my = dy.coerceIn(min(-start.top, 0f), max(1f - start.bottom, 0f))
        return CropRect(start.left + mx, start.top + my, start.right + mx, start.bottom + my)
    }

    private fun dragFree(start: CropRect, handle: CropHandle, dx: Float, dy: Float): CropRect {
        var (left, top, right, bottom) = start
        if (handle.horizontal < 0) left = (left + dx).coerceIn(0f, max(right - MIN_SIZE, 0f))
        if (handle.horizontal > 0) right = (right + dx).coerceIn(min(left + MIN_SIZE, 1f), 1f)
        if (handle.vertical < 0) top = (top + dy).coerceIn(0f, max(bottom - MIN_SIZE, 0f))
        if (handle.vertical > 0) bottom = (bottom + dy).coerceIn(min(top + MIN_SIZE, 1f), 1f)
        return CropRect(left, top, right, bottom)
    }

    private fun dragCornerLocked(
        start: CropRect,
        handle: CropHandle,
        dx: Float,
        dy: Float,
        ratio: Float,
    ): CropRect {
        // The opposite corner stays put.
        val anchorX = if (handle.horizontal > 0) start.left else start.right
        val anchorY = if (handle.vertical > 0) start.top else start.bottom
        val growX = handle.horizontal * dx
        val growY = handle.vertical * dy
        // Follow whichever axis the finger moved most.
        val wanted = if (abs(growX) >= abs(growY) * ratio) {
            start.width + growX
        } else {
            (start.height + growY) * ratio
        }
        val roomX = if (handle.horizontal > 0) 1f - anchorX else anchorX
        val roomY = if (handle.vertical > 0) 1f - anchorY else anchorY
        val width = clampWidth(wanted, min(roomX, roomY * ratio), ratio)
        val height = width / ratio
        val left = if (handle.horizontal > 0) anchorX else anchorX - width
        val top = if (handle.vertical > 0) anchorY else anchorY - height
        return safeRect(left, top, width, height)
    }

    private fun dragEdgeLocked(
        start: CropRect,
        handle: CropHandle,
        dx: Float,
        dy: Float,
        ratio: Float,
    ): CropRect {
        return if (handle.horizontal != 0) {
            val anchorX = if (handle.horizontal > 0) start.left else start.right
            val centerY = (start.top + start.bottom) / 2f
            val roomX = if (handle.horizontal > 0) 1f - anchorX else anchorX
            val roomY = 2f * min(centerY, 1f - centerY)
            val width = clampWidth(
                start.width + handle.horizontal * dx,
                min(roomX, roomY * ratio),
                ratio,
            )
            val height = width / ratio
            val left = if (handle.horizontal > 0) anchorX else anchorX - width
            safeRect(left, centerY - height / 2f, width, height)
        } else {
            val anchorY = if (handle.vertical > 0) start.top else start.bottom
            val centerX = (start.left + start.right) / 2f
            val roomY = if (handle.vertical > 0) 1f - anchorY else anchorY
            val roomX = 2f * min(centerX, 1f - centerX)
            val width = clampWidth(
                (start.height + handle.vertical * dy) * ratio,
                min(roomX, roomY * ratio),
                ratio,
            )
            val height = width / ratio
            val top = if (handle.vertical > 0) anchorY else anchorY - height
            safeRect(centerX - width / 2f, top, width, height)
        }
    }

    private fun clampWidth(wanted: Float, maxWidth: Float, ratio: Float): Float {
        val minWidth = max(MIN_SIZE, MIN_SIZE * ratio)
        return wanted.coerceIn(min(minWidth, maxWidth), maxWidth)
    }

    /** Removes floating point drift that could push an edge just outside the image. */
    private fun safeRect(left: Float, top: Float, width: Float, height: Float): CropRect =
        CropRect(
            left.coerceIn(0f, 1f),
            top.coerceIn(0f, 1f),
            (left + width).coerceIn(0f, 1f),
            (top + height).coerceIn(0f, 1f),
        )
}
