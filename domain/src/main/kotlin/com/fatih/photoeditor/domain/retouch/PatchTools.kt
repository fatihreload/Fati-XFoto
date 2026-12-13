package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.retouch.RetouchMath.lerp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/** The tools that copy pixels from somewhere else: the clone stamp and the healing family. */
internal object PatchTools {

    /** The cell size of the coarse grid the healing blend is solved on, for a brush area of [extent] pixels. */
    fun healCell(extent: Int): Int = max(1, ceil(extent / 32f).toInt())

    fun healHalo(extent: Int): Int = 3 * healCell(extent) + 2

    /** Clone stamp: the pixels from the source, as they are, faded by strength and the brush edge. */
    fun clone(r: Region) {
        val src = checkNotNull(r.source) { "The clone stamp needs a source" }
        for (i in 0 until r.width * r.height) {
            val a = r.cover[i] * r.strength
            if (a <= 0f) continue
            val p = r.pixels[i]
            val s = src[i]
            r.out[i] = RetouchMath.pack(
                p,
                lerp(RetouchMath.red(p).toFloat(), RetouchMath.red(s).toFloat(), a),
                lerp(RetouchMath.green(p).toFloat(), RetouchMath.green(s).toFloat(), a),
                lerp(RetouchMath.blue(p).toFloat(), RetouchMath.blue(s).toFloat(), a),
            )
        }
    }

    /**
     * Healing: the source pixels give the texture, and a smooth correction makes their colour and
     * brightness agree with what surrounds the brushed area, so there is no visible seam. The
     * correction is the difference between the photo and the source just outside the brush,
     * spread over the inside like a stretched sheet (solved on a coarse grid).
     */
    fun heal(r: Region) {
        val src = checkNotNull(r.source) { "Healing needs a source" }
        val w = r.width
        val h = r.height
        val cell = healCell(max(w, h))
        val gw = (w + cell - 1) / cell
        val gh = (h + cell - 1) / cell
        val cells = gw * gh
        val sum = FloatArray(cells * 3)
        val count = IntArray(cells)
        for (y in 0 until h) {
            val cy = y / cell
            for (x in 0 until w) {
                val i = y * w + x
                if (r.cover[i] > 0f) continue
                val p = r.pixels[i]
                val s = src[i]
                val c = cy * gw + x / cell
                sum[c * 3] += (RetouchMath.red(p) - RetouchMath.red(s)).toFloat()
                sum[c * 3 + 1] += (RetouchMath.green(p) - RetouchMath.green(s)).toFloat()
                sum[c * 3 + 2] += (RetouchMath.blue(p) - RetouchMath.blue(s)).toFloat()
                count[c]++
            }
        }
        val value = FloatArray(cells * 3)
        val known = BooleanArray(cells)
        var knownCount = 0
        val mean = FloatArray(3)
        for (c in 0 until cells) {
            if (count[c] > 0) {
                known[c] = true
                knownCount++
                for (k in 0..2) {
                    value[c * 3 + k] = sum[c * 3 + k] / count[c]
                    mean[k] += value[c * 3 + k]
                }
            }
        }
        if (knownCount > 0) {
            for (k in 0..2) mean[k] /= knownCount
            for (c in 0 until cells) if (!known[c]) for (k in 0..2) value[c * 3 + k] = mean[k]
            relax(value, known, gw, gh)
        }

        for (y in 0 until h) {
            val v = ((y + 0.5f) / cell - 0.5f).coerceIn(0f, gh - 1f)
            val v0 = floor(v).toInt().coerceAtMost(gh - 1)
            val v1 = (v0 + 1).coerceAtMost(gh - 1)
            val fv = v - v0
            for (x in 0 until w) {
                val i = y * w + x
                val a = r.cover[i] * r.strength
                if (a <= 0f) continue
                val u = ((x + 0.5f) / cell - 0.5f).coerceIn(0f, gw - 1f)
                val u0 = floor(u).toInt().coerceAtMost(gw - 1)
                val u1 = (u0 + 1).coerceAtMost(gw - 1)
                val fu = u - u0
                val p = r.pixels[i]
                val s = src[i]
                val nr = RetouchMath.red(s) + bilinear(value, gw, u0, u1, v0, v1, fu, fv, 0)
                val ng = RetouchMath.green(s) + bilinear(value, gw, u0, u1, v0, v1, fu, fv, 1)
                val nb = RetouchMath.blue(s) + bilinear(value, gw, u0, u1, v0, v1, fu, fv, 2)
                r.out[i] = RetouchMath.pack(
                    p,
                    lerp(RetouchMath.red(p).toFloat(), nr, a),
                    lerp(RetouchMath.green(p).toFloat(), ng, a),
                    lerp(RetouchMath.blue(p).toFloat(), nb, a),
                )
            }
        }
    }

    private fun bilinear(v: FloatArray, gw: Int, u0: Int, u1: Int, v0: Int, v1: Int, fu: Float, fv: Float, k: Int): Float {
        val a = v[(v0 * gw + u0) * 3 + k]
        val b = v[(v0 * gw + u1) * 3 + k]
        val c = v[(v1 * gw + u0) * 3 + k]
        val d = v[(v1 * gw + u1) * 3 + k]
        return lerp(lerp(a, b, fu), lerp(c, d, fu), fv)
    }

    /** Gauss-Seidel: every unknown cell becomes the mean of its neighbours, the known ones stay put. */
    private fun relax(value: FloatArray, known: BooleanArray, gw: Int, gh: Int) {
        repeat(max(60, 6 * max(gw, gh))) {
            var change = 0f
            for (y in 0 until gh) {
                for (x in 0 until gw) {
                    val c = y * gw + x
                    if (known[c]) continue
                    var n = 0
                    var a = 0f
                    var b = 0f
                    var d = 0f
                    if (x > 0) { val o = c - 1; a += value[o * 3]; b += value[o * 3 + 1]; d += value[o * 3 + 2]; n++ }
                    if (x < gw - 1) { val o = c + 1; a += value[o * 3]; b += value[o * 3 + 1]; d += value[o * 3 + 2]; n++ }
                    if (y > 0) { val o = c - gw; a += value[o * 3]; b += value[o * 3 + 1]; d += value[o * 3 + 2]; n++ }
                    if (y < gh - 1) { val o = c + gw; a += value[o * 3]; b += value[o * 3 + 1]; d += value[o * 3 + 2]; n++ }
                    if (n == 0) continue
                    val na = a / n
                    val nb = b / n
                    val nd = d / n
                    change = max(change, max(kotlin.math.abs(na - value[c * 3]), max(kotlin.math.abs(nb - value[c * 3 + 1]), kotlin.math.abs(nd - value[c * 3 + 2]))))
                    value[c * 3] = na
                    value[c * 3 + 1] = nb
                    value[c * 3 + 2] = nd
                }
            }
            if (change < 0.02f) return
        }
    }
}
