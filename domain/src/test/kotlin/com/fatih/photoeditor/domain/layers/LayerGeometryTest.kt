package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.model.LayerTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LayerGeometryTest {

    @Test
    fun fitUsesTheWholeWidthOrTheWholeHeight() {
        // A square picture on a wide photo is as tall as the photo.
        assertEquals(0.75f, LayerGeometry.fit(400, 300, 100, 100).scale, 1e-4f)
        // A very wide picture is as wide as the photo.
        assertEquals(1f, LayerGeometry.fit(400, 300, 200, 50).scale, 1e-4f)
        // The same picture on a tall photo.
        assertEquals(1f, LayerGeometry.fit(300, 400, 100, 100).scale, 1e-4f)
        val t = LayerGeometry.fit(400, 300, 100, 100)
        assertEquals(0.5f, t.cx, 0f)
        assertEquals(0.5f, t.cy, 0f)
        assertEquals(0f, t.rotation, 0f)
    }

    @Test
    fun aFittedLayerOfThePhotosOwnShapeIsTheIdentity() {
        val t = LayerGeometry.fit(320, 240, 640, 480)
        val m = LayerGeometry.Mapping(t, 320, 240, 640, 480)
        for ((x, y) in listOf(0f to 0f, 10.5f to 7.25f, 319.5f to 239.5f)) {
            assertEquals(x / 320f, m.u(x, y), 1e-5f)
            assertEquals(y / 240f, m.v(x, y), 1e-5f)
        }
    }

    @Test
    fun aQuarterTurnPutsTheRightEdgeAtTheBottom() {
        val t = LayerTransform.create(0.5f, 0.5f, 0.5f, 90f)
        val m = LayerGeometry.Mapping(t, 100, 100, 100, 100)
        // Right-hand middle of the layer, turned clockwise, lies below the centre.
        assertEquals(50f, m.toPhotoX(1f, 0.5f), 1e-3f)
        assertEquals(75f, m.toPhotoY(1f, 0.5f), 1e-3f)
        // Top middle goes to the right.
        assertEquals(75f, m.toPhotoX(0.5f, 0f), 1e-3f)
        assertEquals(50f, m.toPhotoY(0.5f, 0f), 1e-3f)
    }

    @Test
    fun flipsMirrorTheLayerBeforeItIsTurned() {
        val m = LayerGeometry.Mapping(LayerTransform.create(0.5f, 0.5f, 0.5f, 0f, flipH = true), 100, 100, 100, 100)
        assertEquals(50f + 25f, m.toPhotoX(0f, 0.5f), 1e-3f)
        val v = LayerGeometry.Mapping(LayerTransform.create(0.5f, 0.5f, 0.5f, 0f, flipV = true), 100, 100, 100, 100)
        assertEquals(50f + 25f, v.toPhotoY(0.5f, 0f), 1e-3f)
    }

    @Test
    fun photoToLayerAndBackIsTheIdentity() {
        val random = Random(5)
        repeat(200) {
            val t = LayerTransform.create(
                random.nextFloat() * 1.5f - 0.25f,
                random.nextFloat() * 1.5f - 0.25f,
                0.05f + random.nextFloat() * 3f,
                random.nextFloat() * 360f - 180f,
                random.nextBoolean(),
                random.nextBoolean(),
            )
            val w = 50 + random.nextInt(300)
            val h = 50 + random.nextInt(300)
            val sw = 20 + random.nextInt(400)
            val sh = 20 + random.nextInt(400)
            val x = random.nextFloat()
            val y = random.nextFloat()
            val onLayer = LayerGeometry.toLayer(t, w, h, sw, sh, x, y)
            val (bx, by) = LayerGeometry.toPhoto(t, w, h, sw, sh, onLayer.x, onLayer.y)
            assertEquals(x, bx, 1e-3f)
            assertEquals(y, by, 1e-3f)
        }
    }

    @Test
    fun squarePixelsStayAsSquareOnAWidePhoto() {
        // On a 200 x 100 photo a square layer of width 0.25 is 50 x 50 pixels, not 50 x 25.
        val m = LayerGeometry.Mapping(LayerTransform.create(0.5f, 0.5f, 0.25f, 0f), 200, 100, 80, 80)
        assertEquals(50f, m.layerWidth, 1e-4f)
        assertEquals(50f, m.layerHeight, 1e-4f)
    }

    @Test
    fun boundsHoldTheWholeLayerAndAreEmptyWhenItIsOffThePhoto() {
        val inside = LayerGeometry.Mapping(LayerTransform.create(0.5f, 0.5f, 0.2f, 0f), 100, 100, 100, 100)
        val b = inside.bounds()
        assertEquals(39, b[0]); assertEquals(39, b[1]); assertEquals(61, b[2]); assertEquals(61, b[3])
        // A layer partly off the photo is cut at its edge.
        val partly = LayerGeometry.Mapping(LayerTransform.create(0f, 0f, 0.5f, 0f), 100, 100, 100, 100).bounds()
        assertEquals(0, partly[0]); assertEquals(0, partly[1]); assertEquals(26, partly[2]); assertEquals(26, partly[3])
        val off = LayerGeometry.Mapping(LayerTransform.create(-0.9f, 0.5f, 0.1f, 0f), 100, 100, 100, 100).bounds()
        assertTrue(off[2] <= off[0])
        // A turned layer's box is the box round its corners.
        val turned = LayerGeometry.Mapping(LayerTransform.create(0.5f, 0.5f, 0.4f, 45f), 100, 100, 100, 100).bounds()
        assertTrue(turned[0] < 39 && turned[2] > 61)
    }

    @Test
    fun theSpotUnderTheFingersStaysThereWhileTwistingAndZooming() {
        val random = Random(11)
        repeat(100) {
            val t = LayerTransform.create(
                0.2f + random.nextFloat() * 0.6f,
                0.2f + random.nextFloat() * 0.6f,
                0.2f + random.nextFloat() * 1.5f,
                random.nextFloat() * 360f - 180f,
                random.nextBoolean(),
                random.nextBoolean(),
            )
            val w = 300
            val h = 200
            val pivotX = random.nextFloat()
            val pivotY = random.nextFloat()
            val panX = (random.nextFloat() - 0.5f) * 0.2f
            val panY = (random.nextFloat() - 0.5f) * 0.2f
            val zoom = 0.6f + random.nextFloat() * 1.2f
            val turn = (random.nextFloat() - 0.5f) * 90f
            val before = LayerGeometry.toLayer(t, w, h, 120, 90, pivotX, pivotY)
            val moved = LayerGeometry.transformed(t, w, h, pivotX, pivotY, panX, panY, zoom, turn)
            val after = LayerGeometry.toLayer(moved, w, h, 120, 90, pivotX + panX, pivotY + panY)
            // Rounding to 4 decimals moves it a hair, nothing visible.
            assertEquals(before.x, after.x, 0.01f)
            assertEquals(before.y, after.y, 0.01f)
        }
    }

    @Test
    fun aGestureOfNothingChangesNothing() {
        val t = LayerTransform.create(0.3f, 0.6f, 0.7f, 33f, flipH = true)
        assertEquals(t, LayerGeometry.transformed(t, 300, 200, 0.5f, 0.5f, 0f, 0f, 1f, 0f))
    }

    @Test
    fun zoomStopsAtTheLimitsAndKeepsTheCentreConsistent() {
        val t = LayerTransform.create(0.5f, 0.5f, 7.9f, 0f)
        val big = LayerGeometry.transformed(t, 100, 100, 0.5f, 0.5f, 0f, 0f, 10f, 0f)
        assertEquals(LayerTransform.MAX_SCALE, big.scale, 0f)
        val small = LayerGeometry.transformed(
            LayerTransform.create(0.7f, 0.5f, 0.03f, 0f), 100, 100, 0.5f, 0.5f, 0f, 0f, 0.1f, 0f,
        )
        assertEquals(LayerTransform.MIN_SCALE, small.scale, 0f)
        // Zooming about the photo's centre moves a layer at 0.7 outwards in proportion to the real zoom (0.02 / 0.03).
        assertEquals(0.5f + 0.2f * (0.02f / 0.03f), small.cx, 1e-3f)
        // A zoom that is not a positive number does nothing.
        assertEquals(t, LayerGeometry.transformed(t, 100, 100, 0.5f, 0.5f, 0f, 0f, 0f, 0f))
        assertEquals(t, LayerGeometry.transformed(t, 100, 100, 0.5f, 0.5f, 0f, 0f, Float.NaN, 0f))
    }

    @Test
    fun turningKeepsTheAngleInRange() {
        val t = LayerGeometry.transformed(LayerTransform.create(0.5f, 0.5f, 1f, 170f), 100, 100, 0.5f, 0.5f, 0f, 0f, 1f, 30f)
        assertEquals(-160f, t.rotation, 0.01f)
        assertTrue(t.isValid)
        assertEquals(180f, LayerTransform.create(0.5f, 0.5f, 1f, -180f).rotation, 0f)
        assertEquals(0f, LayerTransform.normalizeAngle(720f), 0f)
        assertEquals(0f, LayerTransform.normalizeAngle(Float.NaN), 0f)
    }
}
