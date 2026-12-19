package com.fatih.photoeditor.ui.editor

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import com.fatih.photoeditor.domain.design.DesignScene
import com.fatih.photoeditor.domain.design.OverlayScene
import com.fatih.photoeditor.domain.model.Overlay
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.geometry.Viewport
import com.fatih.photoeditor.domain.geometry.ViewportMath
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.engine.AndroidTextMeasurer
import com.fatih.photoeditor.engine.DesignDrawer
import com.fatih.photoeditor.engine.toMatrix
import com.fatih.photoeditor.ui.theme.AppColors
import java.util.Locale

/**
 * Zoomable preview. The edit is applied with a drawing matrix, so rotating,
 * flipping and cropping allocate no new bitmaps at all.
 *
 * [bitmap] is the picture to draw (adjusted, and possibly reduced while a slider is
 * dragged). The layout always uses [logicalWidth] x [logicalHeight], the size of the
 * decoded preview, so zoom and pan survive the switch between the two qualities.
 * [version] changes whenever [bitmap]'s pixels were redrawn.
 *
 * The [design] (text, stickers, frame and so on) is drawn over the finished picture as an overlay, so
 * changing it never redraws the bitmap.
 */
@Composable
fun PhotoCanvas(
    bitmap: Bitmap,
    logicalWidth: Int,
    logicalHeight: Int,
    version: Int,
    state: EditState,
    modifier: Modifier = Modifier,
    design: Design = Design.None,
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
    val ops = remember(design, plan.outputWidth, plan.outputHeight) {
        if (design.isNone) emptyList() else DesignScene.build(design, plan.outputWidth, plan.outputHeight, AndroidTextMeasurer)
    }
    val overlayOps = remember(overlay, plan.outputWidth, plan.outputHeight) {
        if (overlay.isNone) emptyList() else OverlayScene.build(overlay, plan.outputWidth, plan.outputHeight)
    }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    // A changed picture or a rotated screen starts again from "fit".
    var viewport by remember(plan, viewSize) { mutableStateOf(Viewport()) }
    val description = stringResource(R.string.editor_preview_description)

    val contentWidth = plan.outputWidth.toFloat()
    val contentHeight = plan.outputHeight.toFloat()

    fun gesture(
        from: Viewport,
        x: Float,
        y: Float,
        panX: Float,
        panY: Float,
        zoom: Float,
    ): Viewport = ViewportMath.transform(
        from, x, y, panX, panY, zoom,
        contentWidth, contentHeight,
        viewSize.width.toFloat(), viewSize.height.toFloat(),
    )

    Box(modifier = modifier.clipToBounds()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewSize = it }
                .pointerInput(plan, viewSize) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        viewport = gesture(viewport, centroid.x, centroid.y, pan.x, pan.y, zoom)
                    }
                }
                .pointerInput(plan, viewSize) {
                    detectTapGestures(
                        onDoubleTap = { tap ->
                            viewport = if (viewport.zoom > ZOOMED) {
                                Viewport()
                            } else {
                                gesture(
                                    Viewport(), tap.x, tap.y, 0f, 0f,
                                    ViewportMath.DOUBLE_TAP_ZOOM,
                                )
                            }
                        },
                    )
                }
                .semantics { contentDescription = description },
        ) {
            val target = ViewportMath.displayRect(
                viewport, contentWidth, contentHeight, size.width, size.height,
            )
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val checkpoint = native.save()
                native.translate(target.left, target.top)
                native.scale(target.width / contentWidth, target.height / contentHeight)
                native.clipRect(0f, 0f, contentWidth, contentHeight)
                native.drawBitmap(bitmap, matrix, paint)
                if (overlayOps.isNotEmpty()) drawer.draw(native, overlayOps)
                if (ops.isNotEmpty()) drawer.draw(native, ops)
                native.restoreToCount(checkpoint)
            }
        }
        if (viewport.zoom > ZOOMED) {
            Text(
                text = stringResource(
                    R.string.editor_zoom,
                    String.format(Locale.US, "%.1f", viewport.zoom),
                ),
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
