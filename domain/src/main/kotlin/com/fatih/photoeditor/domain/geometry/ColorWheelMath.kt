package com.fatih.photoeditor.domain.geometry

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Maps between a point on a colour wheel and a (hue, saturation) pair. Screen coordinates:
 * x to the right, y downwards. Hue 0 (red) is at the right and grows clockwise on screen,
 * which is also how a sweep gradient is drawn, so the picture and the maths agree.
 * Saturation is the distance from the centre: 0 in the middle, 100 on the rim.
 */
object ColorWheelMath {

    data class HueSaturation(val hue: Int, val saturation: Int)

    data class Point(val dx: Float, val dy: Float)

    /** [dx]/[dy] are measured from the centre of the wheel. A point outside the rim counts as on the rim. */
    fun fromOffset(dx: Float, dy: Float, radius: Float): HueSaturation {
        require(radius > 0f) { "radius must be positive" }
        val degrees = Math.toDegrees(atan2(dy, dx).toDouble())
        val hue = ((degrees + 360.0) % 360.0).roundToInt() % 360
        val distance = sqrt(dx * dx + dy * dy)
        val saturation = (distance / radius * 100f).roundToInt().coerceIn(0, 100)
        return HueSaturation(hue, saturation)
    }

    /** Where the marker for ([hue], [saturation]) sits, relative to the centre. */
    fun toOffset(hue: Int, saturation: Int, radius: Float): Point {
        val angle = Math.toRadians(hue.toDouble())
        val distance = radius * saturation.coerceIn(0, 100) / 100f
        return Point((cos(angle) * distance).toFloat(), (sin(angle) * distance).toFloat())
    }
}
