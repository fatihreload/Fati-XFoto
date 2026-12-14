package com.fatih.photoeditor.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LayersTest {

    private val image = LayerSource.Image("abcdefgh12", 800, 600)
    private val t = LayerTransform()

    private fun pts(n: Int) = List(n) { MaskPoint(0.1f + it * 0.001f, 0.5f) }

    private fun stroke(n: Int = 3) = MaskOp.Stroke(MaskMode.REVEAL, pts(n), 0.05f, 80, 100)

    @Test
    fun theFirstLayerIsL1AndIdsKeepCounting() {
        var layers = Layers.None.added(image, t)
        assertEquals(listOf("L1"), layers.items.map { it.id })
        layers = layers.added(LayerSource.BaseCopy, t).added(image, t)
        assertEquals(listOf("L1", "L2", "L3"), layers.items.map { it.id })
        // A deleted id is not given out again, so an old undo step can not meet a stranger.
        layers = layers.removed("L2").added(image, t)
        assertEquals(listOf("L1", "L3", "L4"), layers.items.map { it.id })
        assertEquals(5, layers.nextId)
    }

    @Test
    fun thereIsALimitOnTheNumberOfLayers() {
        var layers = Layers.None
        repeat(Layers.MAX_LAYERS) { layers = layers.added(image, t) }
        assertFalse(layers.canAddLayer)
        assertSame(layers, layers.added(image, t))
        assertSame(layers, layers.duplicated("L1"))
        assertTrue(layers.removed("L1").canAddLayer)
    }

    @Test
    fun aDuplicateSitsRightAboveItsOriginalAndCarriesEverything() {
        val masked = LayerMask(true, listOf(stroke()))
        var layers = Layers.None.added(image, t).added(LayerSource.BaseCopy, t).added(image, t)
        layers = layers.changed("L1") { it.copy(opacity = 40, blend = BlendMode.SCREEN, mask = masked) }
        val copy = layers.duplicated("L1")
        assertEquals(listOf("L1", "L4", "L2", "L3"), copy.items.map { it.id })
        val c = copy.find("L4")!!
        assertEquals(40, c.opacity)
        assertEquals(BlendMode.SCREEN, c.blend)
        assertEquals(masked, c.mask)
        assertSame(layers, layers.duplicated("L99"))
    }

    @Test
    fun layersMoveUpAndDownAndStopAtTheEnds() {
        val layers = Layers.None.added(image, t).added(image, t).added(image, t)
        assertEquals(listOf("L2", "L1", "L3"), layers.moved("L1", 1).items.map { it.id })
        assertEquals(listOf("L2", "L3", "L1"), layers.moved("L1", 5).items.map { it.id })
        assertEquals(listOf("L3", "L1", "L2"), layers.moved("L3", -5).items.map { it.id })
        assertSame(layers, layers.moved("L3", 1))
        assertSame(layers, layers.moved("L1", -1))
        assertSame(layers, layers.moved("L1", 0))
        assertSame(layers, layers.moved("nope", 1))
    }

    @Test
    fun changingALayerChecksTheResult() {
        val layers = Layers.None.added(image, t)
        assertEquals(30, layers.changed("L1") { it.copy(opacity = 30) }.find("L1")!!.opacity)
        // Not valid: refused, the layers stay as they were.
        assertSame(layers, layers.changed("L1") { it.copy(opacity = 150) })
        assertSame(layers, layers.changed("L1") { it.copy(transform = t.copy(scale = 50f)) })
        assertSame(layers, layers.changed("L1") { it.copy(source = LayerSource.Image("X", 10, 10)) })
        // Not a change at all.
        assertSame(layers, layers.changed("L1") { it })
        assertSame(layers, layers.changed("L9") { it.copy(opacity = 3) })
    }

    @Test
    fun theTotalSizeOfAllMasksIsLimited() {
        var layers = Layers.None.added(image, t)
        var mask = LayerMask()
        // 40 strokes of 150 points is 6000 points in one layer: the most there can be.
        repeat(40) { mask = mask.plus(MaskOp.Stroke(MaskMode.REVEAL, pts(MaskOp.Stroke.MAX_POINTS - 10), 0.05f, 80, 100)) }
        assertEquals(40, mask.ops.size)
        layers = layers.changed("L1") { it.copy(mask = mask) }
        assertTrue(layers.totalPoints > Layers.MAX_TOTAL_POINTS - 100)
        val more = layers.changed("L1") { it.copy(mask = it.mask!!.plus(stroke(50))) }
        assertSame(layers, more)
        assertSame(layers, layers.duplicated("L1"))
    }

    @Test
    fun anInvalidSetOfLayersCanNotBeBuilt() {
        assertNull(Layers.fromParts(listOf(Layer("L1", image), Layer("L1", image)), 5))
        assertNull(Layers.fromParts(listOf(Layer("L5", image)), 5))
        assertNull(Layers.fromParts(listOf(Layer("L1", image)), 0))
        assertNull(Layers.fromParts(listOf(Layer("x1", image)), 5))
        assertNull(Layers.fromParts(List(9) { Layer("L${it + 1}", image) }, 20))
        assertNull(Layers.fromParts(listOf(Layer("L1", image, opacity = 101)), 2))
        assertNull(Layers.fromParts(listOf(Layer("L1", LayerSource.Image("short", 10, 10))), 2))
        assertNull(Layers.fromParts(listOf(Layer("L1", LayerSource.Image("abcdefgh", 0, 10))), 2))
        assertTrue(Layers.fromParts(listOf(Layer("L1", image)), 2) != null)
    }

    @Test
    fun onlyVisibleLayersWithSomeOpacityChangeThePicture() {
        val layers = Layers.None.added(image, t).added(image, t).added(image, t)
            .changed("L1") { it.copy(visible = false) }
            .changed("L2") { it.copy(opacity = 0) }
        assertEquals(listOf("L3"), layers.shown.map { it.id })
        assertEquals(setOf("abcdefgh12"), layers.assetIds)
        assertTrue(Layers.None.isNone)
        assertFalse(layers.isNone)
    }

    @Test
    fun aCopyOfThePhotoUsesNoAsset() {
        val layers = Layers.None.added(LayerSource.BaseCopy, t)
        assertTrue(layers.assetIds.isEmpty())
    }

    @Test
    fun layerNumbersComeFromTheirIds() {
        assertEquals(12, Layer("L12", image).number)
    }

    @Test
    fun aTransformIsClampedAndRoundedWhenCreated() {
        val c = LayerTransform.create(5f, -9f, 100f, 540f)
        assertEquals(LayerTransform.MAX_CENTRE, c.cx, 0f)
        assertEquals(LayerTransform.MIN_CENTRE, c.cy, 0f)
        assertEquals(LayerTransform.MAX_SCALE, c.scale, 0f)
        assertEquals(180f, c.rotation, 0f)
        assertTrue(c.isValid)
        val n = LayerTransform.create(Float.NaN, Float.POSITIVE_INFINITY, Float.NaN, Float.NaN)
        assertTrue(n.isValid)
        assertEquals(0.1235f, LayerTransform.create(0.123457f, 0.5f, 1f, 0f).cx, 1e-6f)
        assertFalse(LayerTransform(scale = 0f).isValid)
        assertFalse(LayerTransform(cx = Float.NaN).isValid)
    }

    @Test
    fun maskStepsAreCheckedWhenMade() {
        val s = MaskOp.Stroke.create(MaskMode.HIDE, listOf(MaskPoint(9f, -9f)), 7f, 500, 0)
        assertTrue(s.isValid)
        assertEquals(MaskPoint.MAX, s.points[0].x, 0f)
        assertEquals(MaskPoint.MIN, s.points[0].y, 0f)
        assertEquals(MaskOp.Stroke.MAX_RADIUS, s.radius, 0f)
        assertEquals(100, s.hardness)
        assertEquals(1, s.strength)
        assertFalse(MaskOp.Stroke(MaskMode.HIDE, emptyList(), 0.1f, 50, 50).isValid)
        assertFalse(MaskOp.Stroke(MaskMode.HIDE, pts(MaskOp.Stroke.MAX_POINTS + 1), 0.1f, 50, 50).isValid)
        assertFalse(MaskOp.Region(MaskMode.HIDE, pts(2), 0f, false).isValid)
        assertFalse(MaskOp.Region(MaskMode.HIDE, pts(3), 0.5f, false).isValid)
        assertTrue(MaskOp.Region.create(MaskMode.HIDE, pts(3), 0.5f, true).isValid)
        assertFalse(MaskOp.ColorRange(MaskMode.REVEAL, 256, 0, 0, 10, 10, false).isValid)
        assertFalse(MaskOp.ColorRange(MaskMode.REVEAL, 0, 0, 0, 101, 10, false).isValid)
        assertTrue(MaskOp.Invert.isValid)
    }

    @Test
    fun aMaskHoldsAtMostAFixedNumberOfSteps() {
        var mask = LayerMask()
        repeat(LayerMask.MAX_OPS + 20) { mask = mask.plus(MaskOp.Invert) }
        assertEquals(LayerMask.MAX_OPS, mask.ops.size)
        assertNull(LayerMask.fromParts(false, List(LayerMask.MAX_OPS + 1) { MaskOp.Invert }))
        assertTrue(LayerMask().isPlain)
        assertFalse(LayerMask(hideAll = true).isPlain)
        assertFalse(LayerMask(false, listOf(MaskOp.Invert)).isPlain)
    }

    @Test
    fun theSixteenBlendModesAreAllListed() {
        assertEquals(16, BlendMode.entries.size)
    }
}
