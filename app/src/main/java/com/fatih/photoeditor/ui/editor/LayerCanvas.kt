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
import androidx.compose.foundation.gestures.calculateRotation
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
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.geometry.DisplayRect
import com.fatih.photoeditor.domain.geometry.NormalizedGeometry
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.geometry.Viewport
import com.fatih.photoeditor.domain.geometry.ViewportMath
import com.fatih.photoeditor.domain.layers.LayerGeometry
import com.fatih.photoeditor.domain.layers.PointSimplifier
import com.fatih.photoeditor.domain.layers.SelectionShapes
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskPoint
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.engine.toMatrix
import com.fatih.photoeditor.ui.theme.AppColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max

/** A finished brush stroke whose result is on its way to the screen; drawn so it does not vanish meanwhile. */
private class PendingMark(val points: List<Offset>, val radius: Float, val mode: MaskMode, val version: Int)

/**
 * The photo for working on layers: the whole picture, turned as the person set it but not cropped.
 *
 * What a finger does depends on the mode of the Layer tab. In *Atur* one finger moves the chosen layer and
 * two fingers resize and turn it. In the brush, eraser and selection modes one finger paints or outlines and
 * two fingers zoom and move the view (a second finger cancels what the first had just started). Positions are
 * reported as fractions of the picture.
 */
@Composable
fun LayerCanvas(
    bitmap: Bitmap,
    logicalWidth: Int,
    logicalHeight: Int,
    version: Int,
    orientation: Orientation,
    layers: Layers,
    selection: LayerSelection,
    controller: LayerController,
    onAction: (EditAction) -> Unit,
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
    var pending by remember { mutableStateOf<List<PendingMark>>(emptyList()) }
    val description = stringResource(R.string.layer_canvas_description)

    val contentWidth = plan.outputWidth.toFloat()
    val contentHeight = plan.outputHeight.toFloat()
    val longSide = max(contentWidth, contentHeight)
    val chosen = controller.selectedId?.let { layers.find(it) }

    // A selection made for one way of turning the photo, or for another layer, means nothing for the next.
    LaunchedEffect(orientation, controller.selectedId) { selection.clearPending() }
    LaunchedEffect(version, pending.size) {
        if (pending.isNotEmpty()) {
            pending = pending.filter { it.version == version }
            delay(PENDING_MILLIS)
            pending = emptyList()
        }
    }

    val currentVersion by rememberUpdatedState(version)
    val currentSelection by rememberUpdatedState(selection)
    val currentController by rememberUpdatedState(controller)
    val currentLayer by rememberUpdatedState(chosen)
    val currentOnAction by rememberUpdatedState(onAction)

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
                        val sel = currentSelection
                        val layer = currentLayer
                        first.consume()

                        if (layer != null && sel.mode == LayerMode.ARRANGE) {
                            // Move, resize and turn the layer; nothing is painted and the view stays put.
                            val start = layer.transform
                            var current = start
                            do {
                                val event = awaitPointerEvent()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                if (centroid != Offset.Unspecified) {
                                    val pan = event.calculatePan()
                                    val pivot = NormalizedGeometry.toUprightRaw(
                                        orientation,
                                        (centroid.x - area.left) / area.width,
                                        (centroid.y - area.top) / area.height,
                                    )
                                    val move = NormalizedGeometry.vectorToUpright(
                                        orientation, pan.x / area.width, pan.y / area.height,
                                    )
                                    val next = LayerGeometry.transformed(
                                        current, logicalWidth, logicalHeight,
                                        pivot.first, pivot.second, move.first, move.second,
                                        event.calculateZoom(),
                                        NormalizedGeometry.rotationToUpright(orientation, event.calculateRotation()),
                                    )
                                    if (next != current) {
                                        current = next
                                        currentOnAction(EditAction.LayerTransformLive(layer.id, next))
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                            if (current != start) currentOnAction(EditAction.LayerCommit)
                            return@awaitEachGesture
                        }

                        val tool = if (layer == null) null else sel.mode
                        val before = sel.outline
                        val stroke = ArrayList<Offset>()
                        val firstPoint = toPicture(first.position)
                        stroke += firstPoint
                        if (tool == LayerMode.BRUSH || tool == LayerMode.ERASER) live = stroke.toList()
                        var zooming = false
                        do {
                            val event = awaitPointerEvent()
                            val down = event.changes.filter { it.pressed }
                            if (down.size >= 2) {
                                // Two fingers: what the first one had started was not a stroke.
                                zooming = true
                                stroke.clear()
                                live = emptyList()
                                sel.outline = before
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
                                    when (tool) {
                                        LayerMode.BRUSH, LayerMode.ERASER -> live = stroke.toList()
                                        LayerMode.SELECT -> sel.outline = outlineWhileDragging(sel.shape, stroke)
                                        else -> Unit
                                    }
                                }
                                down[0].consume()
                            }
                        } while (event.changes.any { it.pressed })

                        if (zooming || stroke.isEmpty() || layer == null) {
                            live = emptyList()
                            return@awaitEachGesture
                        }
                        val points = stroke.toList()
                        when (tool) {
                            LayerMode.BRUSH, LayerMode.ERASER -> {
                                val maskMode = if (tool == LayerMode.BRUSH) MaskMode.REVEAL else MaskMode.HIDE
                                pending = pending + PendingMark(points, sel.brushRadius, maskMode, currentVersion)
                                live = emptyList()
                                currentController.onStroke(
                                    layer.id, maskMode, points.map { RetouchPoint(it.x, it.y) },
                                    sel.brushRadius, sel.hardness, sel.strength,
                                )
                            }
                            LayerMode.SELECT -> when (sel.shape) {
                                SelectShape.COLOR -> {
                                    val at = points.last()
                                    sel.outline = emptyList()
                                    sel.pickedAt = at
                                    sel.pickedColor = null
                                    currentController.onPickColor(layer.id, RetouchPoint(at.x, at.y)) { sel.pickedColor = it }
                                }
                                SelectShape.FREEHAND -> sel.outline = closeFreehand(points, contentWidth, contentHeight)
                                else -> {
                                    val shape = outlineWhileDragging(sel.shape, points)
                                    sel.outline = if (isBigEnough(shape)) shape else emptyList()
                                }
                            }
                            else -> Unit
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
            val brushRadius = selection.brushRadius * pixelsPerLongSide

            fun paintLine(points: List<Offset>, radiusPx: Float, color: Color) {
                if (points.size == 1) {
                    drawCircle(color, radius = radiusPx, center = screen(points[0]))
                } else {
                    for (i in 1 until points.size) {
                        drawLine(color, screen(points[i - 1]), screen(points[i]), strokeWidth = radiusPx * 2f, cap = StrokeCap.Round)
                    }
                }
            }
            for (done in pending) paintLine(done.points, done.radius * pixelsPerLongSide, washFor(done.mode))
            if (live.isNotEmpty()) {
                val mode = if (selection.mode == LayerMode.ERASER) MaskMode.HIDE else MaskMode.REVEAL
                paintLine(live, brushRadius, washFor(mode))
                drawCircle(Color.White, radius = brushRadius, center = screen(live.last()), style = Stroke(width = 1.5f))
            }

            fun outline(points: List<Offset>, closed: Boolean) {
                val last = if (closed) points.size else points.size - 1
                for (i in 0 until last) {
                    val a = screen(points[i])
                    val b = screen(points[(i + 1) % points.size])
                    drawLine(Color.White, a, b, strokeWidth = 3f)
                    drawLine(AppColors.Lime, a, b, strokeWidth = 1.5f)
                }
            }

            // The frame of the layer being moved, wherever it lies (also beyond the edge of the photo).
            if (chosen != null && selection.mode == LayerMode.ARRANGE) {
                outline(frameOf(chosen, logicalWidth, logicalHeight, orientation), closed = true)
            }
            if (selection.outline.size >= 2) outline(selection.outline, closed = true)
            selection.pickedAt?.let { at ->
                val c = screen(at)
                val fill = selection.pickedColor?.let { Color(it or OPAQUE) } ?: Color.Transparent
                drawCircle(fill, radius = 9f, center = c)
                drawCircle(Color.White, radius = 10f, center = c, style = Stroke(width = 3f))
                drawCircle(AppColors.Lime, radius = 10f, center = c, style = Stroke(width = 1.5f))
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

/** The tint of a stroke on its way to the screen: lime shows the layer, red hides it, as in the mask view. */
private fun washFor(mode: MaskMode): Color =
    if (mode == MaskMode.REVEAL) AppColors.Lime.copy(alpha = 0.33f) else Color(0xFFE63946).copy(alpha = 0.4f)

/** The outline of a rectangle or ellipse dragged from the first to the last of [points]; a loop for the freehand shape. */
private fun outlineWhileDragging(shape: SelectShape, points: List<Offset>): List<Offset> {
    val a = points.first()
    val b = points.last()
    return when (shape) {
        SelectShape.RECTANGLE -> SelectionShapes.rectangle(a.x, a.y, b.x, b.y).map { Offset(it.x, it.y) }
        SelectShape.ELLIPSE -> SelectionShapes.ellipse(a.x, a.y, b.x, b.y).map { Offset(it.x, it.y) }
        SelectShape.FREEHAND -> points
        SelectShape.COLOR -> emptyList()
    }
}

private fun isBigEnough(outline: List<Offset>): Boolean =
    SelectionShapes.isUsable(outline.map { MaskPoint(it.x, it.y) }, MIN_SELECTION)

/** A hand-drawn loop cut down to a few corners; empty when it encloses next to nothing. */
private fun closeFreehand(points: List<Offset>, width: Float, height: Float): List<Offset> {
    val simplified = PointSimplifier.simplify(
        points.map { MaskPoint(it.x, it.y) }, width, height,
        tolerance = 0.003f, maxPoints = MAX_FREEHAND_POINTS, closed = true,
    )
    val result = simplified.map { Offset(it.x, it.y) }
    return if (isBigEnough(result)) result else emptyList()
}

/** The four corners of [layer] as fractions of the picture as seen (they may lie beyond its edge). */
private fun frameOf(layer: Layer, photoWidth: Int, photoHeight: Int, orientation: Orientation): List<Offset> {
    val (srcWidth, srcHeight) = when (val source = layer.source) {
        is LayerSource.Image -> source.width to source.height
        LayerSource.BaseCopy -> photoWidth to photoHeight
    }
    val mapping = LayerGeometry.Mapping(layer.transform, photoWidth, photoHeight, srcWidth, srcHeight)
    return listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f).map { (u, v) ->
        val seen = NormalizedGeometry.toOrientedRaw(
            orientation,
            mapping.toPhotoX(u, v) / photoWidth,
            mapping.toPhotoY(u, v) / photoHeight,
        )
        Offset(seen.first, seen.second)
    }
}

private const val ZOOMED = 1.01f
private const val PENDING_MILLIS = 2500L
private const val MIN_SELECTION = 0.01f
private const val MAX_FREEHAND_POINTS = 100
private const val OPAQUE = 0xFF000000.toInt()
