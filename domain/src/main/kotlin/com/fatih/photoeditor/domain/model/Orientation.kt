package com.fatih.photoeditor.domain.model

/**
 * One of the eight ways a picture can be turned and mirrored.
 *
 * Semantics: first mirror horizontally (when [mirrored]), then rotate clockwise by
 * [quarterTurns] x 90 degrees. Keeping this canonical form means any sequence of
 * rotate/flip actions collapses into one value, so pixels are only resampled once.
 */
data class Orientation(val quarterTurns: Int = 0, val mirrored: Boolean = false) {

    init {
        require(quarterTurns in 0..3) { "quarterTurns must be in 0..3, was $quarterTurns" }
    }

    val isIdentity: Boolean get() = quarterTurns == 0 && !mirrored

    /** True when width and height trade places. */
    val swapsAxes: Boolean get() = quarterTurns % 2 == 1

    /** The orientation equal to applying this one and then [next]. */
    fun then(next: Orientation): Orientation {
        val turns = if (next.mirrored) {
            next.quarterTurns - quarterTurns
        } else {
            next.quarterTurns + quarterTurns
        }
        return Orientation(((turns % 4) + 4) % 4, mirrored != next.mirrored)
    }

    /** The orientation that undoes this one. Reflections are their own inverse. */
    fun inverse(): Orientation =
        if (mirrored) this else Orientation((4 - quarterTurns) % 4, false)

    companion object {
        val Identity = Orientation()
        val RotateRight = Orientation(quarterTurns = 1)
        val RotateLeft = Orientation(quarterTurns = 3)
        val FlipHorizontal = Orientation(quarterTurns = 0, mirrored = true)
        val FlipVertical = Orientation(quarterTurns = 2, mirrored = true)

        /** Maps the EXIF "Orientation" tag (1..8) to the correction it asks for. */
        fun fromExif(tag: Int): Orientation = when (tag) {
            2 -> Orientation(0, true)
            3 -> Orientation(2, false)
            4 -> Orientation(2, true)
            5 -> Orientation(3, true)
            6 -> Orientation(1, false)
            7 -> Orientation(1, true)
            8 -> Orientation(3, false)
            else -> Identity
        }
    }
}
