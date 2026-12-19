package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.geometry.Affine
import com.fatih.photoeditor.domain.model.Overlay
import com.fatih.photoeditor.domain.model.OverlayKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Turns an [Overlay] into the draw operations of a picture [width] by [height]: flakes, drops, hearts and so
 * on, all as filled or stroked paths, so the preview and the export play the very same operations (see
 * DesignScene). Everything is placed as a fraction of the picture and sized as a fraction of its long side,
 * and chosen by the overlay's seed alone, so a small preview and the full-size export show the same scene.
 */
object OverlayScene {

    private const val MAX_PARTICLES = 700

    fun build(overlay: Overlay, width: Int, height: Int): List<DrawOp> {
        val kind = overlay.kind ?: return emptyList()
        if (width <= 0 || height <= 0) return emptyList()
        val amount = overlay.amount.coerceIn(Overlay.MIN_AMOUNT, Overlay.MAX_AMOUNT)
        val b = Builder(width.toFloat(), height.toFloat(), amount, Random(overlay.seed * 31 + kind.ordinal))
        when (kind) {
            OverlayKind.SNOW -> b.snow(heavy = false)
            OverlayKind.BLIZZARD -> b.snow(heavy = true)
            OverlayKind.RAIN -> b.rain(storm = false)
            OverlayKind.STORM -> b.rain(storm = true)
            OverlayKind.FIREFLIES -> b.fireflies()
            OverlayKind.SPARKLE -> b.sparkle()
            OverlayKind.BOKEH -> b.bokeh()
            OverlayKind.HEARTS -> b.hearts()
            OverlayKind.CONFETTI -> b.confetti()
            OverlayKind.PETALS -> b.petals()
            OverlayKind.LEAVES -> b.leaves()
            OverlayKind.BUBBLES -> b.bubbles()
            OverlayKind.DUST -> b.dust()
            OverlayKind.FOG -> b.fog()
        }
        return b.ops
    }

    // ---- Shapes, drawn in a unit box around the origin ------------------------------------------

    private val CIRCLE: PathData = PathBuilder().oval(0f, 0f, 1f, 1f).build()
    private val SQUARE: PathData = PathBuilder().rect(0f, 0f, 1f, 1f).build()
    private val CONFETTI_PIECE: PathData = PathBuilder().rect(-1f, -0.5f, 1f, 0.5f).build()

    private val STAR4: PathData = run {
        val xy = FloatArray(16)
        for (i in 0 until 8) {
            val radius = if (i % 2 == 0) 1f else 0.26f
            val angle = -PI / 2 + i * PI / 4
            xy[i * 2] = (radius * cos(angle)).toFloat()
            xy[i * 2 + 1] = (radius * sin(angle)).toFloat()
        }
        PathBuilder().polygon(*xy).build()
    }

    private val HEART: PathData = PathBuilder()
        .moveTo(0f, 0.9f)
        .cubicTo(-0.9f, 0.3f, -1.1f, -0.2f, -1.0f, -0.45f)
        .cubicTo(-0.9f, -0.9f, -0.3f, -1.0f, 0f, -0.5f)
        .cubicTo(0.3f, -1.0f, 0.9f, -0.9f, 1.0f, -0.45f)
        .cubicTo(1.1f, -0.2f, 0.9f, 0.3f, 0f, 0.9f)
        .close()
        .build()

    private val PETAL: PathData = PathBuilder()
        .moveTo(0f, 1f)
        .cubicTo(-0.9f, 0.4f, -0.8f, -0.6f, -0.2f, -1f)
        .lineTo(0f, -0.7f)
        .lineTo(0.2f, -1f)
        .cubicTo(0.8f, -0.6f, 0.9f, 0.4f, 0f, 1f)
        .close()
        .build()

    private val LEAF: PathData = PathBuilder()
        .moveTo(0f, -1f)
        .cubicTo(0.9f, -0.4f, 0.9f, 0.5f, 0f, 1f)
        .cubicTo(-0.9f, 0.5f, -0.9f, -0.4f, 0f, -1f)
        .close()
        .build()

    /** Three lines crossing in the middle: the arms of a snow crystal. */
    private val CRYSTAL: PathData = run {
        val b = PathBuilder()
        for (i in 0 until 3) {
            val angle = i * PI / 3
            val x = cos(angle).toFloat()
            val y = sin(angle).toFloat()
            b.moveTo(-x, -y).lineTo(x, y)
        }
        b.build()
    }

    private fun rgb(value: Int): Int = (0xFF shl 24) or value

    private class Builder(val w: Float, val h: Float, val amount: Int, val rnd: Random) {
        val ops = ArrayList<DrawOp>()
        val long = max(w, h)

        fun between(from: Float, to: Float): Float = from + (to - from) * rnd.nextFloat()
        fun x(): Float = rnd.nextFloat() * w
        fun y(): Float = rnd.nextFloat() * h
        fun pick(colors: IntArray): Int = colors[rnd.nextInt(colors.size)]

        /** How many particles: [base] at the middle of the slider, twice as many at the top. */
        fun count(base: Int): Int = (base * amount / 50f).roundToInt().coerceIn(1, MAX_PARTICLES)

        fun place(cx: Float, cy: Float, sx: Float, sy: Float, angle: Float): Affine {
            val c = cos(angle)
            val s = sin(angle)
            return Affine(c * sx, -s * sy, cx, s * sx, c * sy, cy)
        }

        fun add(
            path: PathData,
            cx: Float,
            cy: Float,
            sx: Float,
            sy: Float,
            angle: Float,
            fill: Int?,
            opacity: Float,
            stroke: Int? = null,
            strokeWidth: Float = 0f,
        ) {
            ops += PathOp(
                transform = place(cx, cy, sx, sy, angle),
                opacity = opacity.coerceIn(0f, 1f),
                path = path,
                fill = fill,
                stroke = stroke,
                strokeWidth = strokeWidth,
            )
        }

        /** A round dot with a soft rim: a few circles on top of each other, fainter the wider they are. */
        fun softDot(cx: Float, cy: Float, r: Float, color: Int, opacity: Float, layers: Int = 3) {
            for (i in 0 until layers) {
                val grow = 1f + (layers - 1 - i) * 0.9f
                val strength = 0.2f + 0.8f * i / (layers - 1).coerceAtLeast(1)
                add(CIRCLE, cx, cy, r * grow, r * grow, 0f, color, opacity * strength)
            }
        }

        fun tint(color: Int, opacity: Float) {
            add(SQUARE, 0f, 0f, w, h, 0f, color, opacity)
        }

        // -- Kinds ---------------------------------------------------------------------------------

        fun snow(heavy: Boolean) {
            val white = rgb(0xFFFFFF)
            val n = count(if (heavy) 300 else 150)
            repeat(n) {
                val depth = rnd.nextFloat() // 0 far, 1 near
                val r = long * between(0.0016f, 0.0035f + 0.006f * depth * depth)
                val opacity = 0.45f + 0.5f * depth
                val cx = x()
                val cy = y()
                when {
                    heavy && rnd.nextFloat() < 0.6f ->
                        // Wind-blown flakes are short streaks.
                        add(CIRCLE, cx, cy, r * 0.8f, r * 3f, -0.9f, white, opacity)
                    !heavy && rnd.nextFloat() < 0.12f && r > long * 0.003f ->
                        add(
                            CRYSTAL, cx, cy, r * 2.2f, r * 2.2f, between(0f, 3f), null, opacity,
                            stroke = white, strokeWidth = 0.22f,
                        )
                    else -> softDot(cx, cy, r, white, opacity)
                }
            }
            if (heavy) tint(rgb(0xE8EEF5), 0.10f * amount / 100f)
        }

        fun rain(storm: Boolean) {
            tint(rgb(0x1F2F40), (if (storm) 0.26f else 0.14f) * amount / 100f)
            val n = count(if (storm) 320 else 150)
            val tilt = if (storm) 0.42f else 0.2f
            repeat(n) {
                val depth = rnd.nextFloat()
                val length = long * between(0.02f, if (storm) 0.07f else 0.05f) * (0.6f + 0.6f * depth)
                val thickness = long * between(0.0006f, 0.0013f) * (0.7f + 0.6f * depth)
                add(
                    CIRCLE, x(), y(), thickness, length / 2f, tilt, rgb(0xDCE8F5),
                    (if (storm) 0.3f else 0.25f) + 0.35f * depth,
                )
            }
        }

        fun fireflies() {
            val colors = intArrayOf(rgb(0xFFF59D), rgb(0xE6FF8A), rgb(0xFFE082))
            repeat(count(34)) {
                val r = long * between(0.0025f, 0.007f)
                softDot(x(), y(), r, pick(colors), between(0.55f, 0.95f), layers = 4)
            }
        }

        fun sparkle() {
            val colors = intArrayOf(rgb(0xFFFFFF), rgb(0xFFF4C2), rgb(0xFFE9A8), rgb(0xE8F0FF))
            repeat(count(46)) {
                val r = long * between(0.004f, 0.016f)
                val cx = x()
                val cy = y()
                val color = pick(colors)
                // A faint halo under the four-pointed star makes it glint.
                add(CIRCLE, cx, cy, r * 1.1f, r * 1.1f, 0f, color, 0.18f)
                add(STAR4, cx, cy, r, r, between(-0.3f, 0.3f), color, between(0.75f, 1f))
            }
            repeat(count(40)) {
                add(CIRCLE, x(), y(), long * 0.0012f, long * 0.0012f, 0f, rgb(0xFFFFFF), between(0.5f, 0.95f))
            }
        }

        fun bokeh() {
            val colors = intArrayOf(rgb(0xFFFFFF), rgb(0xFFE9B0), rgb(0xFFC9DE), rgb(0xBFE3FF))
            repeat(count(26)) {
                val r = long * between(0.014f, 0.06f)
                val color = pick(colors)
                val cx = x()
                val cy = y()
                add(
                    CIRCLE, cx, cy, r, r, 0f, color, between(0.10f, 0.24f),
                    stroke = color, strokeWidth = 0.05f,
                )
            }
        }

        fun hearts() {
            val colors = intArrayOf(rgb(0xFF4D79), rgb(0xFF8FAF), rgb(0xFFB3C7), rgb(0xE5254F), rgb(0xFFFFFF))
            repeat(count(30)) {
                val r = long * between(0.01f, 0.034f)
                add(HEART, x(), y(), r, r, between(-0.5f, 0.5f), pick(colors), between(0.55f, 0.95f))
            }
        }

        fun confetti() {
            val colors = intArrayOf(
                rgb(0xFF5252), rgb(0xFFD740), rgb(0x40C4FF), rgb(0x69F0AE), rgb(0xE040FB), rgb(0xFF9100),
            )
            repeat(count(100)) {
                val r = long * between(0.005f, 0.0125f)
                add(CONFETTI_PIECE, x(), y(), r, r, between(0f, 6.28f), pick(colors), between(0.8f, 1f))
            }
        }

        fun petals() {
            val colors = intArrayOf(rgb(0xFFC1D6), rgb(0xFFDCE8), rgb(0xFFADC9), rgb(0xFFEBF2))
            repeat(count(50)) {
                val r = long * between(0.01f, 0.024f)
                add(PETAL, x(), y(), r * 0.65f, r, between(0f, 6.28f), pick(colors), between(0.7f, 0.95f))
            }
        }

        fun leaves() {
            val colors = intArrayOf(rgb(0xE65100), rgb(0xFF8F00), rgb(0xBF360C), rgb(0xF9A825), rgb(0x8D6E63))
            repeat(count(40)) {
                val r = long * between(0.014f, 0.034f)
                add(LEAF, x(), y(), r * 0.55f, r, between(0f, 6.28f), pick(colors), between(0.75f, 0.97f))
            }
        }

        fun bubbles() {
            val white = rgb(0xFFFFFF)
            repeat(count(34)) {
                val r = long * between(0.01f, 0.05f)
                val cx = x()
                val cy = y()
                add(CIRCLE, cx, cy, r, r, 0f, white, 0.12f, stroke = white, strokeWidth = 0.06f)
                // The glint on the upper left of the bubble.
                add(CIRCLE, cx - r * 0.38f, cy - r * 0.4f, r * 0.2f, r * 0.12f, -0.7f, white, 0.75f)
            }
        }

        fun dust() {
            val colors = intArrayOf(rgb(0xFFE08A), rgb(0xFFF1B8), rgb(0xFFFFFF))
            repeat(count(110)) {
                val r = long * between(0.001f, 0.004f)
                val color = pick(colors)
                if (rnd.nextFloat() < 0.2f) {
                    softDot(x(), y(), r * 1.6f, color, between(0.4f, 0.8f))
                } else {
                    add(CIRCLE, x(), y(), r, r, 0f, color, between(0.35f, 0.9f))
                }
            }
        }

        fun fog() {
            val perLayer = (0.04f + 0.07f * amount / 100f)
            repeat(14) {
                val r = long * between(0.12f, 0.3f)
                val cx = x()
                // Mist lies low: most of it in the lower half of the picture.
                val cy = h * (0.4f + 0.6f * rnd.nextFloat())
                for (i in 0 until 5) {
                    val shrink = 1f - 0.17f * i
                    add(CIRCLE, cx, cy, r * shrink, r * shrink * 0.55f, 0f, rgb(0xEFF3F7), perLayer * 0.55f)
                }
            }
        }
    }
}
