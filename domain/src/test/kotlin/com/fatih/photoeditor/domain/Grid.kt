package com.fatih.photoeditor.domain

import com.fatih.photoeditor.domain.model.Orientation

/** A tiny labelled "image" used as an independent reference for geometry. */
data class Grid(val width: Int, val height: Int, val pixels: List<Int>) {
    operator fun get(x: Int, y: Int): Int = pixels[y * width + x]

    fun rotateRight(): Grid = build(height, width) { x, y -> this[y, height - 1 - x] }
    fun mirror(): Grid = build(width, height) { x, y -> this[width - 1 - x, y] }
    fun flipVertical(): Grid = build(width, height) { x, y -> this[x, height - 1 - y] }

    fun oriented(orientation: Orientation): Grid {
        var result = if (orientation.mirrored) mirror() else this
        repeat(orientation.quarterTurns) { result = result.rotateRight() }
        return result
    }

    companion object {
        fun build(width: Int, height: Int, pixel: (Int, Int) -> Int): Grid =
            Grid(width, height, List(width * height) { pixel(it % width, it / width) })

        fun numbered(width: Int, height: Int): Grid = build(width, height) { x, y -> y * width + x }

        val allOrientations: List<Orientation> =
            (0..3).flatMap { listOf(Orientation(it, false), Orientation(it, true)) }
    }
}
