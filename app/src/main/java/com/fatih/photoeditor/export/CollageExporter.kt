package com.fatih.photoeditor.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import com.fatih.photoeditor.domain.collage.CellAdjust
import com.fatih.photoeditor.domain.collage.CollageAspect
import com.fatih.photoeditor.domain.collage.CollageLayout
import com.fatih.photoeditor.domain.collage.CollageMath
import com.fatih.photoeditor.domain.collage.CollageQuality
import com.fatih.photoeditor.domain.export.ExportSettings
import com.fatih.photoeditor.engine.CollageDrawer
import com.fatih.photoeditor.engine.PhotoDecoder
import com.fatih.photoeditor.engine.SourceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max

/** One photo of a collage: where to read it and what the file says about it. */
class CollageSource(val uri: Uri, val info: SourceInfo)

/**
 * Everything that makes up a collage. [order] says which photo sits in which cell (`order[cell]` is the number
 * of a photo in [sources]); [adjusts] is by photo number, so a photo keeps its zoom and position when it moves
 * to another cell.
 */
class CollageJob(
    val sources: List<CollageSource>,
    val order: List<Int>,
    val adjusts: List<CellAdjust>,
    val layout: CollageLayout,
    val aspect: CollageAspect,
    val quality: CollageQuality,
    val gap: Float,
    val corner: Float,
    val background: Int,
)

/**
 * Paints a collage at full size from the original files and saves it. Only one photo is decoded at a time, and
 * each is decoded no bigger than its cell needs, so a nine photo collage does not hold nine big pictures.
 */
class CollageExporter(
    private val decoder: PhotoDecoder,
    private val saver: ImageExporter,
) {

    /** [onProgress] is told how many cells are done, out of how many. */
    suspend fun export(job: CollageJob, onProgress: (done: Int, total: Int) -> Unit): ExportResult =
        withContext(Dispatchers.IO) {
            var longEdge = job.quality.longEdge
            var retries = 0
            var result: ExportResult? = null
            while (result == null) {
                try {
                    val bitmap = render(job, longEdge, onProgress)
                    try {
                        currentCoroutineContext().ensureActive()
                        result = saver.saveNew(bitmap, BASE_NAME, ExportSettings())
                    } finally {
                        bitmap.recycle()
                    }
                } catch (error: OutOfMemoryError) {
                    // The estimate was too hopeful: try again with a smaller collage.
                    if (++retries > MAX_MEMORY_RETRIES) throw ExportOutOfMemoryException(error)
                    longEdge = longEdge * 3 / 4
                }
            }
            result
        }

    private suspend fun render(job: CollageJob, longEdge: Int, onProgress: (Int, Int) -> Unit): Bitmap {
        val (width, height) = CollageMath.canvasSize(job.aspect, longEdge)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val drawer = CollageDrawer()
            drawer.background(canvas, job.background)
            val cells = drawer.cells(job.layout, width, height, job.gap)
            for ((cell, rect) in cells.withIndex()) {
                currentCoroutineContext().ensureActive()
                val photo = job.order[cell]
                val source = job.sources[photo]
                val adjust = job.adjusts[photo]
                val picture = decoder.decodeUpright(source.uri, source.info, neededLongSide(source.info, rect, adjust), exact = false)
                try {
                    drawer.cell(canvas, rect, drawer.radius(rect, width, height, job.corner), picture, adjust)
                } finally {
                    picture.recycle()
                }
                onProgress(cell + 1, cells.size)
            }
            return bitmap
        } catch (error: Throwable) {
            bitmap.recycle()
            throw error
        }
    }

    /** How many pixels the photo's longer side needs so that the part that shows is not enlarged. */
    private fun neededLongSide(info: SourceInfo, rect: FloatArray, adjust: CellAdjust): Int {
        val cellWidth = rect[2] - rect[0]
        val cellHeight = rect[3] - rect[1]
        val scale = max(cellWidth / info.width, cellHeight / info.height) * adjust.zoom
        return ceil(max(info.width, info.height) * scale).toInt().coerceAtLeast(1)
    }

    private companion object {
        const val BASE_NAME = "Kolase"
        const val MAX_MEMORY_RETRIES = 2
    }
}
