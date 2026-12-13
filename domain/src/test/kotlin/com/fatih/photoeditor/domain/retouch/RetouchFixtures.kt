package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.adjust.TestImages
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import kotlin.math.abs
import kotlin.math.max

/** Synthetic pictures and measurements for the retouching tests. */
object RetouchFixtures {

    val SKIN = TestImages.argb(224, 172, 150)
    val DARK_SKIN = TestImages.argb(141, 85, 56)
    val BLUE = TestImages.argb(60, 90, 200)

    /** The same pseudo random number in -1..1 for the same place and seed, whatever the picture size. */
    fun noise(x: Int, y: Int, seed: Int = 1): Float {
        var h = x * 73856093 xor y * 19349663 xor seed * 83492791
        h = h xor (h ushr 13)
        h *= 1274126177
        h = h xor (h ushr 16)
        return ((h and 0xFFFF) / 32767.5f) - 1f
    }

    fun surface(width: Int, height: Int, pixel: (Int, Int) -> Int): ArraySurface =
        ArraySurface(width, height, IntArray(width * height) { pixel(it % width, it / width) })

    /** [base] with brightness noise of +- [spread] levels on every channel at once. */
    fun noisy(base: Int, spread: Int, seed: Int = 1): (Int, Int) -> Int = { x, y ->
        val d = (noise(x, y, seed) * spread).toInt()
        TestImages.argb(
            (TestImages.red(base) + d).coerceIn(0, 255),
            (TestImages.green(base) + d).coerceIn(0, 255),
            (TestImages.blue(base) + d).coerceIn(0, 255),
        )
    }

    fun op(
        tool: RetouchTool,
        x: Float,
        y: Float,
        radius: Float = 0.1f,
        strength: Int = 100,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
    ): RetouchOp = RetouchOp.create(tool, listOf(RetouchPoint(x, y)), radius, strength, offsetX, offsetY)

    fun luma(s: ArraySurface, x: Int, y: Int): Double = TestImages.luma(s.pixels[y * s.width + x])

    /** Variance of the luma inside the disc of [radius] pixels around ([cx], [cy]). */
    fun lumaVariance(s: ArraySurface, cx: Int, cy: Int, radius: Int): Double {
        val values = ArrayList<Double>()
        for (y in max(0, cy - radius)..minOf(s.height - 1, cy + radius)) {
            for (x in max(0, cx - radius)..minOf(s.width - 1, cx + radius)) {
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= radius * radius) values += luma(s, x, y)
            }
        }
        val mean = values.average()
        return values.sumOf { (it - mean) * (it - mean) } / values.size
    }

    fun meanAbsDiff(a: IntArray, b: IntArray): Double {
        var sum = 0.0
        for (i in a.indices) {
            sum += abs(TestImages.red(a[i]) - TestImages.red(b[i])) +
                abs(TestImages.green(a[i]) - TestImages.green(b[i])) +
                abs(TestImages.blue(a[i]) - TestImages.blue(b[i]))
        }
        return sum / (3.0 * a.size)
    }

    fun maxChannelDiff(a: IntArray, b: IntArray): Int {
        var worst = 0
        for (i in a.indices) {
            worst = max(worst, abs(TestImages.red(a[i]) - TestImages.red(b[i])))
            worst = max(worst, abs(TestImages.green(a[i]) - TestImages.green(b[i])))
            worst = max(worst, abs(TestImages.blue(a[i]) - TestImages.blue(b[i])))
        }
        return worst
    }

    /** Average colour of a rectangle, as luma. */
    fun meanLuma(s: ArraySurface, left: Int, top: Int, right: Int, bottom: Int): Double {
        var sum = 0.0
        var n = 0
        for (y in top until bottom) for (x in left until right) { sum += luma(s, x, y); n++ }
        return sum / n
    }

    fun saturation(p: Int): Int =
        maxOf(TestImages.red(p), TestImages.green(p), TestImages.blue(p)) -
            minOf(TestImages.red(p), TestImages.green(p), TestImages.blue(p))

    /** Halves a picture by averaging 2x2 blocks. */
    fun halve(s: ArraySurface): ArraySurface {
        val w = s.width / 2
        val h = s.height / 2
        return surface(w, h) { x, y ->
            var r = 0; var g = 0; var b = 0
            for (dy in 0..1) for (dx in 0..1) {
                val p = s.pixels[(y * 2 + dy) * s.width + x * 2 + dx]
                r += TestImages.red(p); g += TestImages.green(p); b += TestImages.blue(p)
            }
            TestImages.argb((r + 2) / 4, (g + 2) / 4, (b + 2) / 4)
        }
    }
}
