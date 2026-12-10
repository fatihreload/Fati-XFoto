package com.fatih.photoeditor.domain.geometry

import kotlin.math.max
import kotlin.math.min

/** Zoom and pan of the preview. [zoom] 1 means "fit to screen". */
data class Viewport(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f)

data class DisplayRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

object ViewportMath {

    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 8f
    const val DOUBLE_TAP_ZOOM = 2.5f

    /** Where the content is drawn inside a view of the given size. */
    fun displayRect(
        viewport: Viewport,
        contentWidth: Float,
        contentHeight: Float,
        viewWidth: Float,
        viewHeight: Float,
    ): DisplayRect {
        if (contentWidth <= 0f || contentHeight <= 0f || viewWidth <= 0f || viewHeight <= 0f) {
            return DisplayRect(0f, 0f, 0f, 0f)
        }
        val fit = min(viewWidth / contentWidth, viewHeight / contentHeight)
        val width = contentWidth * fit * viewport.zoom
        val height = contentHeight * fit * viewport.zoom
        return DisplayRect(
            left = viewWidth / 2f + viewport.panX - width / 2f,
            top = viewHeight / 2f + viewport.panY - height / 2f,
            width = width,
            height = height,
        )
    }

    /** Applies a pinch/drag gesture, keeping the point under the fingers in place. */
    fun transform(
        viewport: Viewport,
        centroidX: Float,
        centroidY: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        zoomChange: Float,
        contentWidth: Float,
        contentHeight: Float,
        viewWidth: Float,
        viewHeight: Float,
    ): Viewport {
        val zoom = (viewport.zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val applied = zoom / viewport.zoom
        val centerX = viewWidth / 2f + viewport.panX
        val centerY = viewHeight / 2f + viewport.panY
        val newCenterX = centroidX + (centerX - centroidX) * applied + panDeltaX
        val newCenterY = centroidY + (centerY - centroidY) * applied + panDeltaY
        val moved = Viewport(zoom, newCenterX - viewWidth / 2f, newCenterY - viewHeight / 2f)
        return clamp(moved, contentWidth, contentHeight, viewWidth, viewHeight)
    }

    /** Stops the picture from being dragged away from the view. */
    fun clamp(
        viewport: Viewport,
        contentWidth: Float,
        contentHeight: Float,
        viewWidth: Float,
        viewHeight: Float,
    ): Viewport {
        val rect = displayRect(viewport, contentWidth, contentHeight, viewWidth, viewHeight)
        val maxX = max(0f, (rect.width - viewWidth) / 2f)
        val maxY = max(0f, (rect.height - viewHeight) / 2f)
        return viewport.copy(
            panX = clampAxis(viewport.panX, maxX),
            panY = clampAxis(viewport.panY, maxY),
        )
    }

    /** Returns a plain 0 (never -0) when there is no room to pan, so equality holds. */
    private fun clampAxis(pan: Float, limit: Float): Float =
        if (limit == 0f) 0f else pan.coerceIn(-limit, limit)
}
