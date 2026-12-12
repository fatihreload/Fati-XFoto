package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import com.fatih.photoeditor.domain.adjust.PixelPipeline
import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.model.Adjustments
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

enum class PreviewQuality {
    /** Small picture, for the moments a slider is being dragged. */
    LIVE,

    /** The full preview picture, once the finger is lifted. */
    FULL,
}

/**
 * Produces the adjusted preview from the one decoded preview bitmap.
 *
 * Two quality levels keep sliders fluid: while dragging, a reduced copy is processed
 * (fast on any phone); when the finger lifts, the full preview is processed. Output
 * bitmaps are reused in pairs. The caller reports what the screen is drawing through
 * [markShown], and that bitmap is never written to: a render whose result was thrown
 * away before it reached the screen does not count as shown.
 */
class PreviewAdjuster(private val source: Bitmap) {

    private val lock = Mutex()
    private val liveSource: Bitmap by lazy { reduced(source) }
    private val liveBuffers = Buffers()
    private val fullBuffers = Buffers()

    suspend fun render(adjustments: Adjustments, quality: PreviewQuality): Bitmap =
        render(PixelPipeline(adjustments), quality)

    /** Renders one picture at a time; a newer request cancels and replaces an older one. */
    suspend fun render(pipeline: PixelPipeline, quality: PreviewQuality): Bitmap =
        renderWith(quality) { input, target -> AdjustmentRenderer.render(input, target, pipeline) }

    /**
     * Renders every pixel edit of [spec]. The preview is the whole upright photo, so effects are
     * placed relative to where the crop will be; the reduced copy has the same proportions, so the
     * same description fits both sizes.
     */
    suspend fun render(spec: RenderSpec, quality: PreviewQuality): Bitmap =
        renderWith(quality) { input, target ->
            EffectsRenderer.render(input, target, spec.forWholePhoto(input.width, input.height))
        }

    private suspend fun renderWith(
        quality: PreviewQuality,
        draw: suspend (input: Bitmap, target: Bitmap) -> Unit,
    ): Bitmap = lock.withLock {
        // Scaling the proxy and allocating bitmaps are not work for the main thread.
        withContext(Dispatchers.Default) {
            val (input, buffers) = when (quality) {
                PreviewQuality.LIVE -> liveSource to liveBuffers
                PreviewQuality.FULL -> source to fullBuffers
            }
            val target = buffers.next(input.width, input.height)
            draw(input, target)
            target
        }
    }

    /**
     * Call once [bitmap] is what the screen draws. The next render then writes into the
     * other buffer. Bitmaps that did not come from this adjuster are ignored.
     */
    fun markShown(bitmap: Bitmap) {
        liveBuffers.markShown(bitmap)
        fullBuffers.markShown(bitmap)
    }

    private fun reduced(original: Bitmap): Bitmap {
        val longEdge = max(original.width, original.height)
        if (longEdge <= LIVE_EDGE) return original
        val scale = LIVE_EDGE.toFloat() / longEdge
        return Bitmap.createScaledBitmap(
            original,
            max(1, (original.width * scale).roundToInt()),
            max(1, (original.height * scale).roundToInt()),
            true,
        )
    }

    private class Buffers {
        private val pair = arrayOfNulls<Bitmap>(2)
        private var shown: Bitmap? = null

        @Synchronized
        fun markShown(bitmap: Bitmap) {
            if (pair[0] === bitmap || pair[1] === bitmap) shown = bitmap
        }

        @Synchronized
        fun next(width: Int, height: Int): Bitmap {
            val index = if (pair[0] != null && pair[0] === shown) 1 else 0
            val existing = pair[index]
            if (existing != null) return existing
            return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                pair[index] = it
            }
        }
    }

    private companion object {
        const val LIVE_EDGE = 1024
    }
}
