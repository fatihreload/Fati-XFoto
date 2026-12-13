package com.fatih.photoeditor.ui.editor

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.geometry.DisplayRect
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.geometry.Viewport
import com.fatih.photoeditor.domain.geometry.ViewportMath
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import com.fatih.photoeditor.engine.toMatrix
import com.fatih.photoeditor.ui.theme.AppColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max

/** A finished stroke whose result is on its way to the screen; drawn so it does not vanish meanwhile. */
private class PendingStroke(val points: List<Offset>, val radius: Float, val version: Int)

/**
 * The photo for retouching: the whole picture, turned as the person set it but not cropped. One
 * finger paints; two fingers pinch to zoom and drag to move (a second finger cancels the stroke
 * that was just started). Positions are reported as fractions of the picture.
 */
@Composable
fun RetouchCanvas(
    bitmap: Bitmap,
    logicalWidth: Int,
    logicalHeight: Int,
    version: Int,
    orientation: Orientation,
    selection: RetouchSelection,
    onStroke: (RetouchTool, List<RetouchPoint>, Float, Int, RetouchPoint?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val plan = remember(logicalWidth, logicalHeight, orientation) {
        RenderGeometry.plan(logicalWidth, logicalHeight, EditState(orientation))
    }
    val matrix = remember(plan, bitmap, version) {
        plan.toMatrix().apply {
            preScale(logicalWidth.toFloat() / bitmap.width, logicalHeight.toFloat() / bitmap.height)
        }
    }
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var viewport by remember(plan, viewSize) { mutableStateOf(Viewport()) }
    // The stroke being drawn, and finished ones waiting for the picture to be redrawn (picture fractions).
    var live by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var pending by remember { mutableStateOf<List<PendingStroke>>(emptyList()) }
    val description = stringResource(R.string.retouch_canvas_description)

    val contentWidth = plan.outputWidth.toFloat()
    val contentHeight = plan.outputHeight.toFloat()
    val longSide = max(contentWidth, contentHeight)

    // A source chosen for one way of turning the photo means nothing for another.
    LaunchedEffect(orientation) { selection.clearSource() }
    // The finished stroke is in the picture as soon as it has been redrawn; never keep it forever.
    LaunchedEffect(version, pending.size) {
        if (pending.isNotEmpty()) {
            pending = pending.filter { it.version == version }
            delay(PENDING_MILLIS)
            pending = emptyList()
        }
    }

    val currentVersion by rememberUpdatedState(version)
    val currentSelection by rememberUpdatedState(selection)
    val currentOnStroke by rememberUpdatedState(onStroke)

    fun transformed(from: Viewport, x: Float, y: Float, panX: Float, panY: Float, zoom: Float): Viewport =
        ViewportMath.transform(
            from, x, y, panX, panY, zoom,
            contentWidth, contentHeight,
            viewSize.width.toFloat(), viewSize.height.toFloat(),
        )

    fun target(): DisplayRect = ViewportMath.displayRect(
        viewport, contentWidth, contentHeight, viewSize.width.toFloat(), viewSize.height.toFloat(),
    )

    Box(modifier = modifier.clipToBounds()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewSize = it }
                .pointerInput(plan, viewSize) {
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        val area = target()
                        if (area.width <= 0f || area.height <= 0f) return@awaitEachGesture
                        fun toPicture(p: Offset) = Offset(
                            ((p.x - area.left) / area.width).coerceIn(0f, 1f),
                            ((p.y - area.top) / area.height).coerceIn(0f, 1f),
                        )
                        val stroke = ArrayList<Offset>()
                        stroke += toPicture(first.position)
                        live = stroke.toList()
                        var zooming = false
                        first.consume()
                        do {
                            val event = awaitPointerEvent()
                            val down = event.changes.filter { it.pressed }
                            if (down.size >= 2) {
                                // Two fingers: the stroke so far was not a stroke.
                                zooming = true
                                stroke.clear()
                                live = emptyList()
                                val centroid = event.calculateCentroid()
                                val pan = event.calculatePan()
                                val zoom = event.calculateZoom()
                                if (centroid != Offset.Unspecified) {
                                    viewport = transformed(viewport, centroid.x, centroid.y, pan.x, pan.y, zoom)
                                }
                                event.changes.forEach { it.consume() }
                            } else if (!zooming && down.size == 1) {
                                val point = toPicture(down[0].position)
                                if (stroke.isEmpty() || hypot(point.x - stroke.last().x, point.y - stroke.last().y) > 0.0005f) {
                                    stroke += point
                                    live = stroke.toList()
                                }
                                down[0].consume()
                            }
                        } while (event.changes.any { it.pressed })

                        if (!zooming && stroke.isNotEmpty()) {
                            val points = stroke.toList()
                            val sel = currentSelection
                            val pointsOut = points.map { RetouchPoint(it.x, it.y) }
                            when {
                                sel.choosingSource -> {
                                    // A tap picks where to copy from; nothing is painted.
                                    sel.sourceAnchor = points.first()
                                    sel.sourceOffset = null
                                    sel.choosingSource = false
                                    sel.missingSourceTried = false
                                    live = emptyList()
                                }
                                sel.tool == RetouchTool.FACE -> live = emptyList()
                                sel.tool == RetouchTool.CLONE || sel.tool == RetouchTool.HEAL -> {
                                    val start = points.first()
                                    val offset = sel.sourceOffset
                                        ?: sel.sourceAnchor?.let { Offset(it.x - start.x, it.y - start.y) }
                                    if (offset == null) {
                                        sel.missingSourceTried = true
                                        live = emptyList()
                                    } else {
                                        sel.sourceOffset = offset
                                        sel.sourceAnchor = null
                                        pending = pending + PendingStroke(points, sel.radius, currentVersion)
                                        live = emptyList()
                                        currentOnStroke(
                                            sel.tool, pointsOut, sel.radius, sel.strength,
                                            RetouchPoint(start.x + offset.x, start.y + offset.y),
                                        )
                                    }
                                }
                                else -> {
                                    pending = pending + PendingStroke(points, sel.radius, currentVersion)
                                    live = emptyList()
                                    currentOnStroke(sel.tool, pointsOut, sel.radius, sel.strength, null)
                                }
                            }
                        } else {
                            live = emptyList()
                        }
                    }
                }
                .semantics { contentDescription = description },
        ) {
            val area = target()
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val checkpoint = native.save()
                native.translate(area.left, area.top)
                native.scale(area.width / contentWidth, area.height / contentHeight)
                native.clipRect(0f, 0f, contentWidth, contentHeight)
                native.drawBitmap(bitmap, matrix, paint)
                native.restoreToCount(checkpoint)
            }

            fun screen(p: Offset) = Offset(area.left + p.x * area.width, area.top + p.y * area.height)
            val pixelsPerLongSide = max(area.width, area.height) * (longSide / max(contentWidth, contentHeight))
            val brushRadius = selection.radius * pixelsPerLongSide
            val wash = AppColors.Lime.copy(alpha = 0.33f)

            fun paintLine(points: List<Offset>, radiusPx: Float, color: Color) {
                if (points.size == 1) {
                    drawCircle(color, radius = radiusPx, center = screen(points[0]))
                } else {
                    for (i in 1 until points.size) {
                        drawLine(color, screen(points[i - 1]), screen(points[i]), strokeWidth = radiusPx * 2f, cap = StrokeCap.Round)
                    }
                }
            }
            for (done in pending) paintLine(done.points, done.radius * pixelsPerLongSide, wash)
            if (live.isNotEmpty() && selection.tool != RetouchTool.FACE && !selection.choosingSource) {
                paintLine(live, brushRadius, wash)
                drawCircle(
                    Color.White, radius = brushRadius, center = screen(live.last()),
                    style = Stroke(width = 1.5f),
                )
            }

            // Where a copy comes from: a cross at the source, following the brush while painting.
            val source = sourceMarker(selection, live)
            if (source != null) {
                val c = screen(source)
                val arm = 14f
                drawLine(Color.White, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), strokeWidth = 3f)
                drawLine(Color.White, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), strokeWidth = 3f)
                drawLine(AppColors.Lime, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), strokeWidth = 1.5f)
                drawLine(AppColors.Lime, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), strokeWidth = 1.5f)
            }
        }
        if (viewport.zoom > ZOOMED) {
            Text(
                text = stringResource(R.string.editor_zoom, String.format(Locale.US, "%.1f", viewport.zoom)),
                style = MaterialTheme.typography.labelMedium,
                color = AppColors.TextPrimary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(AppColors.Panel.copy(alpha = 0.88f))
                    .clickable { viewport = Viewport() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** Where to draw the source cross, or null: the picked point, or the source of the stroke being painted. */
private fun sourceMarker(selection: RetouchSelection, live: List<Offset>): Offset? {
    if (selection.tool != RetouchTool.CLONE && selection.tool != RetouchTool.HEAL) return null
    val anchor = selection.sourceAnchor
    val offset = selection.sourceOffset
    val last = live.lastOrNull()
    return when {
        offset != null && last != null -> Offset(last.x + offset.x, last.y + offset.y)
        anchor != null && last != null -> Offset(last.x + (anchor.x - live.first().x), last.y + (anchor.y - live.first().y))
        anchor != null -> anchor
        else -> null
    }
}

private const val ZOOMED = 1.01f
private const val PENDING_MILLIS = 2500L
