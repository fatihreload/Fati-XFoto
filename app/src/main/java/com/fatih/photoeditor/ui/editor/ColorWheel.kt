package com.fatih.photoeditor.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.domain.geometry.ColorWheelMath
import com.fatih.photoeditor.domain.model.Wheel
import kotlin.math.min

private val HueRing = listOf(
    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
    Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
)
private val Neutral = Color(0xFFBDBDBD)
private val NeutralClear = Color(0x00BDBDBD)
private val MarkerLight = Color(0xFFFFFFFF)
private val MarkerDark = Color(0xFF000000)

/**
 * A colour wheel: the direction from the centre is the hue, the distance is the saturation.
 * Dragging calls [onChange] with every new value and [onFinish] when the finger lifts; a tap
 * picks a colour and finishes at once.
 */
@Composable
fun ColorWheel(
    wheel: Wheel,
    description: String,
    onChange: (Wheel) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentWheel by rememberUpdatedState(wheel)
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnFinish by rememberUpdatedState(onFinish)
    var box by remember { mutableStateOf(IntSize.Zero) }

    fun pick(position: Offset) {
        val radius = min(box.width, box.height) / 2f
        if (radius <= 0f) return
        val picked = ColorWheelMath.fromOffset(
            position.x - box.width / 2f,
            position.y - box.height / 2f,
            radius,
        )
        val now = currentWheel
        if (picked.hue != now.hue || picked.saturation != now.saturation) {
            currentOnChange(now.copy(hue = picked.hue, saturation = picked.saturation))
        }
    }

    Canvas(
        modifier = modifier
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { pick(it) },
                    onDragEnd = { currentOnFinish() },
                    onDragCancel = { currentOnFinish() },
                ) { change, _ ->
                    change.consume()
                    pick(change.position)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    pick(it)
                    currentOnFinish()
                })
            }
            .semantics { contentDescription = description },
    ) {
        val radius = min(size.width, size.height) / 2f - 2.dp.toPx()
        val centre = Offset(size.width / 2f, size.height / 2f)
        drawCircle(brush = Brush.sweepGradient(HueRing, centre), radius = radius, center = centre)
        // Fades the colours to grey in the middle: no saturation, no tint.
        drawCircle(
            brush = Brush.radialGradient(listOf(Neutral, NeutralClear), centre, radius),
            radius = radius,
            center = centre,
        )
        val marker = ColorWheelMath.toOffset(wheel.hue, wheel.saturation, radius)
        val at = Offset(centre.x + marker.dx, centre.y + marker.dy)
        drawCircle(color = MarkerDark, radius = 10.dp.toPx(), center = at, style = Stroke(width = 4.dp.toPx()))
        drawCircle(color = MarkerLight, radius = 10.dp.toPx(), center = at, style = Stroke(width = 2.dp.toPx()))
    }
}
