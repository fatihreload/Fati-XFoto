package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import com.fatih.photoeditor.data.LayerAssetStore
import com.fatih.photoeditor.domain.layers.CompositeLayer
import com.fatih.photoeditor.domain.layers.LayerCompositor
import com.fatih.photoeditor.domain.layers.LayerImage
import com.fatih.photoeditor.domain.layers.MaskRenderer
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.retouch.PixelSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Lays the layers onto the full-size photo for the export. Every layer's picture is decoded at about the
 * size it has on the photo (never more than is stored), one layer at a time, so only one picture and its
 * mask are in memory at once besides the photo. Each layer is spread over the cores in strips of rows.
 */
class LayerExporter(private val assets: LayerAssetStore) {

    /**
     * Puts the shown layers of [layers] onto [bitmap], which must be mutable and the whole upright photo.
     * Returns the layers whose picture could not be read; they are left out, as in the editor.
     */
    suspend fun apply(bitmap: Bitmap, layers: Layers): Set<String> = withContext(Dispatchers.Default) {
        val shown = layers.shown
        if (shown.isEmpty()) return@withContext emptySet()
        val job = currentCoroutineContext()[Job]
        val check: () -> Unit = { job?.ensureActive() }
        val surface = LockedSurface(BitmapSurface(bitmap))
        // A copy of the photo as it is before any layer, for the layers that are one.
        val copy = if (shown.any { it.source is LayerSource.BaseCopy }) LayerImage.snapshotOf(surface) else null
        val missing = LinkedHashSet<String>()
        for (layer in shown) {
            check()
            val item = itemFor(layer, bitmap.width, copy, check)
            if (item == null) {
                missing += layer.id
            } else {
                compositeInStrips(surface, item, bitmap.height, check)
            }
        }
        missing
    }

    private fun itemFor(layer: Layer, photoWidth: Int, copy: LayerImage?, check: () -> Unit): CompositeLayer? {
        val mask = layer.mask?.takeUnless { it.isPlain }
        val needsPixels = mask?.ops?.any { it is MaskOp.ColorRange } == true
        return when (val source = layer.source) {
            is LayerSource.Image -> {
                val onPhoto = layer.transform.scale * photoWidth
                val longSide = max(onPhoto, onPhoto * source.height / source.width)
                val edge = min(LayerAssetStore.MAX_EDGE, max(MIN_EDGE, longSide.toInt() + 1))
                val image = assets.decodeImage(source.assetId, edge) ?: return null
                val raster = mask?.let {
                    // A mask without colour ranges does not need the picture, so it may be finer than the picture.
                    val maskEdge = if (needsPixels) 0 else min(MAX_MASK_EDGE, max(max(image.width, image.height), longSide.toInt()))
                    if (maskEdge == 0) {
                        MaskRenderer.render(it, image.width, image.height, image.argb, check)
                    } else {
                        val (w, h) = sizeFor(source.width, source.height, maskEdge)
                        MaskRenderer.render(it, w, h, null, check)
                    }
                }
                CompositeLayer(layer, image, raster)
            }
            LayerSource.BaseCopy -> {
                val image = copy ?: return null
                val raster = mask?.let { MaskRenderer.render(it, image.width, image.height, if (needsPixels) image.argb else null, check) }
                CompositeLayer(layer, image, raster)
            }
        }
    }

    private fun sizeFor(width: Int, height: Int, longEdge: Int): Pair<Int, Int> {
        val scale = longEdge.toFloat() / max(width, height)
        return max(1, (width * scale).toInt()) to max(1, (height * scale).toInt())
    }

    private suspend fun compositeInStrips(surface: PixelSurface, item: CompositeLayer, height: Int, check: () -> Unit) {
        val workers = Runtime.getRuntime().availableProcessors().coerceIn(1, MAX_WORKERS)
        val strips = min(workers, max(1, height / MIN_STRIP_ROWS))
        coroutineScope {
            for (s in 0 until strips) {
                val from = (height.toLong() * s / strips).toInt()
                val to = (height.toLong() * (s + 1) / strips).toInt()
                launch { LayerCompositor.compositeLayer(surface, item, from, to, check) }
            }
        }
    }

    /** Several strips read and write one bitmap, one rectangle at a time. */
    private class LockedSurface(private val inner: PixelSurface) : PixelSurface {
        override val width: Int get() = inner.width
        override val height: Int get() = inner.height

        override fun read(left: Int, top: Int, width: Int, height: Int, into: IntArray) =
            synchronized(this) { inner.read(left, top, width, height, into) }

        override fun write(left: Int, top: Int, width: Int, height: Int, from: IntArray) =
            synchronized(this) { inner.write(left, top, width, height, from) }
    }

    private companion object {
        const val MAX_WORKERS = 4
        const val MIN_STRIP_ROWS = 16
        const val MIN_EDGE = 64
        const val MAX_MASK_EDGE = 4096
    }
}
