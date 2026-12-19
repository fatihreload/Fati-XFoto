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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.design.DesignDefaults
import com.fatih.photoeditor.domain.design.DesignHit
import com.fatih.photoeditor.domain.design.DesignScene
import com.fatih.photoeditor.domain.design.OverlayScene
import com.fatih.photoeditor.domain.model.Overlay
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.geometry.DisplayRect
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.geometry.Viewport
import com.fatih.photoeditor.domain.geometry.ViewportMath
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.StrokeElement
import com.fatih.photoeditor.engine.AndroidTextMeasurer
import com.fatih.photoeditor.engine.DesignDrawer
import com.fatih.photoeditor.engine.toMatrix
import com.fatih.photoeditor.ui.theme.AppColors
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/** What a drag that starts on the picture does while the Desain tab is in "pick" mode. */
private enum class Grab { MOVE, HANDLE, VIEW }

/**
 * The finished picture (turned and cropped) with the design on it, for working on the design.
 *
 * In every section but *Gambar* a tap picks the element under the finger; a drag on the picked element
 * moves it, two fingers resize and turn it, and the round handle at its lower right corner resizes and turns
 * it from one finger. A drag that starts on empty space moves and zooms the view. In *Gambar* one finger
 * draws (or erases whole lines) and two fingers move and zoom the view. Everything is reported as
 * [EditAction]s, so a drag is one undo step.
 */
@Composable
fun DesignCanvas(
    bitmap: Bitmap,
    logicalWidth: Int,
    logicalHeight: Int,
    version: Int,
    state: EditState,
    design: Design,
    selection: DesignSelection,
    onAction: (EditAction) -> Unit,
    modifier: Modifier = Modifier,
    overlay: Overlay = Overlay.None,
) {
    val plan = remember(logicalWidth, logicalHeight, state.orientation, state.crop) {
        RenderGeometry.plan(logicalWidth, logicalHeight, EditState(state.orientation, state.crop))
    }
    val matrix = remember(plan, bitmap, version) {
        plan.toMatrix().apply {
            preScale(logicalWidth.toFloat() / bitmap.width, logicalHeight.toFloat() / bitmap.height)
        }
    }
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val drawer = remember { DesignDrawer() }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var viewport by remember(plan, viewSize) { mutableStateOf(Viewport()) }
    // The line being drawn, as fractions of the picture, and where the eraser is.
    var live by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val description = stringResource(R.string.design_canvas_description)
    val density = LocalDensity.current.density

    val contentWidth = plan.outputWidth.toFloat()
    val contentHeight = plan.outputHeight.toFloat()
    val width = plan.outputWidth
    val height = plan.outputHeight

    val ops = remember(design, width, height) { DesignScene.build(design, width, height, AndroidTextMeasurer) }
    val overlayOps = remember(overlay, width, height) {
        if (overlay.isNone) emptyList() else OverlayScene.build(overlay, width, height)
    }
    val chosen = selection.selectedId?.let { design.findPlaced(it) }

    val currentDesign by rememberUpdatedState(design)
    val currentSelection by rememberUpdatedState(selection)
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
                        first.consume()
                        val toContent = contentWidth / area.width
                        fun content(p: Offset) = Offset((p.x - area.left) * toContent, (p.y - area.top) * toContent)
                        fun fraction(p: Offset) = Offset(content(p).x / contentWidth, content(p).y / contentHeight)
                        val sel = currentSelection
                        val start = currentDesign
                        val short = minOf(contentWidth, contentHeight)

                        if (sel.drawing) {
                            // ---- drawing and erasing -------------------------------------------------
                            val erasing = sel.eraser
                            val points = ArrayList<Offset>()
                            points += fraction(first.position)
                            live = points.toList()
                            val reach = sel.eraserRadius
                            var working = start
                            var zooming = false
                            fun erase(from: Offset?, to: Offset) {
                                // The finger can jump far between two events: sample along the way.
                                val a = from ?: to
                                val steps = max(1, (hypot((to.x - a.x) * contentWidth, (to.y - a.y) * contentHeight) / (reach * short * 0.5f)).toInt())
                                val path = FloatArray((steps + 1) * 2)
                                for (i in 0..steps) {
                                    path[i * 2] = a.x + (to.x - a.x) * i / steps
                                    path[i * 2 + 1] = a.y + (to.y - a.y) * i / steps
                                }
                                val next = DesignHit.erased(working, path, reach, width, height)
                                if (next != working) {
                                    working = next
                                    currentOnAction(EditAction.DesignLive(next))
                                }
                            }
                            if (erasing) erase(null, points[0])
                            do {
                                val event = awaitPointerEvent()
                                val down = event.changes.filter { it.pressed }
                                if (down.size >= 2) {
                                    // Two fingers: what the first one had started was not a line.
                                    zooming = true
                                    points.clear()
                                    live = emptyList()
                                    val centroid = event.calculateCentroid()
                                    if (centroid != Offset.Unspecified) {
                                        val pan = event.calculatePan()
                                        viewport = transformed(viewport, centroid.x, centroid.y, pan.x, pan.y, event.calculateZoom())
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (!zooming && down.size == 1) {
                                    val point = fraction(down[0].position)
                                    val last = points.lastOrNull()
                                    if (last == null || hypot((point.x - last.x) * contentWidth, (point.y - last.y) * contentHeight) > MIN_STEP_PX) {
                                        if (points.size < MAX_LIVE_POINTS) points += point
                                        live = points.toList()
                                        if (erasing) erase(last, point)
                                    }
                                    down[0].consume()
                                }
                            } while (event.changes.any { it.pressed })

                            if (zooming || points.isEmpty()) {
                                live = emptyList()
                                if (working != start) currentOnAction(EditAction.DesignCommit)
                                return@awaitEachGesture
                            }
                            if (erasing) {
                                if (working != start) currentOnAction(EditAction.DesignCommit)
                            } else {
                                val stroke = DesignDefaults.stroke(
                                    sel.brush, sel.brushColor, sel.brushSize, sel.brushOpacity,
                                    FloatArray(points.size) { points[it].x }, FloatArray(points.size) { points[it].y },
                                    width, height,
                                )
                                if (stroke != null) {
                                    if (start.canAdd(stroke)) {
                                        currentOnAction(EditAction.SetDesign(start.added(stroke)))
                                        sel.message = null
                                    } else {
                                        sel.message = DesignMessage.TOO_MANY_STROKES
                                    }
                                }
                            }
                            live = emptyList()
                            return@awaitEachGesture
                        }

                        // ---- picking, moving, resizing -------------------------------------------------
                        val slop = HIT_SLOP_DP * density * toContent
                        val handleReach = HANDLE_REACH_DP * density * toContent
                        val startPoint = content(first.position)
                        var element = sel.selectedId?.let { start.findPlaced(it) }
                        var grab = Grab.VIEW
                        if (element != null) {
                            val box = DesignHit.boxOf(element, width, height, AndroidTextMeasurer)
                            val corners = box.corners()
                            grab = when {
                                hypot(startPoint.x - corners[4], startPoint.y - corners[5]) <= handleReach -> Grab.HANDLE
                                box.contains(startPoint.x, startPoint.y, slop) -> Grab.MOVE
                                else -> Grab.VIEW
                            }
                        }
                        if (grab == Grab.VIEW) {
                            val hit = DesignHit.hit(start, startPoint.x, startPoint.y, width, height, AndroidTextMeasurer, slop)
                            if (hit != null) {
                                sel.select(hit)
                                element = start.findPlaced(hit)
                                grab = Grab.MOVE
                            }
                        }

                        if (element == null || grab == Grab.VIEW) {
                            // A drag on empty space moves the view; a tap there lets go of the element.
                            var moved = false
                            val tapSlop = TAP_SLOP_DP * density
                            do {
                                val event = awaitPointerEvent()
                                val centroid = event.calculateCentroid()
                                if (centroid != Offset.Unspecified) {
                                    val pan = event.calculatePan()
                                    val zoom = event.calculateZoom()
                                    viewport = transformed(viewport, centroid.x, centroid.y, pan.x, pan.y, zoom)
                                }
                                if (event.changes.size > 1 || hypot(
                                        event.changes[0].position.x - first.position.x,
                                        event.changes[0].position.y - first.position.y,
                                    ) > tapSlop
                                ) {
                                    moved = true
                                }
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                            if (!moved) sel.select(null)
                            return@awaitEachGesture
                        }

                        val picked = element
                        val box = DesignHit.boxOf(picked, width, height, AndroidTextMeasurer)
                        val begin = picked.placement
                        var dx = 0f
                        var dy = 0f
                        var zoom = 1f
                        var turn = 0f
                        var changed = false
                        val centre = Offset(box.cx, box.cy)
                        val startDistance = hypot(startPoint.x - centre.x, startPoint.y - centre.y).coerceAtLeast(1f)
                        val startAngle = Math.toDegrees(atan2((startPoint.y - centre.y).toDouble(), (startPoint.x - centre.x).toDouble())).toFloat()
                        do {
                            val event = awaitPointerEvent()
                            if (grab == Grab.HANDLE) {
                                val now = content(event.changes[0].position)
                                val distance = hypot(now.x - centre.x, now.y - centre.y)
                                zoom = distance / startDistance
                                turn = Math.toDegrees(atan2((now.y - centre.y).toDouble(), (now.x - centre.x).toDouble())).toFloat() - startAngle
                            } else {
                                val pan = event.calculatePan()
                                dx += pan.x * toContent
                                dy += pan.y * toContent
                                zoom *= event.calculateZoom()
                                turn += event.calculateRotation()
                            }
                            var next = DesignHit.gesture(begin, dx, dy, zoom, turn, width, height)
                            next = next.copy(rotation = DesignHit.snappedRotation(next.rotation))
                            val updated = start.changed(picked.id) { it.withPlacement(next) }
                            if (updated != currentDesign) {
                                changed = true
                                currentOnAction(EditAction.DesignLive(updated))
                            }
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        if (changed) currentOnAction(EditAction.DesignCommit)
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
                if (overlayOps.isNotEmpty()) drawer.draw(native, overlayOps)
                drawer.draw(native, ops)
                if (live.size >= 1 && selection.drawing && !selection.eraser) {
                    val pending = StrokeElement(
                        "E0", selection.brush, selection.brushColor,
                        DesignDefaults.brushWidth(selection.brush, selection.brushSize),
                        selection.brushOpacity.coerceIn(StrokeElement.MIN_OPACITY, 100),
                        live.flatMap { listOf(it.x, it.y) },
                    )
                    drawer.draw(native, DesignScene.element(pending, width, height, AndroidTextMeasurer))
                }
                native.restoreToCount(checkpoint)
            }

            fun screen(x: Float, y: Float) = Offset(area.left + x * area.width / contentWidth, area.top + y * area.height / contentHeight)

            // The frame of the picked element, with the handle that resizes and turns it.
            if (chosen != null && !selection.drawing) {
                val corners = DesignHit.boxOf(chosen, width, height, AndroidTextMeasurer).corners()
                val points = List(4) { screen(corners[it * 2], corners[it * 2 + 1]) }
                for (i in 0 until 4) {
                    val a = points[i]
                    val b = points[(i + 1) % 4]
                    drawLine(Color.White, a, b, strokeWidth = 3f)
                    drawLine(AppColors.Lime, a, b, strokeWidth = 1.5f)
                }
                val handle = points[2]
                drawCircle(AppColors.Lime, radius = 9f * density, center = handle)
                drawCircle(Color.White, radius = 9f * density, center = handle, style = Stroke(width = 2f * density))
            }
            if (selection.drawing && selection.eraser && live.isNotEmpty()) {
                val at = screen(live.last().x * contentWidth, live.last().y * contentHeight)
                val radius = selection.eraserRadius * minOf(area.width, area.height)
                drawCircle(Color.White, radius = radius, center = at, style = Stroke(width = 2f))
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

private const val ZOOMED = 1.01f
private const val HIT_SLOP_DP = 14f
private const val HANDLE_REACH_DP = 26f
private const val TAP_SLOP_DP = 8f
private const val MIN_STEP_PX = 1.5f
private const val MAX_LIVE_POINTS = 4000
