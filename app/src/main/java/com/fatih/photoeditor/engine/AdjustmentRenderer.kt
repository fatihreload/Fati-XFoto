package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import com.fatih.photoeditor.domain.adjust.PixelPipeline
import com.fatih.photoeditor.domain.model.Adjustments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

/**
 * Runs the pure-Kotlin [AdjustmentPipeline] over a bitmap, using every core.
 *
 * The picture is handled in bands of rows that workers take one by one, so a
 * full-resolution export never needs a second copy of the pixels as an IntArray, and a
 * cancelled preview stops within one band.
 */
object AdjustmentRenderer {

    private const val MAX_WORKERS = 4
    private const val BAND_PIXELS = 256 * 1024
    private const val MIN_ROWS = 8
    private const val MAX_ROWS = 64

    /** Writes [source] with [adjustments] applied into [target], which must match its size. */
    suspend fun render(source: Bitmap, target: Bitmap, adjustments: Adjustments) =
        render(source, target, PixelPipeline(adjustments))

    /** Writes [source] with every colour edit of [pipeline] applied into [target]. */
    suspend fun render(source: Bitmap, target: Bitmap, pipeline: PixelPipeline) {
        require(source.width == target.width && source.height == target.height) {
            "Bitmaps must have the same size"
        }
        require(target.isMutable) { "Target must be mutable" }
        process(source, target, pipeline)
    }

    /** Changes [bitmap] itself. Used on the export result, which is already a private copy. */
    suspend fun applyInPlace(bitmap: Bitmap, adjustments: Adjustments) =
        applyInPlace(bitmap, PixelPipeline(adjustments))

    suspend fun applyInPlace(bitmap: Bitmap, pipeline: PixelPipeline) {
        require(bitmap.isMutable) { "Bitmap must be mutable" }
        process(bitmap, bitmap, pipeline)
    }

    private suspend fun process(source: Bitmap, target: Bitmap, pipeline: PixelPipeline) {
        val width = source.width
        val height = source.height
        val rows = (BAND_PIXELS / width).coerceIn(MIN_ROWS, MAX_ROWS)
        val bands = (height + rows - 1) / rows
        val workers = Runtime.getRuntime().availableProcessors().coerceIn(1, MAX_WORKERS)
        val nextBand = AtomicInteger(0)

        withContext(Dispatchers.Default) {
            coroutineScope {
                repeat(min(workers, bands)) {
                    launch {
                        val buffer = IntArray(width * rows)
                        while (true) {
                            ensureActive()
                            val band = nextBand.getAndIncrement()
                            if (band >= bands) break
                            val top = band * rows
                            val count = min(rows, height - top)
                            // Only the maths runs in parallel; touching the bitmap is
                            // short, and serialising it keeps Bitmap access simple.
                            synchronized(source) {
                                source.getPixels(buffer, 0, width, 0, top, width, count)
                            }
                            pipeline.process(buffer, 0, width * count)
                            synchronized(target) {
                                target.setPixels(buffer, 0, width, 0, top, width, count)
                            }
                        }
                    }
                }
            }
        }
    }
}
