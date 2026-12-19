package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.retouch.RetouchMath.pack
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Tools that move pixels (sculpting) or hide detail (face mosaic). */
internal object ShapeTools {

    /** Side of one mosaic block in pixels. */
    fun mosaicBlock(scale: Float, strength: Float): Int =
        max(3, (scale * 0.006f * (0.6f + 2.4f * strength)).roundToInt())

    /** How far a warp can pull pixels from, so the working copy needs this much margin. */
    fun warpHalo(brushRadius: Float): Int = ceil(brushRadius * 0.25f).toInt() + 3

    /** Margin for [push]: the pull is capped at 0.6 of the brush radius. */
    fun pushHalo(brushRadius: Float): Int = ceil(brushRadius * 0.6f).toInt() + 3

    /** Margin for [twirl]. */
    fun twirlHalo(brushRadius: Float): Int = ceil(brushRadius * 0.5f).toInt() + 3

    /** Replaces what is under the brush by a coarse mosaic, to hide a face. */
    fun hideFace(r: Region) {
        val block = mosaicBlock(r.scale, r.strength)
        val w = r.width
        val h = r.height
        var by = 0
        while (by < h) {
            val ey = min(h, by + block)
            var bx = 0
            while (bx < w) {
                val ex = min(w, bx + block)
                var covered = false
                var sr = 0L
                var sg = 0L
                var sb = 0L
                for (y in by until ey) for (x in bx until ex) {
                    val p = r.pixels[y * w + x]
                    sr += RetouchMath.red(p)
                    sg += RetouchMath.green(p)
                    sb += RetouchMath.blue(p)
                    if (r.cover[y * w + x] > 0f) covered = true
                }
                if (covered) {
                    val count = ((ey - by) * (ex - bx)).toFloat()
                    val mr = sr / count
                    val mg = sg / count
                    val mb = sb / count
                    for (y in by until ey) for (x in bx until ex) {
                        val i = y * w + x
                        val c = r.cover[i]
                        if (c <= 0f) continue
                        val p = r.pixels[i]
                        // The edge of the brush fades into the photo.
                        val k = RetouchMath.smoothstep(0f, 0.35f, c)
                        r.out[i] = pack(
                            p,
                            RetouchMath.red(p) + (mr - RetouchMath.red(p)) * k,
                            RetouchMath.green(p) + (mg - RetouchMath.green(p)) * k,
                            RetouchMath.blue(p) + (mb - RetouchMath.blue(p)) * k,
                        )
                    }
                }
                bx = ex
            }
            by = ey
        }
    }

    /**
     * Pinches ([shrink]) or bulges (not [shrink]) the picture around the stroke, like a liquify
     * brush: stronger in the middle, nothing at the edge. Use it to slim a jaw or arm, or to enlarge
     * eyes and lips.
     */
    fun warp(r: Region, shrink: Boolean) {
        val centers = r.centers ?: return
        val radius = r.brushRadius
        if (radius <= 0f || centers.isEmpty()) return
        val count = centers.size / 2
        val w = r.width
        val h = r.height
        val sign = if (shrink) 1f else -1f
        val maxPull = 0.5f * r.strength
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                if (r.cover[i] <= 0f) continue
                // The nearest stroke point decides how this pixel moves.
                var best = Float.MAX_VALUE
                var cx = 0f
                var cy = 0f
                for (k in 0 until count) {
                    val dx = x - centers[2 * k]
                    val dy = y - centers[2 * k + 1]
                    val d = dx * dx + dy * dy
                    if (d < best) {
                        best = d
                        cx = centers[2 * k]
                        cy = centers[2 * k + 1]
                    }
                }
                val dist = sqrt(best)
                if (dist >= radius) continue
                val t = 1f - dist / radius
                val f = maxPull * t * t * sign
                // Looking further from the centre pulls the picture in; closer pushes it out.
                val sx = cx + (x - cx) * (1f + f)
                val sy = cy + (y - cy) * (1f + f)
                r.out[i] = (r.pixels[i] and RetouchMath.ALPHA_MASK) or (sample(r.pixels, w, h, sx, sy) and 0xFFFFFF)
            }
        }
    }

    /**
     * Drags the picture along the stroke, like the finger of a liquify tool: what lies under the
     * brush follows the direction the brush moved, most at the middle of the line and not at all at
     * its edge. A single tap has no direction and changes nothing.
     */
    fun push(r: Region) {
        val centers = r.centers ?: return
        val radius = r.brushRadius
        val count = centers.size / 2
        if (radius <= 0f || count < 2) return
        val w = r.width
        val h = r.height
        val cap = 0.6f * radius
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                if (r.cover[i] <= 0f) continue
                var mx = 0f
                var my = 0f
                for (k in 0 until count - 1) {
                    val ax = centers[2 * k]
                    val ay = centers[2 * k + 1]
                    val vx = centers[2 * k + 2] - ax
                    val vy = centers[2 * k + 3] - ay
                    val len2 = vx * vx + vy * vy
                    if (len2 <= 0f) continue
                    val t = (((x - ax) * vx + (y - ay) * vy) / len2).coerceIn(0f, 1f)
                    val dx = x - (ax + t * vx)
                    val dy = y - (ay + t * vy)
                    val dist = sqrt(dx * dx + dy * dy)
                    if (dist >= radius) continue
                    val f = 1f - dist / radius
                    val wgt = f * f * r.strength
                    mx += vx * wgt
                    my += vy * wgt
                }
                val mag = sqrt(mx * mx + my * my)
                if (mag < 0.01f) continue
                if (mag > cap) {
                    mx *= cap / mag
                    my *= cap / mag
                }
                // The picture moves with the brush, so each pixel shows what was behind it.
                r.out[i] = (r.pixels[i] and RetouchMath.ALPHA_MASK) or
                    (sample(r.pixels, w, h, x - mx, y - my) and 0xFFFFFF)
            }
        }
    }

    /**
     * Turns the picture around the stroke points like a whirlpool, clockwise or not, most at the
     * middle and not at all at the edge of the brush.
     */
    fun twirl(r: Region, clockwise: Boolean) {
        val centers = r.centers ?: return
        val radius = r.brushRadius
        if (radius <= 0f || centers.isEmpty()) return
        val count = centers.size / 2
        val w = r.width
        val h = r.height
        val turn = if (clockwise) 1f else -1f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                if (r.cover[i] <= 0f) continue
                var best = Float.MAX_VALUE
                var cx = 0f
                var cy = 0f
                for (k in 0 until count) {
                    val dx = x - centers[2 * k]
                    val dy = y - centers[2 * k + 1]
                    val d = dx * dx + dy * dy
                    if (d < best) {
                        best = d
                        cx = centers[2 * k]
                        cy = centers[2 * k + 1]
                    }
                }
                val dist = sqrt(best)
                if (dist >= radius || dist < 0.001f) continue
                val t = 1f - dist / radius
                val angle = turn * r.strength * 1.5f * t * t
                val cos = kotlin.math.cos(angle)
                val sin = kotlin.math.sin(angle)
                val dx = x - cx
                val dy = y - cy
                // On a screen (y down) a turn clockwise shows what lay a little counter-clockwise.
                val sx = cx + dx * cos + dy * sin
                val sy = cy - dx * sin + dy * cos
                r.out[i] = (r.pixels[i] and RetouchMath.ALPHA_MASK) or
                    (sample(r.pixels, w, h, sx, sy) and 0xFFFFFF)
            }
        }
    }

    private fun sample(pixels: IntArray, w: Int, h: Int, fx: Float, fy: Float): Int {
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = fx - x0
        val ty = fy - y0
        val xa = x0.coerceIn(0, w - 1)
        val xb = (x0 + 1).coerceIn(0, w - 1)
        val ya = y0.coerceIn(0, h - 1)
        val yb = (y0 + 1).coerceIn(0, h - 1)
        val a = pixels[ya * w + xa]
        val b = pixels[ya * w + xb]
        val c = pixels[yb * w + xa]
        val d = pixels[yb * w + xb]
        var result = 0
        for (shift in intArrayOf(24, 16, 8, 0)) {
            val top = ((a shr shift) and 0xFF) * (1f - tx) + ((b shr shift) and 0xFF) * tx
            val bottom = ((c shr shift) and 0xFF) * (1f - tx) + ((d shr shift) and 0xFF) * tx
            result = result or (RetouchMath.clamp255(top * (1f - ty) + bottom * ty) shl shift)
        }
        return result
    }
}
