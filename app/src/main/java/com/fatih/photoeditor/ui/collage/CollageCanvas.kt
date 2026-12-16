package com.fatih.photoeditor.ui.collage

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.collage.CollageMath
import com.fatih.photoeditor.engine.CollageDrawer
import com.fatih.photoeditor.ui.theme.AppColors
import kotlin.math.hypot

/**
 * The collage as it will be saved, scaled to fit. A tap on a cell picks it (or, while swapping, trades places with
 * the picked one); a drag inside a cell slides its photo and two fingers zoom it.
 *
 * Everything is drawn in a fixed "logical" collage of [LOGICAL_EDGE] pixels on the long side and scaled to the
 * screen, so the gap, the corners and the part of each photo that shows are in the same proportion as in the
 * saved picture.
 */
@Composable
fun CollageCanvas(
    state: CollageUiState,
    onTapCell: (Int) -> Unit,
    onClearSelection: () -> Unit,
    onPan: (cell: Int, cellWidth: Float, cellHeight: Float, dx: Float, dy: Float) -> Unit,
    onZoom: (cell: Int, factor: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (logicalWidth, logicalHeight) = remember(state.aspect) { CollageMath.canvasSize(state.aspect, LOGICAL_EDGE) }
    val drawer = remember { CollageDrawer() }
    val layout = state.layout
    val rects = remember(layout.id, logicalWidth, logicalHeight, state.gap) {
        drawer.cells(layout, logicalWidth, logicalHeight, state.gap)
    }
    val currentRects by rememberUpdatedState(rects)
    val currentTap by rememberUpdatedState(onTapCell)
    val currentClear by rememberUpdatedState(onClearSelection)
    val currentPan by rememberUpdatedState(onPan)
    val currentZoom by rememberUpdatedState(onZoom)
    val density = LocalDensity.current.density
    val description = stringResource(R.string.collage_canvas_description, state.photos.size)

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val ratio = state.aspect.ratio
        val width = if (maxWidth / maxHeight > ratio) maxHeight * ratio else maxWidth
        val height = width / ratio
        Canvas(
            modifier = Modifier
                .size(width, height)
                .pointerInput(logicalWidth, logicalHeight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val toLogical = logicalWidth / size.width.toFloat()
                        val cells = currentRects
                        val at = Offset(down.position.x * toLogical, down.position.y * toLogical)
                        val cell = cells.indexOfFirst { at.x >= it[0] && at.x <= it[2] && at.y >= it[1] && at.y <= it[3] }
                        var moved = false
                        do {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            val travelled = event.changes.firstOrNull()?.position?.let {
                                hypot(it.x - down.position.x, it.y - down.position.y)
                            } ?: 0f
                            if (!moved && (fingers >= 2 || travelled > viewConfiguration.touchSlop)) moved = true
                            if (moved && cell >= 0) {
                                val rect = cells[cell]
                                val pan = event.calculatePan()
                                val zoom = event.calculateZoom()
                                if (pan != Offset.Zero) {
                                    currentPan(cell, rect[2] - rect[0], rect[3] - rect[1], pan.x * toLogical, pan.y * toLogical)
                                }
                                if (zoom != 1f) currentZoom(cell, zoom)
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (!moved) {
                            if (cell >= 0) currentTap(cell) else currentClear()
                        }
                    }
                }
                .semantics { contentDescription = description },
        ) {
            val scale = size.width / logicalWidth
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val saved = native.save()
                native.scale(scale, scale)
                drawer.background(native, state.background)
                for ((cell, rect) in rects.withIndex()) {
                    val photo = state.order.getOrNull(cell) ?: continue
                    val bitmap: Bitmap = state.photos.getOrNull(photo)?.preview ?: continue
                    drawer.cell(native, rect, drawer.radius(rect, logicalWidth, logicalHeight, state.corner), bitmap, state.adjusts[photo])
                }
                native.restoreToCount(saved)
            }
            // While swapping, every other cell is tinted: those are the places to tap.
            if (state.swapping) {
                for ((cell, rect) in rects.withIndex()) {
                    if (cell == state.selected) continue
                    drawRect(
                        color = AppColors.Lime.copy(alpha = 0.22f),
                        topLeft = Offset(rect[0] * scale, rect[1] * scale),
                        size = Size((rect[2] - rect[0]) * scale, (rect[3] - rect[1]) * scale),
                    )
                }
            }
            val picked = state.selected
            if (picked != null && picked in rects.indices) {
                val rect = rects[picked]
                drawRect(
                    color = AppColors.Lime,
                    topLeft = Offset(rect[0] * scale, rect[1] * scale),
                    size = Size((rect[2] - rect[0]) * scale, (rect[3] - rect[1]) * scale),
                    style = Stroke(width = 3f * density),
                )
            }
        }
    }
}

private const val LOGICAL_EDGE = 1000
