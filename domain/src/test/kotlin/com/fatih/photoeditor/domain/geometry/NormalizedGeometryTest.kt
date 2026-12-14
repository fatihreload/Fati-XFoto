package com.fatih.photoeditor.domain.geometry

import com.fatih.photoeditor.domain.Grid
import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizedGeometryTest {

    @Test
    fun goingToTheTurnedPictureAndBackGivesTheSamePoint() {
        for (o in Grid.allOrientations) {
            for (x in listOf(0f, 0.1f, 0.5f, 0.83f, 1f)) for (y in listOf(0f, 0.25f, 0.5f, 0.9f, 1f)) {
                val there = NormalizedGeometry.toOriented(o, x, y)
                val back = NormalizedGeometry.toUpright(o, there.x, there.y)
                assertEquals("$o $x,$y x", x, back.x, 1e-5f)
                assertEquals("$o $x,$y y", y, back.y, 1e-5f)
            }
        }
    }

    @Test
    fun theMapAgreesWithTheTurnedPixelGrid() {
        val w = 5
        val h = 3
        val grid = Grid.numbered(w, h)
        for (o in Grid.allOrientations) {
            val turned = grid.oriented(o)
            for (j in 0 until h) for (i in 0 until w) {
                val value = grid[i, j]
                // where did that pixel end up?
                var ox = -1
                var oy = -1
                for (y in 0 until turned.height) for (x in 0 until turned.width) if (turned[x, y] == value) { ox = x; oy = y }
                val p = NormalizedGeometry.toOriented(o, (i + 0.5f) / w, (j + 0.5f) / h)
                assertEquals("$o pixel $i,$j x", (ox + 0.5f) / turned.width, p.x, 1e-5f)
                assertEquals("$o pixel $i,$j y", (oy + 0.5f) / turned.height, p.y, 1e-5f)
            }
        }
    }

    @Test
    fun aTapOnTheTurnedPictureLandsOnTheRightUprightPixel() {
        val w = 6
        val h = 4
        val grid = Grid.numbered(w, h)
        for (o in Grid.allOrientations) {
            val turned = grid.oriented(o)
            for (y in 0 until turned.height) for (x in 0 until turned.width) {
                val p = NormalizedGeometry.toUpright(o, (x + 0.5f) / turned.width, (y + 0.5f) / turned.height)
                val i = (p.x * w).toInt().coerceIn(0, w - 1)
                val j = (p.y * h).toInt().coerceIn(0, h - 1)
                assertEquals("$o tap $x,$y", turned[x, y], grid[i, j])
            }
        }
    }

    @Test
    fun theIdentityChangesNothingAndTheResultStaysOnThePhoto() {
        val p = NormalizedGeometry.toUpright(com.fatih.photoeditor.domain.model.Orientation.Identity, 0.3f, 0.7f)
        assertEquals(0.3f, p.x, 0f)
        assertEquals(0.7f, p.y, 0f)
        for (o in Grid.allOrientations) {
            val q = NormalizedGeometry.toUpright(o, 1.4f, -0.2f)
            assertEquals(true, q.isValid)
        }
    }

    @Test
    fun theUnheldMapAgreesInsideThePictureAndKeepsPositionsBeyondItsEdge() {
        for (o in Grid.allOrientations) {
            val held = NormalizedGeometry.toUpright(o, 0.3f, 0.8f)
            val raw = NormalizedGeometry.toUprightRaw(o, 0.3f, 0.8f)
            assertEquals("$o x", held.x, raw.first, 1e-5f)
            assertEquals("$o y", held.y, raw.second, 1e-5f)
            val beyond = NormalizedGeometry.toUprightRaw(o, 1.4f, -0.2f)
            val outside = beyond.first < 0f || beyond.first > 1f || beyond.second < 0f || beyond.second > 1f
            assertEquals("$o stays outside", true, outside)
        }
    }

    @Test
    fun aMovementIsTheDifferenceOfTwoPositionsAndAMirrorReversesATurn() {
        for (o in Grid.allOrientations) {
            val a = NormalizedGeometry.toUprightRaw(o, 0.2f, 0.3f)
            val b = NormalizedGeometry.toUprightRaw(o, 0.5f, 0.45f)
            val v = NormalizedGeometry.vectorToUpright(o, 0.3f, 0.15f)
            assertEquals("$o dx", b.first - a.first, v.first, 1e-5f)
            assertEquals("$o dy", b.second - a.second, v.second, 1e-5f)
            assertEquals("$o turn", if (o.mirrored) -12f else 12f, NormalizedGeometry.rotationToUpright(o, 12f), 0f)
        }
    }

    @Test
    fun theUnheldMapToTheTurnedPictureIsTheInverseOfTheUnheldMapBack() {
        for (o in Grid.allOrientations) {
            for ((x, y) in listOf(0.3f to 0.8f, 1.3f to -0.4f, -0.2f to 1.1f)) {
                val there = NormalizedGeometry.toOrientedRaw(o, x, y)
                val back = NormalizedGeometry.toUprightRaw(o, there.first, there.second)
                assertEquals("$o $x,$y x", x, back.first, 1e-5f)
                assertEquals("$o $x,$y y", y, back.second, 1e-5f)
            }
        }
    }
}
