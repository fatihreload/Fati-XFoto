package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.model.BlendMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The sixteen blend modes, as in the W3C "Compositing and Blending Level 1" specification. Colours are
 * 0..1 per channel. [blend] gives B(backdrop, source); mixing that with the backdrop by the layer's own
 * alpha is the compositor's job.
 */
internal object Blend {

    /** Writes the blended colour of [mode] for the backdrop (br, bg, bb) and source (sr, sg, sb) into [out]. */
    fun blend(
        mode: BlendMode,
        br: Float, bg: Float, bb: Float,
        sr: Float, sg: Float, sb: Float,
        out: FloatArray,
    ) {
        when (mode) {
            BlendMode.HUE -> {
                setSat(sr, sg, sb, sat(br, bg, bb), out)
                setLum(out[0], out[1], out[2], lum(br, bg, bb), out)
            }
            BlendMode.SATURATION -> {
                setSat(br, bg, bb, sat(sr, sg, sb), out)
                setLum(out[0], out[1], out[2], lum(br, bg, bb), out)
            }
            BlendMode.COLOR -> setLum(sr, sg, sb, lum(br, bg, bb), out)
            BlendMode.LUMINOSITY -> setLum(br, bg, bb, lum(sr, sg, sb), out)
            else -> {
                out[0] = separable(mode, br, sr)
                out[1] = separable(mode, bg, sg)
                out[2] = separable(mode, bb, sb)
            }
        }
    }

    /** One channel of a mode that treats the channels apart. */
    fun separable(mode: BlendMode, cb: Float, cs: Float): Float = when (mode) {
        BlendMode.NORMAL -> cs
        BlendMode.DARKEN -> min(cb, cs)
        BlendMode.MULTIPLY -> cb * cs
        BlendMode.COLOR_BURN -> when {
            cb >= 1f -> 1f
            cs <= 0f -> 0f
            else -> 1f - min(1f, (1f - cb) / cs)
        }
        BlendMode.LIGHTEN -> max(cb, cs)
        BlendMode.SCREEN -> cb + cs - cb * cs
        BlendMode.COLOR_DODGE -> when {
            cb <= 0f -> 0f
            cs >= 1f -> 1f
            else -> min(1f, cb / (1f - cs))
        }
        BlendMode.OVERLAY -> hardLight(cs, cb)
        BlendMode.SOFT_LIGHT -> softLight(cb, cs)
        BlendMode.HARD_LIGHT -> hardLight(cb, cs)
        BlendMode.DIFFERENCE -> abs(cb - cs)
        BlendMode.EXCLUSION -> cb + cs - 2f * cb * cs
        // The non-separable modes never come here.
        BlendMode.HUE, BlendMode.SATURATION, BlendMode.COLOR, BlendMode.LUMINOSITY -> cs
    }

    private fun hardLight(cb: Float, cs: Float): Float =
        if (cs <= 0.5f) cb * (2f * cs) else {
            val s = 2f * cs - 1f
            cb + s - cb * s
        }

    private fun softLight(cb: Float, cs: Float): Float =
        if (cs <= 0.5f) {
            cb - (1f - 2f * cs) * cb * (1f - cb)
        } else {
            val d = if (cb <= 0.25f) ((16f * cb - 12f) * cb + 4f) * cb else sqrt(cb)
            cb + (2f * cs - 1f) * (d - cb)
        }

    // ---- the modes that work on hue, saturation and luminosity ------------------------

    fun lum(r: Float, g: Float, b: Float): Float = 0.3f * r + 0.59f * g + 0.11f * b

    private fun sat(r: Float, g: Float, b: Float): Float = max(r, max(g, b)) - min(r, min(g, b))

    private fun setLum(r: Float, g: Float, b: Float, l: Float, out: FloatArray) {
        val d = l - lum(r, g, b)
        clipColor(r + d, g + d, b + d, out)
    }

    private fun clipColor(r: Float, g: Float, b: Float, out: FloatArray) {
        val l = lum(r, g, b)
        val n = min(r, min(g, b))
        val x = max(r, max(g, b))
        var cr = r
        var cg = g
        var cb = b
        if (n < 0f) {
            val k = l / (l - n)
            cr = l + (cr - l) * k
            cg = l + (cg - l) * k
            cb = l + (cb - l) * k
        }
        if (x > 1f) {
            val k = (1f - l) / (x - l)
            cr = l + (cr - l) * k
            cg = l + (cg - l) * k
            cb = l + (cb - l) * k
        }
        out[0] = cr
        out[1] = cg
        out[2] = cb
    }

    /** The colour with the same hue but the saturation [s]; grey stays grey. */
    private fun setSat(r: Float, g: Float, b: Float, s: Float, out: FloatArray) {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        if (maxC <= minC) {
            out[0] = 0f; out[1] = 0f; out[2] = 0f
            return
        }
        val range = maxC - minC
        out[0] = (r - minC) * s / range
        out[1] = (g - minC) * s / range
        out[2] = (b - minC) * s / range
    }
}
