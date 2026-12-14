package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import com.fatih.photoeditor.data.LayerAssetStore
import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.layers.CompositeLayer
import com.fatih.photoeditor.domain.layers.LayerCompositor
import com.fatih.photoeditor.domain.layers.LayerImage
import com.fatih.photoeditor.domain.layers.MaskRaster
import com.fatih.photoeditor.domain.layers.MaskRenderer
import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerMask
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskOp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The preview picture with the layers of the edit laid on it, and then every pixel edit.
 *
 * The retouched photo is copied, the layers go onto the copy one at a time (their pictures and masks are
 * kept between renders, so moving or fading a layer costs one composite and nothing is decoded again),
 * and the colour edits and effects run on the result. While something is dragged a copy of at most
 * [LIVE_EDGE] pixels is used, as everywhere else in the editor.
 *
 * Used from one coroutine at a time (the render loop); [markShown] may come from any thread.
 */
class LayersPreview(private val assets: LayerAssetStore, private val memory: DeviceMemory) {

    /** @property missing layers whose picture could not be read; they are left out of the picture */
    class Result(val bitmap: Bitmap, val missing: Set<String>)

    private val images = ImageCache(memory.layerCacheBytes())
    private val failed = HashSet<String>()
    private val masks = HashMap<String, CachedMask>()
    private val composeLive = BitmapPair()
    private val composeFull = BitmapPair()
    private val outLive = BitmapPair()
    private val outFull = BitmapPair()
    private val overlays = BitmapPair()

    private var reducedFrom: Bitmap? = null
    private var reducedBitmap: Bitmap? = null
    private var snapshotFrom: Bitmap? = null
    private var snapshot: LayerImage? = null

    private class CachedMask(val mask: LayerMask, val origin: Any, val raster: MaskRaster)

    /** Call once [bitmap] is what the screen draws, so the next render writes to the other one. */
    fun markShown(bitmap: Bitmap) {
        composeLive.markShown(bitmap)
        composeFull.markShown(bitmap)
        outLive.markShown(bitmap)
        outFull.markShown(bitmap)
        overlays.markShown(bitmap)
    }

    /** Lets go of everything kept, for when the phone is short of memory. */
    fun clear() {
        images.clear()
        failed.clear()
        masks.clear()
        reducedFrom = null
        reducedBitmap = null
        snapshotFrom = null
        snapshot = null
    }

    /**
     * @param overlayId a layer whose mask is being painted: the parts its mask hides are tinted red on the
     * result (the layer is looked at even when it is switched off)
     */
    suspend fun render(
        base: Bitmap,
        layers: Layers,
        spec: RenderSpec,
        quality: PreviewQuality,
        overlayId: String? = null,
    ): Result =
        withContext(Dispatchers.Default) {
            val job = currentCoroutineContext()[Job]
            val check: () -> Unit = { job?.ensureActive() }
            val live = quality == PreviewQuality.LIVE
            val work = if (live) reducedBase(base) else base
            val composed = (if (live) composeLive else composeFull).next(work.width, work.height)
            copyPixels(work, composed, check)

            masks.keys.retainAll(layers.items.map { it.id }.toSet())
            val surface = BitmapSurface(composed)
            val missing = LinkedHashSet<String>()
            for (layer in layers.shown) {
                check()
                val item = itemFor(layer, work, check)
                if (item == null) {
                    missing += layer.id
                } else {
                    LayerCompositor.compositeLayer(surface, item, checkCancelled = check)
                }
            }
            if (layers.shown.none { it.source is LayerSource.BaseCopy }) {
                snapshotFrom = null
                snapshot = null
            }

            val bitmap = if (spec.isIdentity) {
                composed
            } else {
                val out = (if (live) outLive else outFull).next(work.width, work.height)
                EffectsRenderer.render(composed, out, spec.forWholePhoto(work.width, work.height))
                out
            }
            val tinted = overlayId
                ?.let { id -> layers.find(id) }
                ?.let { layer -> withMaskTint(bitmap, work, layer, check) }
            Result(tinted ?: bitmap, missing)
        }

    /** The colour of the layer's own picture at a position on it (0..1 across and down), or null if it cannot be read. */
    suspend fun colorAt(base: Bitmap, layer: Layer, u: Float, v: Float): Int? = withContext(Dispatchers.Default) {
        when (val source = layer.source) {
            is LayerSource.Image -> {
                val image = assets.decodeImage(source.assetId, memory.previewMaxEdge()) ?: return@withContext null
                image.argb[pixelIndex(u, v, image.width, image.height)]
            }
            LayerSource.BaseCopy -> base.getPixel(
                (u * base.width).toInt().coerceIn(0, base.width - 1),
                (v * base.height).toInt().coerceIn(0, base.height - 1),
            )
        }
    }

    private fun pixelIndex(u: Float, v: Float, width: Int, height: Int): Int =
        (v * height).toInt().coerceIn(0, height - 1) * width + (u * width).toInt().coerceIn(0, width - 1)

    /**
     * A copy of [shown] with the parts of [layer] that its mask hides tinted red, for painting a mask.
     * Null when the layer has no mask to show or its picture is missing.
     */
    private fun withMaskTint(shown: Bitmap, base: Bitmap, layer: Layer, check: () -> Unit): Bitmap? {
        if (layer.mask?.isPlain != false) return null
        // The tint is a picture of the same proportions as the layer, laid on with the layer's own position.
        val item = itemFor(layer.copy(visible = true, opacity = 100), base, check) ?: return null
        val raster = item.mask ?: return null
        val tint = IntArray(raster.width * raster.height)
        for (i in tint.indices) {
            val hidden = 255 - (raster.data[i].toInt() and 0xFF)
            tint[i] = ((hidden * TINT_ALPHA / 100) shl 24) or TINT_RGB
        }
        val overlay = CompositeLayer(
            layer.copy(opacity = 100, blend = BlendMode.NORMAL, visible = true, mask = null),
            LayerImage(raster.width, raster.height, tint),
            null,
        )
        val target = overlays.next(shown.width, shown.height)
        copyPixels(shown, target, check)
        LayerCompositor.compositeLayer(BitmapSurface(target), overlay, checkCancelled = check)
        return target
    }

    // ---- pictures and masks ---------------------------------------------------------------

    private fun itemFor(layer: Layer, work: Bitmap, check: () -> Unit): CompositeLayer? {
        val widthOnPhoto = layer.transform.scale * work.width
        return when (val source = layer.source) {
            is LayerSource.Image -> {
                if (source.assetId in failed) return null
                val full = images.getOrLoad(source.assetId) { assets.decodeImage(source.assetId, memory.previewMaxEdge()) }
                if (full == null) {
                    failed += source.assetId
                    return null
                }
                val factor = LayerImage.reductionFor(full.width, widthOnPhoto)
                val image = if (factor == 1) {
                    full
                } else {
                    images.getOrLoad("${source.assetId}@$factor") { full.reducedBy(factor) } ?: full
                }
                val mask = layer.mask?.takeUnless { it.isPlain }
                    ?.let { maskFor(layer.id, it, source.assetId, full.width, full.height, full.argb, check) }
                CompositeLayer(layer, image, mask)
            }
            LayerSource.BaseCopy -> {
                val copy = baseSnapshot(work)
                val mask = layer.mask?.takeUnless { it.isPlain }
                    ?.let { maskFor(layer.id, it, work, copy.width, copy.height, copy.argb, check) }
                CompositeLayer(layer, copy, mask)
            }
        }
    }

    /** The mask as a raster, built again only when it changed; one more step is added to the kept raster. */
    private fun maskFor(
        layerId: String,
        mask: LayerMask,
        origin: Any,
        width: Int,
        height: Int,
        pixels: IntArray,
        check: () -> Unit,
    ): MaskRaster {
        val needsPixels = mask.ops.any { it is MaskOp.ColorRange }
        val colours = if (needsPixels) pixels else null
        val cached = masks[layerId]
        if (cached != null && cached.origin == origin && cached.raster.width == width && cached.raster.height == height) {
            if (cached.mask == mask) return cached.raster
            val n = cached.mask.ops.size
            if (cached.mask.hideAll == mask.hideAll && mask.ops.size == n + 1 && mask.ops.subList(0, n) == cached.mask.ops) {
                // Dropped first: a render cancelled half way must not leave a half-changed raster behind.
                masks.remove(layerId)
                MaskRenderer.apply(cached.raster, mask.ops[n], colours, check)
                masks[layerId] = CachedMask(mask, origin, cached.raster)
                return cached.raster
            }
        }
        masks.remove(layerId)
        val raster = MaskRenderer.render(mask, width, height, colours, check)
        masks[layerId] = CachedMask(mask, origin, raster)
        return raster
    }

    private fun baseSnapshot(work: Bitmap): LayerImage {
        val kept = snapshot
        if (kept != null && snapshotFrom === work) return kept
        val taken = LayerImage.snapshotOf(BitmapSurface(work))
        snapshotFrom = work
        snapshot = taken
        return taken
    }

    private fun reducedBase(base: Bitmap): Bitmap {
        val longEdge = max(base.width, base.height)
        if (longEdge <= LIVE_EDGE) return base
        val kept = reducedBitmap
        if (kept != null && reducedFrom === base) return kept
        val scale = LIVE_EDGE.toFloat() / longEdge
        val reduced = Bitmap.createScaledBitmap(
            base,
            max(1, (base.width * scale).roundToInt()),
            max(1, (base.height * scale).roundToInt()),
            true,
        )
        reducedFrom = base
        reducedBitmap = reduced
        return reduced
    }

    /** Copies pixels band by band, so a cancelled render stops quickly and no extra copy is made. */
    private fun copyPixels(from: Bitmap, to: Bitmap, check: () -> Unit) {
        val width = min(from.width, to.width)
        val height = min(from.height, to.height)
        val rows = max(1, COPY_BAND_PIXELS / width)
        val buffer = IntArray(width * min(rows, height))
        var y = 0
        while (y < height) {
            check()
            val n = min(rows, height - y)
            from.getPixels(buffer, 0, width, 0, y, width, n)
            to.setPixels(buffer, 0, width, 0, y, width, n)
            y += n
        }
    }

    /** Decoded layer pictures, least recently used first out once the budget is spent. */
    private class ImageCache(private val budgetBytes: Long) {
        private val map = LinkedHashMap<String, LayerImage>(8, 0.75f, true)
        private var bytes = 0L

        fun getOrLoad(key: String, load: () -> LayerImage?): LayerImage? {
            map[key]?.let { return it }
            val loaded = load() ?: return null
            map[key] = loaded
            bytes += sizeOf(loaded)
            val iterator = map.entries.iterator()
            while (bytes > budgetBytes && iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key == key) continue
                bytes -= sizeOf(entry.value)
                iterator.remove()
            }
            return loaded
        }

        fun clear() {
            map.clear()
            bytes = 0
        }

        private fun sizeOf(image: LayerImage): Long = image.width.toLong() * image.height * 4
    }

    private companion object {
        const val LIVE_EDGE = 1024
        const val COPY_BAND_PIXELS = 1 shl 19

        /** How strongly the hidden part is tinted, in percent. */
        const val TINT_ALPHA = 55
        const val TINT_RGB = 0xE63946
    }
}
