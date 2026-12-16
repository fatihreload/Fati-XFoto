package com.fatih.photoeditor.domain.design

import kotlin.math.max
import kotlin.math.min

/**
 * A vector outline that does not depend on any graphics library, so the same shapes can be drawn by
 * Android's canvas in the app and by plain Java code in the tests. The numbers are in whatever space the
 * maker chose; the draw operation that carries the path says how to place it.
 *
 * @property verbs one of [MOVE], [LINE], [QUAD], [CUBIC], [CLOSE] per step
 * @property coords the points of those steps, x then y: 2 for a move or a line, 4 for a quad, 6 for a cubic
 * @property evenOdd with two outlines inside each other, the inner one is a hole
 */
class PathData(val verbs: ByteArray, val coords: FloatArray, val evenOdd: Boolean = false) {

    val isEmpty: Boolean get() = verbs.isEmpty()

    /** The box round all points as left, top, right, bottom (control points included), or null when empty. */
    fun bounds(): FloatArray? {
        if (coords.size < 2) return null
        var l = coords[0]
        var t = coords[1]
        var r = l
        var b = t
        var i = 0
        while (i < coords.size) {
            l = min(l, coords[i]); r = max(r, coords[i])
            t = min(t, coords[i + 1]); b = max(b, coords[i + 1])
            i += 2
        }
        return floatArrayOf(l, t, r, b)
    }

    /** The same outline moved and scaled: x * [sx] + [dx], y * [sy] + [dy]. */
    fun transformed(sx: Float, sy: Float, dx: Float, dy: Float): PathData {
        val moved = FloatArray(coords.size) { i -> if (i % 2 == 0) coords[i] * sx + dx else coords[i] * sy + dy }
        return PathData(verbs, moved, evenOdd)
    }

    companion object {
        const val MOVE: Byte = 0
        const val LINE: Byte = 1
        const val QUAD: Byte = 2
        const val CUBIC: Byte = 3
        const val CLOSE: Byte = 4

        /** How many numbers a step takes. */
        fun arity(verb: Byte): Int = when (verb) {
            MOVE, LINE -> 2
            QUAD -> 4
            CUBIC -> 6
            else -> 0
        }
    }
}

class PathBuilder {
    private var verbs = ByteArray(16)
    private var verbCount = 0
    private var coords = FloatArray(32)
    private var coordCount = 0

    private fun verb(v: Byte) {
        if (verbCount == verbs.size) verbs = verbs.copyOf(verbs.size * 2)
        verbs[verbCount++] = v
    }

    private fun coord(vararg values: Float) {
        if (coordCount + values.size > coords.size) coords = coords.copyOf(max(coords.size * 2, coordCount + values.size))
        for (value in values) coords[coordCount++] = value
    }

    fun moveTo(x: Float, y: Float): PathBuilder { verb(PathData.MOVE); coord(x, y); return this }
    fun lineTo(x: Float, y: Float): PathBuilder { verb(PathData.LINE); coord(x, y); return this }
    fun quadTo(cx: Float, cy: Float, x: Float, y: Float): PathBuilder { verb(PathData.QUAD); coord(cx, cy, x, y); return this }
    fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float): PathBuilder {
        verb(PathData.CUBIC); coord(c1x, c1y, c2x, c2y, x, y); return this
    }

    fun close(): PathBuilder { verb(PathData.CLOSE); return this }

    fun rect(l: Float, t: Float, r: Float, b: Float): PathBuilder =
        moveTo(l, t).lineTo(r, t).lineTo(r, b).lineTo(l, b).close()

    /** A rectangle with round corners of radius [radius] (limited to half the shorter side). */
    fun roundRect(l: Float, t: Float, r: Float, b: Float, radius: Float): PathBuilder {
        val rad = min(radius, min((r - l) / 2f, (b - t) / 2f)).coerceAtLeast(0f)
        if (rad <= 0.0001f) return rect(l, t, r, b)
        val k = rad * (1f - KAPPA)
        moveTo(l + rad, t)
        lineTo(r - rad, t)
        cubicTo(r - k, t, r, t + k, r, t + rad)
        lineTo(r, b - rad)
        cubicTo(r, b - k, r - k, b, r - rad, b)
        lineTo(l + rad, b)
        cubicTo(l + k, b, l, b - k, l, b - rad)
        lineTo(l, t + rad)
        cubicTo(l, t + k, l + k, t, l + rad, t)
        return close()
    }

    fun oval(cx: Float, cy: Float, rx: Float, ry: Float): PathBuilder {
        val kx = rx * KAPPA
        val ky = ry * KAPPA
        moveTo(cx + rx, cy)
        cubicTo(cx + rx, cy + ky, cx + kx, cy + ry, cx, cy + ry)
        cubicTo(cx - kx, cy + ry, cx - rx, cy + ky, cx - rx, cy)
        cubicTo(cx - rx, cy - ky, cx - kx, cy - ry, cx, cy - ry)
        cubicTo(cx + kx, cy - ry, cx + rx, cy - ky, cx + rx, cy)
        return close()
    }

    fun polygon(vararg xy: Float): PathBuilder {
        require(xy.size >= 6 && xy.size % 2 == 0) { "A polygon needs at least three points" }
        moveTo(xy[0], xy[1])
        var i = 2
        while (i < xy.size) { lineTo(xy[i], xy[i + 1]); i += 2 }
        return close()
    }

    fun build(evenOdd: Boolean = false): PathData =
        PathData(verbs.copyOf(verbCount), coords.copyOf(coordCount), evenOdd)

    companion object {
        /** The distance of a cubic control point that makes a quarter circle. */
        const val KAPPA = 0.5522847f
    }
}

/**
 * Reads the small path language the sticker art is written in. Numbers and letters are separated by
 * spaces; every command uses absolute positions:
 *
 *  - `M x y`, `L x y`, `H x`, `V y`, `Q cx cy x y`, `C c1x c1y c2x c2y x y`, `Z`
 *  - `O cx cy r` a circle, `E cx cy rx ry` an ellipse, `R x y w h r` a rounded rectangle
 *
 * `H` and `V` need the point before them, so they follow a move or a line. Anything else is an error,
 * reported as null.
 */
object PathParser {

    fun parse(text: String, evenOdd: Boolean = false): PathData? {
        val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val b = PathBuilder()
        var i = 0
        var x = 0f
        var y = 0f
        var started = false

        fun number(offset: Int): Float? = tokens.getOrNull(i + offset)?.toFloatOrNull()?.takeIf { it.isFinite() }

        while (i < tokens.size) {
            val command = tokens[i]
            if (command.length != 1) return null
            when (command[0]) {
                'M' -> {
                    val nx = number(1) ?: return null; val ny = number(2) ?: return null
                    b.moveTo(nx, ny); x = nx; y = ny; started = true; i += 3
                }
                'L' -> {
                    if (!started) return null
                    val nx = number(1) ?: return null; val ny = number(2) ?: return null
                    b.lineTo(nx, ny); x = nx; y = ny; i += 3
                }
                'H' -> {
                    if (!started) return null
                    val nx = number(1) ?: return null
                    b.lineTo(nx, y); x = nx; i += 2
                }
                'V' -> {
                    if (!started) return null
                    val ny = number(1) ?: return null
                    b.lineTo(x, ny); y = ny; i += 2
                }
                'Q' -> {
                    if (!started) return null
                    val v = (1..4).map { number(it) ?: return null }
                    b.quadTo(v[0], v[1], v[2], v[3]); x = v[2]; y = v[3]; i += 5
                }
                'C' -> {
                    if (!started) return null
                    val v = (1..6).map { number(it) ?: return null }
                    b.cubicTo(v[0], v[1], v[2], v[3], v[4], v[5]); x = v[4]; y = v[5]; i += 7
                }
                'Z' -> {
                    if (!started) return null
                    b.close(); i += 1
                }
                'O' -> {
                    val v = (1..3).map { number(it) ?: return null }
                    if (v[2] <= 0f) return null
                    b.oval(v[0], v[1], v[2], v[2]); started = true; x = v[0] + v[2]; y = v[1]; i += 4
                }
                'E' -> {
                    val v = (1..4).map { number(it) ?: return null }
                    if (v[2] <= 0f || v[3] <= 0f) return null
                    b.oval(v[0], v[1], v[2], v[3]); started = true; x = v[0] + v[2]; y = v[1]; i += 5
                }
                'R' -> {
                    val v = (1..5).map { number(it) ?: return null }
                    if (v[2] <= 0f || v[3] <= 0f) return null
                    b.roundRect(v[0], v[1], v[0] + v[2], v[1] + v[3], v[4]); started = true; x = v[0]; y = v[1]; i += 6
                }
                else -> return null
            }
        }
        return b.build(evenOdd)
    }
}
