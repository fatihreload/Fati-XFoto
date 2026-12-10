package com.fatih.photoeditor.domain.model

import com.fatih.photoeditor.domain.Grid
import org.junit.Assert.assertEquals
import org.junit.Test

class OrientationTest {

    private val image = Grid.numbered(3, 2)

    @Test
    fun composingMatchesApplyingInSequence() {
        for (first in Grid.allOrientations) {
            for (second in Grid.allOrientations) {
                assertEquals(
                    "$first then $second",
                    image.oriented(first).oriented(second),
                    image.oriented(first.then(second)),
                )
            }
        }
    }

    @Test
    fun namedStepsDoWhatTheySay() {
        assertEquals(image.rotateRight(), image.oriented(Orientation.RotateRight))
        assertEquals(
            image.rotateRight().rotateRight().rotateRight(),
            image.oriented(Orientation.RotateLeft),
        )
        assertEquals(image.mirror(), image.oriented(Orientation.FlipHorizontal))
        assertEquals(image.flipVertical(), image.oriented(Orientation.FlipVertical))
    }

    @Test
    fun inverseUndoesEveryOrientation() {
        for (orientation in Grid.allOrientations) {
            assertEquals(Orientation.Identity, orientation.then(orientation.inverse()))
        }
    }

    @Test
    fun exifTagsMatchTheSpecification() {
        val transpose = Grid.build(image.height, image.width) { x, y -> image[y, x] }
        val transverse = Grid.build(image.height, image.width) { x, y ->
            image[image.width - 1 - y, image.height - 1 - x]
        }
        val expected = mapOf(
            1 to image,
            2 to image.mirror(),
            3 to image.rotateRight().rotateRight(),
            4 to image.flipVertical(),
            5 to transpose,
            6 to image.rotateRight(),
            7 to transverse,
            8 to image.rotateRight().rotateRight().rotateRight(),
        )
        for ((tag, grid) in expected) {
            assertEquals("EXIF $tag", grid, image.oriented(Orientation.fromExif(tag)))
        }
        assertEquals(Orientation.Identity, Orientation.fromExif(0))
        assertEquals(Orientation.Identity, Orientation.fromExif(99))
    }
}
