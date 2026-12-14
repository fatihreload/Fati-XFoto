package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.model.LayerTransform
import com.fatih.photoeditor.domain.model.MaskPoint
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Where a layer lies on the photo, and how to get from a spot on the photo to the matching spot on the
 * layer's own picture and back. Everything is worked out on the upright photo, in its own pixels,
 * so a square pixel of the layer stays square however the photo is wider than tall.
 */
object LayerGeometry {

    /** The transform that puts a [srcWidth] by [srcHeight] layer in the middle of the photo, as large as fits. */
    fun fit(baseWidth: Int, baseHeight: Int, srcWidth: Int, srcHeight: Int): LayerTransform {
        require(baseWidth > 0 && baseHeight > 0 && srcWidth > 0 && srcHeight > 0)
        val widthInBase = min(baseWidth.toFloat(), baseHeight.toFloat() * srcWidth / srcHeight)
        return LayerTransform.create(0.5f, 0.5f, widthInBase / baseWidth, 0f)
    }

    /**
     * The map from a pixel of the photo to a position on the layer's picture (0..1 across and down).
     *
     * @param baseWidth the photo's width in the pixels being rendered
     * @param srcWidth the layer picture's width; only its proportion to [srcHeight] matters
     */
    class Mapping(
        val transform: LayerTransform,
        val baseWidth: Int,
        val baseHeight: Int,
        srcWidth: Int,
        srcHeight: Int,
    ) {
        /** The layer's size on the photo, in photo pixels. */
        val layerWidth: Float = transform.scale * baseWidth
        val layerHeight: Float = layerWidth * srcHeight / srcWidth

        private val cosA = cos(Math.toRadians(transform.rotation.toDouble())).toFloat()
        private val sinA = sin(Math.toRadians(transform.rotation.toDouble())).toFloat()
        private val centreX = transform.cx * baseWidth
        private val centreY = transform.cy * baseHeight

        // u = uX * x + uY * y + u0, v = vX * x + vY * y + v0, for a photo position (x, y) in pixels.
        private val flipU = if (transform.flipH) -1f else 1f
        private val flipV = if (transform.flipV) -1f else 1f
        val uX: Float = flipU * cosA / layerWidth
        val uY: Float = flipU * sinA / layerWidth
        val vX: Float = -flipV * sinA / layerHeight
        val vY: Float = flipV * cosA / layerHeight
        val u0: Float = 0.5f - uX * centreX - uY * centreY
        val v0: Float = 0.5f - vX * centreX - vY * centreY

        init {
            require(baseWidth > 0 && baseHeight > 0 && srcWidth > 0 && srcHeight > 0)
        }

        fun u(x: Float, y: Float): Float = uX * x + uY * y + u0
        fun v(x: Float, y: Float): Float = vX * x + vY * y + v0

        /** A position on the layer's picture as a position on the photo, in photo pixels. */
        fun toPhotoX(u: Float, v: Float): Float {
            val lx = (if (transform.flipH) 0.5f - u else u - 0.5f) * layerWidth
            val ly = (if (transform.flipV) 0.5f - v else v - 0.5f) * layerHeight
            return centreX + lx * cosA - ly * sinA
        }

        fun toPhotoY(u: Float, v: Float): Float {
            val lx = (if (transform.flipH) 0.5f - u else u - 0.5f) * layerWidth
            val ly = (if (transform.flipV) 0.5f - v else v - 0.5f) * layerHeight
            return centreY + lx * sinA + ly * cosA
        }

        /**
         * The photo rows and columns the layer can reach: the box round its four corners, one pixel wider,
         * inside the photo. Empty when the layer is wholly off the photo.
         */
        fun bounds(): IntArray {
            val hw = layerWidth / 2f
            val hh = layerHeight / 2f
            var minX = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (sx in intArrayOf(-1, 1)) for (sy in intArrayOf(-1, 1)) {
                val lx = sx * hw
                val ly = sy * hh
                val x = centreX + lx * cosA - ly * sinA
                val y = centreY + lx * sinA + ly * cosA
                minX = min(minX, x); maxX = max(maxX, x)
                minY = min(minY, y); maxY = max(maxY, y)
            }
            return intArrayOf(
                floor(minX - 1f).toInt().coerceIn(0, baseWidth),
                floor(minY - 1f).toInt().coerceIn(0, baseHeight),
                ceil(maxX + 1f).toInt().coerceIn(0, baseWidth),
                ceil(maxY + 1f).toInt().coerceIn(0, baseHeight),
            )
        }
    }

    /** A spot on the photo, as fractions of its width and height, as a spot on the layer's own picture. */
    fun toLayer(
        transform: LayerTransform,
        baseWidth: Int,
        baseHeight: Int,
        srcWidth: Int,
        srcHeight: Int,
        x: Float,
        y: Float,
    ): MaskPoint {
        val m = Mapping(transform, baseWidth, baseHeight, srcWidth, srcHeight)
        val px = x * baseWidth
        val py = y * baseHeight
        return MaskPoint(m.u(px, py), m.v(px, py))
    }

    /** A spot on the layer's own picture as fractions of the photo's width and height. */
    fun toPhoto(
        transform: LayerTransform,
        baseWidth: Int,
        baseHeight: Int,
        srcWidth: Int,
        srcHeight: Int,
        u: Float,
        v: Float,
    ): Pair<Float, Float> {
        val m = Mapping(transform, baseWidth, baseHeight, srcWidth, srcHeight)
        return m.toPhotoX(u, v) / baseWidth to m.toPhotoY(u, v) / baseHeight
    }

    /**
     * What a pinch, twist and drag does to a layer. The gesture centre [pivotX]/[pivotY] (fractions of the
     * photo) stays under the fingers: the layer grows and turns about it, then moves by [panX]/[panY].
     *
     * @param zoom how much larger the layer gets (1 = no change)
     * @param rotation degrees clockwise
     */
    fun transformed(
        t: LayerTransform,
        baseWidth: Int,
        baseHeight: Int,
        pivotX: Float,
        pivotY: Float,
        panX: Float,
        panY: Float,
        zoom: Float,
        rotation: Float,
    ): LayerTransform {
        if (!zoom.isFinite() || zoom <= 0f) return t
        val scale = (t.scale * zoom).coerceIn(LayerTransform.MIN_SCALE, LayerTransform.MAX_SCALE)
        val effectiveZoom = scale / t.scale
        val rad = Math.toRadians((if (rotation.isFinite()) rotation else 0f).toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val ox = (t.cx - pivotX) * baseWidth
        val oy = (t.cy - pivotY) * baseHeight
        val nx = (ox * c - oy * s) * effectiveZoom
        val ny = (ox * s + oy * c) * effectiveZoom
        return LayerTransform.create(
            cx = pivotX + panX + nx / baseWidth,
            cy = pivotY + panY + ny / baseHeight,
            scale = scale,
            rotation = t.rotation + rotation,
            flipH = t.flipH,
            flipV = t.flipV,
        )
    }

    /** The shortest distance, in layer pixels, from a point of the layer to its edge; negative outside. */
    internal fun edgeDistance(u: Float, v: Float, layerWidth: Float, layerHeight: Float): Float =
        min(min(u * layerWidth, (1f - u) * layerWidth), min(v * layerHeight, (1f - v) * layerHeight))
}
