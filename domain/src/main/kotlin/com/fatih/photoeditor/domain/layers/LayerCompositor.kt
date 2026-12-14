package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.retouch.PixelSurface
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** The colours of a layer's picture: ARGB ints as Android hands them out (not premultiplied). */
class LayerImage(val width: Int, val height: Int, val argb: IntArray) {

    init {
        require(width > 0 && height > 0) { "Layer picture must not be empty" }
        require(argb.size == width * height) { "Pixel count does not match the size" }
    }

    /** Whether no pixel is see-through. */
    val isOpaque: Boolean by lazy { argb.all { (it ushr 24) == 0xFF } }

    /**
     * A copy [factor] times smaller in each direction, every new pixel the average of a block. Layers
     * that are shown much smaller than they are stored are reduced first, so they do not shimmer.
     */
    fun reducedBy(factor: Int): LayerImage {
        val f = factor.coerceIn(1, MAX_REDUCTION)
        if (f == 1) return this
        val nw = ceil(width.toFloat() / f).toInt()
        val nh = ceil(height.toFloat() / f).toInt()
        val out = IntArray(nw * nh)
        for (y in 0 until nh) {
            val sy0 = y * f
            val sy1 = min(sy0 + f, height)
            for (x in 0 until nw) {
                val sx0 = x * f
                val sx1 = min(sx0 + f, width)
                var sumA = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (sy in sy0 until sy1) {
                    var i = sy * width + sx0
                    for (sx in sx0 until sx1) {
                        val p = argb[i++]
                        val a = p ushr 24
                        sumA += a
                        sumR += ((p shr 16) and 0xFF) * a
                        sumG += ((p shr 8) and 0xFF) * a
                        sumB += (p and 0xFF) * a
                    }
                }
                val count = (sy1 - sy0) * (sx1 - sx0)
                out[y * nw + x] = if (sumA == 0) {
                    0
                } else {
                    val a = (sumA + count / 2) / count
                    (a shl 24) or (((sumR + sumA / 2) / sumA) shl 16) or (((sumG + sumA / 2) / sumA) shl 8) or
                        ((sumB + sumA / 2) / sumA)
                }
            }
        }
        return LayerImage(nw, nh, out)
    }

    companion object {
        const val MAX_REDUCTION = 32

        /** How many times a picture [imageWidth] wide may be reduced when it is shown [widthOnPhoto] pixels wide. */
        fun reductionFor(imageWidth: Int, widthOnPhoto: Float): Int {
            if (!widthOnPhoto.isFinite() || widthOnPhoto < 1f) return MAX_REDUCTION
            return floor(imageWidth / widthOnPhoto).toInt().coerceIn(1, MAX_REDUCTION)
        }

        /** The whole surface as a layer picture (for a copy of the photo itself). */
        fun snapshotOf(surface: PixelSurface): LayerImage {
            val pixels = IntArray(surface.width * surface.height)
            surface.read(0, 0, surface.width, surface.height, pixels)
            return LayerImage(surface.width, surface.height, pixels)
        }
    }
}

/**
 * One layer ready to be laid onto the photo.
 *
 * @property image the layer's picture; for a copy of the photo, the photo as it is before any layer
 * @property mask where the layer shows; null shows all of it. Any size: it is stretched over the layer.
 */
class CompositeLayer(val layer: Layer, val image: LayerImage, val mask: MaskRaster? = null)

/**
 * Lays layers onto a photo with their position, opacity, blend mode and mask. One layer at a time goes
 * over the whole photo in bands of rows, so the work area stays small, and every pixel only depends on
 * itself, so a caller may split the rows of one layer between threads: the bands never overlap in what
 * they write.
 */
object LayerCompositor {

    /** The number of pixels read, blended and written back in one go. */
    private const val BAND_PIXELS = 1 shl 20

    /** What a pixel below this much covered is treated as untouched. */
    private const val MIN_ALPHA = 1f / 1024f

    fun composite(
        surface: PixelSurface,
        items: List<CompositeLayer>,
        rowStart: Int = 0,
        rowEnd: Int = surface.height,
        checkCancelled: () -> Unit = {},
    ) {
        for (item in items) compositeLayer(surface, item, rowStart, rowEnd, checkCancelled)
    }

    /** Lays [item] onto the rows [rowStart] until [rowEnd] of [surface]. */
    fun compositeLayer(
        surface: PixelSurface,
        item: CompositeLayer,
        rowStart: Int = 0,
        rowEnd: Int = surface.height,
        checkCancelled: () -> Unit = {},
    ) {
        val layer = item.layer
        if (!layer.isShown) return
        val sw = surface.width
        val sh = surface.height
        val (srcW, srcH) = when (val source = layer.source) {
            is LayerSource.Image -> source.width to source.height
            LayerSource.BaseCopy -> sw to sh
        }
        val mapping = LayerGeometry.Mapping(layer.transform, sw, sh, srcW, srcH)
        val bounds = mapping.bounds()
        val left = bounds[0]
        val right = bounds[2]
        val top = max(bounds[1], rowStart.coerceAtLeast(0))
        val bottom = min(bounds[3], rowEnd.coerceAtMost(sh))
        if (right <= left || bottom <= top) return

        val bw = right - left
        val bandRows = max(1, BAND_PIXELS / bw)
        val buffer = IntArray(bw * min(bandRows, bottom - top))
        val sampler = Sampler(item.image)
        val job = Job(layer, mapping, sampler, item.mask)
        var y = top
        while (y < bottom) {
            checkCancelled()
            val rows = min(bandRows, bottom - y)
            surface.read(left, y, bw, rows, buffer)
            job.blendRows(buffer, left, y, bw, rows)
            surface.write(left, y, bw, rows, buffer)
            y += rows
        }
    }

    private class Job(
        val layer: Layer,
        val mapping: LayerGeometry.Mapping,
        val sampler: Sampler,
        val mask: MaskRaster?,
    ) {
        private val texel = FloatArray(4)
        private val blended = FloatArray(3)
        private val opacity = layer.opacity / 100f
        private val mode = layer.blend

        /** Blends the layer into [buffer], which holds the photo's pixels from column [left], row [top] on. */
        fun blendRows(buffer: IntArray, left: Int, top: Int, width: Int, rows: Int) {
            val lw = mapping.layerWidth
            val lh = mapping.layerHeight
            for (row in 0 until rows) {
                val yc = top + row + 0.5f
                val rowU = mapping.uY * yc + mapping.u0
                val rowV = mapping.vY * yc + mapping.v0
                val base = row * width
                for (col in 0 until width) {
                    val xc = left + col + 0.5f
                    val u = mapping.uX * xc + rowU
                    val v = mapping.vX * xc + rowV
                    val edge = LayerGeometry.edgeDistance(u, v, lw, lh)
                    if (edge <= -0.5f) continue
                    val coverage = if (edge >= 0.5f) 1f else edge + 0.5f
                    sampler.sample(u, v, texel)
                    var alpha = texel[3] * coverage * opacity
                    if (alpha < MIN_ALPHA) continue
                    if (mask != null) {
                        alpha *= mask.sample(u, v)
                        if (alpha < MIN_ALPHA) continue
                    }
                    // Straight colour of the layer at this spot.
                    val ta = texel[3]
                    val sr = (texel[0] / ta).coerceIn(0f, 1f)
                    val sg = (texel[1] / ta).coerceIn(0f, 1f)
                    val sb = (texel[2] / ta).coerceIn(0f, 1f)
                    buffer[base + col] = blendPixel(buffer[base + col], sr, sg, sb, alpha)
                }
            }
        }

        private fun blendPixel(dst: Int, sr: Float, sg: Float, sb: Float, alpha: Float): Int {
            val da = dst ushr 24
            val br = ((dst shr 16) and 0xFF) / 255f
            val bg = ((dst shr 8) and 0xFF) / 255f
            val bb = (dst and 0xFF) / 255f
            if (mode == BlendMode.NORMAL && da == 0xFF) {
                return pack(0xFF, br + (sr - br) * alpha, bg + (sg - bg) * alpha, bb + (sb - bb) * alpha)
            }
            val ab = da / 255f
            var mr = sr
            var mg = sg
            var mb = sb
            if (mode != BlendMode.NORMAL && da != 0) {
                Blend.blend(mode, br, bg, bb, sr, sg, sb, blended)
                // Where the photo is see-through the layer keeps its own colour.
                mr = sr + (blended[0] - sr) * ab
                mg = sg + (blended[1] - sg) * ab
                mb = sb + (blended[2] - sb) * ab
            }
            val ar = alpha + ab * (1f - alpha)
            if (ar <= 0f) return dst
            val k = alpha / ar
            return pack(
                (ar * 255f + 0.5f).toInt().coerceIn(0, 255),
                br + (mr - br) * k,
                bg + (mg - bg) * k,
                bb + (mb - bb) * k,
            )
        }

        private fun pack(a: Int, r: Float, g: Float, b: Float): Int =
            (a shl 24) or (to255(r) shl 16) or (to255(g) shl 8) or to255(b)

        private fun to255(v: Float): Int = if (v <= 0f) 0 else if (v >= 1f) 255 else (v * 255f + 0.5f).toInt()
    }

    /** Reads the layer's picture with bilinear smoothing, giving premultiplied colours and the alpha, all 0..1. */
    private class Sampler(image: LayerImage) {
        private val w = image.width
        private val h = image.height
        private val px = image.argb
        private val opaque = image.isOpaque

        fun sample(u: Float, v: Float, out: FloatArray) {
            val fx = (u * w - 0.5f).coerceIn(0f, (w - 1).toFloat())
            val fy = (v * h - 0.5f).coerceIn(0f, (h - 1).toFloat())
            val x0 = fx.toInt()
            val y0 = fy.toInt()
            val x1 = min(x0 + 1, w - 1)
            val y1 = min(y0 + 1, h - 1)
            val tx = fx - x0
            val ty = fy - y0
            val w00 = (1f - tx) * (1f - ty)
            val w10 = tx * (1f - ty)
            val w01 = (1f - tx) * ty
            val w11 = tx * ty
            val p00 = px[y0 * w + x0]
            val p10 = px[y0 * w + x1]
            val p01 = px[y1 * w + x0]
            val p11 = px[y1 * w + x1]
            if (opaque) {
                out[0] = (channel(p00, 16) * w00 + channel(p10, 16) * w10 + channel(p01, 16) * w01 + channel(p11, 16) * w11)
                out[1] = (channel(p00, 8) * w00 + channel(p10, 8) * w10 + channel(p01, 8) * w01 + channel(p11, 8) * w11)
                out[2] = (channel(p00, 0) * w00 + channel(p10, 0) * w10 + channel(p01, 0) * w01 + channel(p11, 0) * w11)
                out[3] = 1f
            } else {
                val a00 = (p00 ushr 24) / 255f
                val a10 = (p10 ushr 24) / 255f
                val a01 = (p01 ushr 24) / 255f
                val a11 = (p11 ushr 24) / 255f
                out[0] = channel(p00, 16) * a00 * w00 + channel(p10, 16) * a10 * w10 +
                    channel(p01, 16) * a01 * w01 + channel(p11, 16) * a11 * w11
                out[1] = channel(p00, 8) * a00 * w00 + channel(p10, 8) * a10 * w10 +
                    channel(p01, 8) * a01 * w01 + channel(p11, 8) * a11 * w11
                out[2] = channel(p00, 0) * a00 * w00 + channel(p10, 0) * a10 * w10 +
                    channel(p01, 0) * a01 * w01 + channel(p11, 0) * a11 * w11
                out[3] = a00 * w00 + a10 * w10 + a01 * w01 + a11 * w11
            }
        }

        private fun channel(p: Int, shift: Int): Float = ((p shr shift) and 0xFF) / 255f
    }
}
