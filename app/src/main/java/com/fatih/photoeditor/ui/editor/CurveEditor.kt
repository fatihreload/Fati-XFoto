package com.fatih.photoeditor.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.domain.adjust.CurveMath
import com.fatih.photoeditor.domain.model.Curve
import com.fatih.photoeditor.ui.theme.AppColors
import kotlin.math.roundToInt

private const val SEGMENTS = 64

/**
 * Editor for one tone curve, drawn as a square: input runs left to right, output bottom to
 * top. Touching the line makes a point there and moves it; touching a point moves it;
 * double-tapping an inner point removes it. [onChange] receives every intermediate curve
 * and [onFinish] is called when the finger lifts. A touch away from the line and the points
 * does nothing, so a drag that starts there still scrolls the page.
 */
@Composable
fun CurveEditor(
    curve: Curve,
    color: Color,
    description: String,
    onChange: (Curve) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentCurve by rememberUpdatedState(curve)
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnFinish by rememberUpdatedState(onFinish)
    var box by remember { mutableStateOf(IntSize.Zero) }
    val table = remember(curve) { CurveMath.table(curve) }

    fun permilleX(position: Offset): Int =
        (position.x / box.width * Curve.FULL).roundToInt().coerceIn(0, Curve.FULL)

    fun permilleY(position: Offset): Int =
        ((1f - position.y / box.height) * Curve.FULL).roundToInt().coerceIn(0, Curve.FULL)

    Canvas(
        modifier = modifier
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (box.width <= 0 || box.height <= 0) return@awaitEachGesture
                    val grab = CurveMath.grab(currentCurve, permilleX(down.position), permilleY(down.position))
                        // Not on the line or a point: leave the touch alone so the page can scroll.
                        ?: return@awaitEachGesture
                    // Only a real drag takes the touch over; a plain tap changes nothing.
                    val moved = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        ?: return@awaitEachGesture
                    // The curve being dragged lives here, not in the composition: the next
                    // touch event can arrive before the screen has been redrawn.
                    var working = grab.curve
                    working = working.move(grab.index, permilleX(moved.position), permilleY(moved.position))
                    currentOnChange(working)
                    drag(moved.id) { change ->
                        change.consume()
                        working = working.move(grab.index, permilleX(change.position), permilleY(change.position))
                        currentOnChange(working)
                    }
                    // Lifted or cancelled: either way the draft has to be settled.
                    currentOnFinish()
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { position ->
                    if (box.width > 0 && box.height > 0) {
                        val now = currentCurve
                        val hit = now.nearest(permilleX(position), permilleY(position), CurveMath.POINT_RADIUS)
                        val removed = if (hit >= 0) now.remove(hit) else now
                        if (removed !== now) {
                            currentOnChange(removed)
                            currentOnFinish()
                        }
                    }
                })
            }
            .semantics { contentDescription = description },
    ) {
        val w = size.width
        val h = size.height
        drawRect(color = AppColors.PanelRaised, size = Size(w, h))
        for (i in 1..3) {
            val fraction = i / 4f
            drawLine(AppColors.Outline, Offset(w * fraction, 0f), Offset(w * fraction, h), strokeWidth = 1.dp.toPx())
            drawLine(AppColors.Outline, Offset(0f, h * fraction), Offset(w, h * fraction), strokeWidth = 1.dp.toPx())
        }
        // The straight line is "no change".
        drawLine(AppColors.TextSecondary.copy(alpha = 0.35f), Offset(0f, h), Offset(w, 0f), strokeWidth = 1.dp.toPx())

        var previous = Offset(0f, h * (1f - table[0] / 255f))
        for (i in 1..SEGMENTS) {
            val level = i * 255 / SEGMENTS
            val next = Offset(w * level / 255f, h * (1f - table[level] / 255f))
            drawLine(color, previous, next, strokeWidth = 3.dp.toPx())
            previous = next
        }
        for (point in curve.points) {
            val at = Offset(w * point.x / Curve.FULL, h * (1f - point.y / Curve.FULL))
            drawCircle(color = AppColors.Panel, radius = 7.dp.toPx(), center = at)
            drawCircle(color = color, radius = 7.dp.toPx(), center = at, style = Stroke(width = 2.dp.toPx()))
        }
    }
}
