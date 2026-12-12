package com.fatih.photoeditor.domain.adjust

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** Small synthetic pictures for the effect tests. All are opaque unless said otherwise. */
object TestImages {

    fun argb(r: Int, g: Int, b: Int, a: Int = 255): Int = (a shl 24) or (r shl 16) or (g shl 8) or b

    fun gray(width: Int, height: Int, level: Int): IntArray = IntArray(width * height) { argb(level, level, level) }

    /** A sky, a hill and some coloured things: smooth areas, edges and several hues. */
    fun scene(width: Int, height: Int): IntArray = IntArray(width * height) { i ->
        val x = i % width
        val y = i / width
        val fx = x / maxOf(1f, width - 1f)
        val fy = y / maxOf(1f, height - 1f)
        var r = 90 + (90 * (1f - fy)).toInt()
        var g = 140 + (70 * (1f - fy)).toInt()
        var b = 200 + (45 * (1f - fy)).toInt()
        if (fy > 0.62f - 0.12f * fx) { r = 70 + (40 * fx).toInt(); g = 120 + (30 * fy).toInt(); b = 60 }
        if (abs(fx - 0.28f) < 0.12f && abs(fy - 0.45f) < 0.15f) { r = 200; g = 60; b = 50 }
        if (sqrt((fx - 0.72f) * (fx - 0.72f) + (fy - 0.4f) * (fy - 0.4f)) < 0.1f) { r = 240; g = 210; b = 90 }
        argb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
    }

    /** Random grey values around [level], within +- [spread]; the same every time for a seed. */
    fun noisyGray(width: Int, height: Int, level: Int, spread: Int, seed: Int = 1): IntArray {
        val random = Random(seed)
        return IntArray(width * height) {
            val v = (level + random.nextInt(-spread, spread + 1)).coerceIn(0, 255)
            argb(v, v, v)
        }
    }

    /** Every channel and the alpha random: the harshest input for range and alpha checks. */
    fun random(width: Int, height: Int, seed: Int = 7): IntArray {
        val random = Random(seed)
        return IntArray(width * height) { random.nextInt() }
    }

    fun red(pixel: Int) = (pixel shr 16) and 0xFF
    fun green(pixel: Int) = (pixel shr 8) and 0xFF
    fun blue(pixel: Int) = pixel and 0xFF
    fun luma(pixel: Int): Double = 0.2126 * red(pixel) + 0.7152 * green(pixel) + 0.0722 * blue(pixel)

    fun meanLuma(pixels: IntArray): Double = pixels.map { luma(it) }.average()

    fun stdDev(pixels: IntArray): Double {
        val mean = meanLuma(pixels)
        return sqrt(pixels.map { (luma(it) - mean) * (luma(it) - mean) }.average())
    }

    /** Mean absolute difference of the luma of two pictures of the same size. */
    fun difference(a: IntArray, b: IntArray): Double {
        require(a.size == b.size)
        return a.indices.map { abs(luma(a[it]) - luma(b[it])) }.average()
    }

    /** Mean absolute difference over all three colour channels; sees colour shifts that keep the luma. */
    fun colourDifference(a: IntArray, b: IntArray): Double {
        require(a.size == b.size)
        var sum = 0L
        for (i in a.indices) {
            sum += abs(red(a[i]) - red(b[i])) + abs(green(a[i]) - green(b[i])) + abs(blue(a[i]) - blue(b[i]))
        }
        return sum / (3.0 * a.size)
    }
}
