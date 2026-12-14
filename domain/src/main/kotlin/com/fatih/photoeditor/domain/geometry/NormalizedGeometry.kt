package com.fatih.photoeditor.domain.geometry

import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.RetouchPoint

/**
 * Moves positions given as fractions of the picture between the upright photo (where retouching is
 * recorded) and the turned or mirrored picture the person sees while editing.
 */
object NormalizedGeometry {

    /** A position on the upright photo, as it appears once the photo is turned by [orientation]. */
    fun toOriented(orientation: Orientation, x: Float, y: Float): RetouchPoint {
        val t = RenderGeometry.plan(1, 1, EditState(orientation = orientation)).transform
        return RetouchPoint(t.mapX(x, y).coerceIn(0f, 1f), t.mapY(x, y).coerceIn(0f, 1f))
    }

    /** The position on the upright photo of a position on the turned picture. */
    fun toUpright(orientation: Orientation, x: Float, y: Float): RetouchPoint {
        val t = RenderGeometry.plan(1, 1, EditState(orientation = orientation)).transform
        // The linear part only turns and mirrors, so its inverse is its transpose.
        val dx = x - t.transX
        val dy = y - t.transY
        return RetouchPoint(
            (t.scaleX * dx + t.skewY * dy).coerceIn(0f, 1f),
            (t.skewX * dx + t.scaleY * dy).coerceIn(0f, 1f),
        )
    }

    /** Like [toUpright] but not held inside the picture: a position a little beyond its edge stays beyond it. */
    fun toUprightRaw(orientation: Orientation, x: Float, y: Float): Pair<Float, Float> {
        val t = RenderGeometry.plan(1, 1, EditState(orientation = orientation)).transform
        val dx = x - t.transX
        val dy = y - t.transY
        return (t.scaleX * dx + t.skewY * dy) to (t.skewX * dx + t.scaleY * dy)
    }

    /**
     * A movement on the turned picture, given as fractions of its width and height, as the movement on
     * the upright photo, in fractions of the photo's width and height.
     */
    fun vectorToUpright(orientation: Orientation, dx: Float, dy: Float): Pair<Float, Float> {
        val t = RenderGeometry.plan(1, 1, EditState(orientation = orientation)).transform
        return (t.scaleX * dx + t.skewY * dy) to (t.skewX * dx + t.scaleY * dy)
    }

    /** A turn (a change of angle, clockwise positive) on the turned picture as the turn on the upright photo: mirroring reverses it. */
    fun rotationToUpright(orientation: Orientation, degrees: Float): Float =
        if (orientation.mirrored) -degrees else degrees

    /** Like [toOriented] but not held inside the picture: a position beyond the photo's edge stays beyond it. */
    fun toOrientedRaw(orientation: Orientation, x: Float, y: Float): Pair<Float, Float> {
        val t = RenderGeometry.plan(1, 1, EditState(orientation = orientation)).transform
        return t.mapX(x, y) to t.mapY(x, y)
    }
}
