package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import com.fatih.photoeditor.domain.adjust.ImagePipeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Runs an [ImagePipeline] (colour edits and effects) over a bitmap, using every core.
 *
 * Colour edits look at one pixel at a time, which [AdjustmentRenderer] does row band by row band.
 * Effects such as sharpening and noise reduction also read the rows around a pixel, and when the
 * result is written back into the very bitmap being read, a neighbour row may already have been
 * replaced. That is solved here in two ways:
 *
 * - The picture is cut into one strip per worker. Each worker handles its strip band by band from
 *   top to bottom, and keeps the original last rows of the band it just did, so the next band
 *   still sees untouched rows above itself.
 * - The few rows on either side of every strip, which belong to another worker, are copied before
 *   anyone writes anything.
 *
 * The result is the same as processing the whole picture at once, whatever the number of cores.
 * Only a few bands live in memory at a time, so a full-resolution export needs no second copy of
 * the picture.
 */
object EffectsRenderer {

    private const val MAX_WORKERS = 4
    private const val BAND_PIXELS = 256 * 1024
    private const val MIN_ROWS = 8
    private const val MAX_ROWS = 64

    /** Not worth a worker of its own below this many rows. */
    private const val MIN_STRIP_ROWS = 16

    /** Writes [source] with everything of [pipeline] applied into [target], which must match its size. */
    suspend fun render(source: Bitmap, target: Bitmap, pipeline: ImagePipeline) {
        require(source.width == target.width && source.height == target.height) {
            "Bitmaps must have the same size"
        }
        require(target.isMutable) { "Target must be mutable" }
        if (pipeline.colorOnly) {
            AdjustmentRenderer.render(source, target, pipeline.color)
        } else {
            process(source, target, pipeline)
        }
    }

    /** Changes [bitmap] itself. Used on the export result, which is already a private copy. */
    suspend fun applyInPlace(bitmap: Bitmap, pipeline: ImagePipeline) {
        require(bitmap.isMutable) { "Bitmap must be mutable" }
        if (pipeline.colorOnly) {
            AdjustmentRenderer.applyInPlace(bitmap, pipeline.color)
        } else {
            process(bitmap, bitmap, pipeline)
        }
    }

    private suspend fun process(source: Bitmap, target: Bitmap, pipeline: ImagePipeline) {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return
        val halo = pipeline.halo
        // A band is never shorter than the halo, so the carry below always reaches far enough.
        val rows = (BAND_PIXELS / width).coerceIn(max(MIN_ROWS, halo), MAX_ROWS)
        val workers = Runtime.getRuntime().availableProcessors().coerceIn(1, MAX_WORKERS)
        val strips = min(workers, max(1, height / MIN_STRIP_ROWS))
        val bounds = IntArray(strips + 1) { (height.toLong() * it / strips).toInt() }

        withContext(Dispatchers.Default) {
            val analysis = pipeline.analyse { y, count, into ->
                synchronized(source) { source.getPixels(into, 0, width, 0, y, width, count) }
            }
            ensureActive()

            // Rows that border a strip but belong to its neighbour, taken before anything is written.
            val above = Array(strips) { s ->
                val count = min(halo, bounds[s])
                snapshot(source, width, bounds[s] - count, count)
            }
            val below = Array(strips) { s ->
                val count = min(halo, height - bounds[s + 1])
                snapshot(source, width, bounds[s + 1], count)
            }

            coroutineScope {
                for (s in 0 until strips) {
                    launch {
                        processStrip(
                            Strip(bounds[s], bounds[s + 1], above[s], below[s]),
                            source, target, pipeline, analysis, rows,
                        )
                    }
                }
            }
        }
    }

    private class Strip(val top: Int, val bottom: Int, val above: IntArray, val below: IntArray)

    private suspend fun processStrip(
        strip: Strip,
        source: Bitmap,
        target: Bitmap,
        pipeline: ImagePipeline,
        analysis: com.fatih.photoeditor.domain.adjust.Analysis?,
        rows: Int,
    ) {
        val width = source.width
        val height = source.height
        val halo = pipeline.halo
        val scratch = ImagePipeline.Scratch()
        val input = IntArray(width * (rows + 2 * halo))
        val output = IntArray(width * rows)

        // The original rows just above the next band; at first the ones copied up front.
        val carry = IntArray(width * halo)
        var carryRows = strip.above.size / width
        System.arraycopy(strip.above, 0, carry, 0, strip.above.size)

        var y0 = strip.top
        while (y0 < strip.bottom) {
            currentCoroutineContext().ensureActive()
            val y1 = min(strip.bottom, y0 + rows)
            val inside = y1 - y0
            val rowsAbove = carryRows
            val rowsBelow = min(halo, height - y1)

            System.arraycopy(carry, 0, input, 0, rowsAbove * width)
            // The band and the rows below it that still belong to this strip are untouched.
            val fromBitmap = min(y1 + rowsBelow, strip.bottom) - y0
            synchronized(source) {
                source.getPixels(input, rowsAbove * width, width, 0, y0, width, fromBitmap)
            }
            // Any rows below that belong to the next strip come from the copy made up front.
            val fromSnapshot = rowsBelow - (fromBitmap - inside)
            if (fromSnapshot > 0) {
                System.arraycopy(strip.below, 0, input, (rowsAbove + fromBitmap) * width, fromSnapshot * width)
            }
            // processBand works in the input, so keep the original rows the next band will need.
            if (y1 < strip.bottom) {
                System.arraycopy(input, (rowsAbove + inside - halo) * width, carry, 0, halo * width)
                carryRows = halo
            }

            pipeline.processBand(y0, y1, rowsAbove, rowsBelow, input, output, analysis, scratch)
            synchronized(target) {
                target.setPixels(output, 0, width, 0, y0, width, inside)
            }
            y0 = y1
        }
    }

    private fun snapshot(source: Bitmap, width: Int, y: Int, count: Int): IntArray {
        if (count <= 0) return IntArray(0)
        val rows = IntArray(width * count)
        synchronized(source) { source.getPixels(rows, 0, width, 0, y, width, count) }
        return rows
    }
}
