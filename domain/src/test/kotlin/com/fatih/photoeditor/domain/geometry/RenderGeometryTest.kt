package com.fatih.photoeditor.domain.geometry

import com.fatih.photoeditor.domain.Grid
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class RenderGeometryTest {

    /** Nearest-neighbour software version of canvas.drawBitmap(source, matrix). */
    private fun render(source: Grid, plan: RenderPlan): Grid {
        val t = plan.transform
        val det = t.scaleX * t.scaleY - t.skewX * t.skewY
        return Grid.build(plan.outputWidth, plan.outputHeight) { x, y ->
            val dx = x + 0.5f - t.transX
            val dy = y + 0.5f - t.transY
            val sx = (t.scaleY * dx - t.skewX * dy) / det
            val sy = (-t.skewY * dx + t.scaleX * dy) / det
            source[floor(sx).toInt(), floor(sy).toInt()]
        }
    }

    private fun slice(grid: Grid, left: Int, top: Int, width: Int, height: Int): Grid =
        Grid.build(width, height) { x, y -> grid[left + x, top + y] }

    @Test
    fun everyOrientationAndCropProducesTheExpectedPixels() {
        val source = Grid.numbered(8, 4)
        // Fractions that are exact in both orientations of an 8x4 image.
        val crops = listOf(CropRect.Full, CropRect(0.25f, 0.25f, 0.75f, 1f), CropRect(0f, 0.5f, 0.5f, 1f))
        for (orientation in Grid.allOrientations) {
            for (crop in crops) {
                val plan = RenderGeometry.plan(8, 4, EditState(orientation, crop))
                val full = source.oriented(orientation)
                val expected = slice(
                    full,
                    (crop.left * full.width).toInt(),
                    (crop.top * full.height).toInt(),
                    (crop.width * full.width).toInt(),
                    (crop.height * full.height).toInt(),
                )
                assertEquals("$orientation $crop", expected, render(source, plan))
            }
        }
    }

    @Test
    fun sourceRectIsExactlyWhatTheTransformShows() {
        val crop = CropRect(0.13f, 0.21f, 0.77f, 0.93f)
        for (orientation in Grid.allOrientations) {
            val plan = RenderGeometry.plan(4032, 3024, EditState(orientation, crop))
            val r = plan.sourceRect
            val t = plan.transform
            val x1 = t.mapX(r.left.toFloat(), r.top.toFloat())
            val y1 = t.mapY(r.left.toFloat(), r.top.toFloat())
            val x2 = t.mapX(r.right.toFloat(), r.bottom.toFloat())
            val y2 = t.mapY(r.right.toFloat(), r.bottom.toFloat())
            assertEquals(0f, min(x1, x2), 0.001f)
            assertEquals(0f, min(y1, y2), 0.001f)
            assertEquals(plan.outputWidth.toFloat(), max(x1, x2), 0.001f)
            assertEquals(plan.outputHeight.toFloat(), max(y1, y2), 0.001f)
        }
    }

    @Test
    fun squareCropStaysSquareForOddSizes() {
        val ratio = (1f / 1f) / (4001f / 3000f)
        val plan = RenderGeometry.plan(4001, 3000, EditState(crop = CropMath.largestCentered(ratio)))
        assertEquals(3000, plan.outputWidth)
        assertEquals(3000, plan.outputHeight)
    }

    @Test
    fun rotationSwapsOutputSize() {
        val plan = RenderGeometry.plan(400, 300, EditState(Orientation.RotateRight))
        assertEquals(300, plan.outputWidth)
        assertEquals(400, plan.outputHeight)
    }

    @Test
    fun degenerateCropStillYieldsOnePixel() {
        val plan = RenderGeometry.plan(10, 10, EditState(crop = CropRect(0.5f, 0.5f, 0.501f, 0.501f)))
        assertEquals(1, plan.outputWidth)
        assertEquals(1, plan.outputHeight)
    }

    @Test
    fun exifThenUserOrientationEqualsASingleCombinedPlan() {
        val raw = Grid.numbered(6, 4)
        for (exif in Grid.allOrientations) {
            for (user in Grid.allOrientations) {
                val plan = RenderGeometry.plan(6, 4, EditState(exif.then(user)))
                assertEquals(raw.oriented(exif).oriented(user), render(raw, plan))
            }
        }
    }
}
