package com.fatih.photoeditor.ui.editor

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.domain.editor.CropDraft
import com.fatih.photoeditor.domain.geometry.CropHandle
import com.fatih.photoeditor.domain.geometry.CropMath
import com.fatih.photoeditor.domain.geometry.DisplayRect
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.geometry.Viewport
import com.fatih.photoeditor.domain.geometry.ViewportMath
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.engine.toMatrix
import com.fatih.photoeditor.ui.theme.AppColors

/** Shows the whole (oriented) picture with a draggable crop frame on top. */
@Composable
fun CropCanvas(
    bitmap: Bitmap,
    logicalWidth: Int,
    logicalHeight: Int,
    version: Int,
    orientation: Orientation,
    draft: CropDraft,
    onDrag: (start: CropRect, handle: CropHandle, dx: Float, dy: Float) -> Unit,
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

    // Margin so frame corners at the picture's edge are still easy to grab.
    val margin = with(LocalDensity.current) { 28.dp.toPx() }
    val reach = with(LocalDensity.current) { 28.dp.toPx() }

    val image = remember(plan, viewSize, margin) {
        val inner = ViewportMath.displayRect(
            Viewport(),
            plan.outputWidth.toFloat(),
            plan.outputHeight.toFloat(),
            viewSize.width - 2 * margin,
            viewSize.height - 2 * margin,
        )
        DisplayRect(inner.left + margin, inner.top + margin, inner.width, inner.height)
    }

    val currentDraft by rememberUpdatedState(draft)
    val currentOnDrag by rememberUpdatedState(onDrag)

    Canvas(
        modifier = modifier
            .onSizeChanged { viewSize = it }
            .systemGestureExclusion()
            .pointerInput(image) {
                var start = CropRect.Full
                var handle: CropHandle? = null
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = { position ->
                        start = currentDraft.rect
                        total = Offset.Zero
                        handle = if (image.width > 0f && image.height > 0f) {
                            CropMath.hitTest(
                                rect = start,
                                x = (position.x - image.left) / image.width,
                                y = (position.y - image.top) / image.height,
                                reachX = reach / image.width,
                                reachY = reach / image.height,
                            )
                        } else {
                            null
                        }
                    },
                    onDragEnd = { handle = null },
                    onDragCancel = { handle = null },
                    onDrag = { change, amount ->
                        val active = handle
                        if (active != null) {
                            change.consume()
                            total += amount
                            currentOnDrag(
                                start,
                                active,
                                total.x / image.width,
                                total.y / image.height,
                            )
                        }
                    },
                )
            },
    ) {
        if (image.width <= 0f || image.height <= 0f) return@Canvas
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val checkpoint = native.save()
            native.translate(image.left, image.top)
            native.scale(image.width / plan.outputWidth, image.height / plan.outputHeight)
            native.clipRect(0f, 0f, plan.outputWidth.toFloat(), plan.outputHeight.toFloat())
            native.drawBitmap(bitmap, matrix, paint)
            native.restoreToCount(checkpoint)
        }
        drawCropFrame(image, draft.rect)
    }
}

private fun DrawScope.drawCropFrame(image: DisplayRect, crop: CropRect) {
    val left = image.left + crop.left * image.width
    val top = image.top + crop.top * image.height
    val right = image.left + crop.right * image.width
    val bottom = image.top + crop.bottom * image.height
    val width = right - left
    val height = bottom - top

    // Dim everything that will be cut away.
    val shade = AppColors.Canvas.copy(alpha = 0.66f)
    drawRect(shade, Offset(image.left, image.top), Size(image.width, top - image.top))
    drawRect(shade, Offset(image.left, bottom), Size(image.width, image.bottom - bottom))
    drawRect(shade, Offset(image.left, top), Size(left - image.left, height))
    drawRect(shade, Offset(right, top), Size(image.right - right, height))

    val thin = 1.dp.toPx()
    val guide = AppColors.TextPrimary.copy(alpha = 0.35f)
    for (i in 1..2) {
        val x = left + width * i / 3f
        val y = top + height * i / 3f
        drawLine(guide, Offset(x, top), Offset(x, bottom), thin)
        drawLine(guide, Offset(left, y), Offset(right, y), thin)
    }
    drawRect(AppColors.TextPrimary, Offset(left, top), Size(width, height), style = Stroke(thin))

    val thick = 4.dp.toPx()
    val armX = minOf(22.dp.toPx(), width / 3f)
    val armY = minOf(22.dp.toPx(), height / 3f)
    fun handle(from: Offset, to: Offset) =
        drawLine(AppColors.Lime, from, to, thick, cap = StrokeCap.Round)

    handle(Offset(left, top), Offset(left + armX, top))
    handle(Offset(left, top), Offset(left, top + armY))
    handle(Offset(right, top), Offset(right - armX, top))
    handle(Offset(right, top), Offset(right, top + armY))
    handle(Offset(left, bottom), Offset(left + armX, bottom))
    handle(Offset(left, bottom), Offset(left, bottom - armY))
    handle(Offset(right, bottom), Offset(right - armX, bottom))
    handle(Offset(right, bottom), Offset(right, bottom - armY))

    val centerX = left + width / 2f
    val centerY = top + height / 2f
    handle(Offset(centerX - armX / 2f, top), Offset(centerX + armX / 2f, top))
    handle(Offset(centerX - armX / 2f, bottom), Offset(centerX + armX / 2f, bottom))
    handle(Offset(left, centerY - armY / 2f), Offset(left, centerY + armY / 2f))
    handle(Offset(right, centerY - armY / 2f), Offset(right, centerY + armY / 2f))
}
