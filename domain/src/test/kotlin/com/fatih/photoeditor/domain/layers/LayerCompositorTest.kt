package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.adjust.TestImages
import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerMask
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.LayerTransform
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.MaskPoint
import com.fatih.photoeditor.domain.retouch.ArraySurface
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LayerCompositorTest {

    private val red = TestImages.argb(255, 0, 0)
    private val blue = TestImages.argb(0, 0, 255)
    private val green = TestImages.argb(0, 255, 0)
    private val grey = TestImages.argb(128, 128, 128)

    private fun photo(w: Int, h: Int, pixel: (Int, Int) -> Int = { _, _ -> grey }) =
        ArraySurface(w, h, IntArray(w * h) { pixel(it % w, it / w) })

    private fun image(w: Int, h: Int, pixel: (Int, Int) -> Int): LayerImage =
        LayerImage(w, h, IntArray(w * h) { pixel(it % w, it / w) })

    private fun solid(w: Int, h: Int, color: Int) = image(w, h) { _, _ -> color }

    private fun layer(
        w: Int,
        h: Int,
        transform: LayerTransform = LayerTransform(),
        opacity: Int = 100,
        blend: BlendMode = BlendMode.NORMAL,
        mask: LayerMask? = null,
        visible: Boolean = true,
    ) = Layer("L1", LayerSource.Image("abcdefgh", w, h), transform, opacity, blend, visible, mask)

    private fun fitted(baseW: Int, baseH: Int, w: Int, h: Int) = LayerGeometry.fit(baseW, baseH, w, h)

    private fun px(s: ArraySurface, x: Int, y: Int) = s.pixels[y * s.width + x]

    private fun near(expected: Int, actual: Int, tolerance: Int = 1): Boolean =
        (0..2).all { abs(((expected shr (16 - 8 * it)) and 0xFF) - ((actual shr (16 - 8 * it)) and 0xFF)) <= tolerance }

    @Test
    fun aLayerThatFitsCoversThePhotoCompletely() {
        val s = photo(64, 48)
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(64, 48, fitted(64, 48, 64, 48)), solid(64, 48, red)))
        assertTrue(s.pixels.all { it == red })
    }

    @Test
    fun opacityMixesTheLayerWithThePhoto() {
        val s = photo(40, 40)
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(40, 40, fitted(40, 40, 40, 40), opacity = 50), solid(40, 40, red)))
        // Half red over mid grey: (255 + 128) / 2, (0 + 128) / 2.
        assertTrue(near(TestImages.argb(192, 64, 64), px(s, 20, 20)))
        assertTrue(near(TestImages.argb(192, 64, 64), px(s, 0, 0)))
    }

    @Test
    fun aHiddenLayerAndAnInvisibleOneChangeNothing() {
        val before = photo(30, 30) { x, y -> TestImages.argb(x * 8, y * 8, 40) }
        val s = before.copy()
        val t = fitted(30, 30, 30, 30)
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(30, 30, t, visible = false), solid(30, 30, red)))
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(30, 30, t, opacity = 0), solid(30, 30, red)))
        assertArrayEquals(before.pixels, s.pixels)
    }

    @Test
    fun aSmallerLayerLeavesTheRestOfThePhotoAlone() {
        val s = photo(100, 100)
        val t = LayerTransform.create(0.5f, 0.5f, 0.4f, 0f)
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(50, 50, t), solid(50, 50, red)))
        assertEquals(red, px(s, 50, 50))
        assertEquals(red, px(s, 31, 31))
        assertEquals(red, px(s, 68, 68))
        assertEquals(grey, px(s, 28, 50))
        assertEquals(grey, px(s, 72, 50))
        assertEquals(grey, px(s, 5, 5))
        // 40 x 40 pixels were painted.
        assertEquals(1600, s.pixels.count { it == red })
    }

    @Test
    fun theEdgeOfALayerBetweenPixelsIsSmoothed() {
        val s = photo(100, 100)
        // The layer spans 30.5 to 69.5: its edge pixels are half covered.
        val t = LayerTransform.create(0.5f, 0.5f, 0.39f, 0f)
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(50, 50, t), solid(50, 50, red)))
        val edge = px(s, 30, 50)
        assertTrue("edge should be a mix, was ${edge.toString(16)}", TestImages.red(edge) in 129..254)
        assertEquals(red, px(s, 35, 50))
    }

    @Test
    fun aQuarterTurnTurnsThePicture() {
        // Left half red, right half blue; turned clockwise the red goes up and the blue goes down.
        val picture = image(100, 50) { x, _ -> if (x < 50) red else blue }
        val s = photo(100, 100)
        val t = LayerTransform.create(0.5f, 0.5f, 1f, 90f)
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(100, 50, t), picture))
        assertEquals(red, px(s, 50, 10))
        assertEquals(blue, px(s, 50, 90))
        // The layer is 50 across once turned; the sides are not covered.
        assertEquals(grey, px(s, 10, 50))
        assertEquals(grey, px(s, 90, 50))
    }

    @Test
    fun flippingMirrorsThePicture() {
        val picture = image(60, 40) { x, y -> if (x < 30) red else if (y < 20) green else blue }
        val plain = photo(60, 40)
        val flipped = photo(60, 40)
        val t = LayerTransform.create(0.5f, 0.5f, 1f, 0f)
        LayerCompositor.compositeLayer(plain, CompositeLayer(layer(60, 40, t), picture))
        LayerCompositor.compositeLayer(flipped, CompositeLayer(layer(60, 40, t.copy(flipH = true)), picture))
        assertEquals(red, px(plain, 5, 5))
        assertEquals(green, px(plain, 55, 5))
        assertEquals(red, px(flipped, 54, 5))
        assertEquals(green, px(flipped, 4, 5))
        val vertical = photo(60, 40)
        LayerCompositor.compositeLayer(vertical, CompositeLayer(layer(60, 40, t.copy(flipV = true)), picture))
        assertEquals(blue, px(vertical, 55, 5))
        assertEquals(green, px(vertical, 55, 35))
    }

    @Test
    fun aLayerOffThePhotoDoesNothingAndOneHalfOffIsCut() {
        val before = photo(50, 50)
        val s = before.copy()
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(20, 20, LayerTransform.create(-0.9f, 0.5f, 0.1f, 0f)), solid(20, 20, red)))
        assertArrayEquals(before.pixels, s.pixels)
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(20, 20, LayerTransform.create(0f, 0f, 0.5f, 0f)), solid(20, 20, red)))
        assertEquals(red, px(s, 5, 5))
        // Centred on the corner, a layer 25 wide reaches 12.5 pixels in.
        assertEquals(red, px(s, 11, 11))
        assertEquals(grey, px(s, 14, 14))
    }

    @Test
    fun theLayerPictureCanBeAnySizeAsItOnlyGivesTheLook() {
        val a = photo(60, 60)
        val b = photo(60, 60)
        val t = LayerTransform.create(0.5f, 0.5f, 0.7f, 20f)
        val smooth = { w: Int -> image(w, w) { x, y -> TestImages.argb(x * 255 / (w - 1), y * 255 / (w - 1), 90) } }
        // The recorded size of the layer is the same; only the stored picture differs.
        LayerCompositor.compositeLayer(a, CompositeLayer(layer(100, 100, t), smooth(100)))
        LayerCompositor.compositeLayer(b, CompositeLayer(layer(100, 100, t), smooth(400)))
        var worst = 0
        for (i in a.pixels.indices) {
            for (shift in intArrayOf(16, 8, 0)) {
                worst = maxOf(worst, abs(((a.pixels[i] shr shift) and 0xFF) - ((b.pixels[i] shr shift) and 0xFF)))
            }
        }
        assertTrue("worst difference $worst", worst <= 6)
    }

    @Test
    fun aMaskHidesPartOfTheLayer() {
        val s = photo(40, 40)
        val mask = MaskRenderer.render(
            LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, SelectionShapes.rectangle(0.5f, 0f, 1f, 1f), 0f, false))),
            40, 40,
        )
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(40, 40, fitted(40, 40, 40, 40)), solid(40, 40, red), mask))
        assertEquals(grey, px(s, 5, 20))
        assertEquals(red, px(s, 35, 20))
    }

    @Test
    fun aSoftMaskGivesAGradualMix() {
        val s = photo(100, 10)
        val mask = MaskRenderer.render(
            LayerMask(true, listOf(MaskOp.Stroke(MaskMode.REVEAL, listOf(MaskPoint(0.5f, 0.5f)), 0.4f, 0, 100))),
            100, 10,
        )
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(100, 10, fitted(100, 10, 100, 10)), solid(100, 10, red), mask))
        val values = (50..90).map { TestImages.red(px(s, it, 5)) }
        assertEquals(values.sortedDescending(), values)
        assertEquals(255, values.first())
        assertEquals(128, values.last())
    }

    @Test
    fun aSeeThroughLayerShowsThePhotoWhereItIsEmpty() {
        val s = photo(40, 40)
        val half = image(40, 40) { x, _ -> if (x < 20) TestImages.argb(0, 0, 0, 0) else red }
        LayerCompositor.compositeLayer(s, CompositeLayer(layer(40, 40, fitted(40, 40, 40, 40)), half))
        assertEquals(grey, px(s, 5, 20))
        assertEquals(red, px(s, 35, 20))
        // Half see-through black over grey is a darker grey.
        val s2 = photo(40, 40)
        LayerCompositor.compositeLayer(
            s2,
            CompositeLayer(layer(40, 40, fitted(40, 40, 40, 40)), solid(40, 40, TestImages.argb(0, 0, 0, 128))),
        )
        assertTrue(near(TestImages.argb(64, 64, 64), px(s2, 20, 20)))
    }

    @Test
    fun everyBlendModeAgreesWithItsFormulaOnAnOpaquePhoto() {
        val backdrop = TestImages.argb(200, 90, 40)
        val source = TestImages.argb(60, 160, 220)
        val out = FloatArray(3)
        for (mode in BlendMode.entries) {
            val s = photo(8, 8) { _, _ -> backdrop }
            LayerCompositor.compositeLayer(s, CompositeLayer(layer(8, 8, fitted(8, 8, 8, 8), blend = mode), solid(8, 8, source)))
            Blend.blend(mode, 200 / 255f, 90 / 255f, 40 / 255f, 60 / 255f, 160 / 255f, 220 / 255f, out)
            val expected = TestImages.argb((out[0] * 255 + 0.5f).toInt(), (out[1] * 255 + 0.5f).toInt(), (out[2] * 255 + 0.5f).toInt())
            assertTrue("$mode gave ${px(s, 4, 4).toString(16)}, wanted ${expected.toString(16)}", near(expected, px(s, 4, 4)))
        }
    }

    @Test
    fun multiplyOfACopyOfThePhotoDarkensIt() {
        val s = photo(30, 30) { x, _ -> TestImages.argb(x * 8, x * 8, x * 8) }
        val copy = LayerImage.snapshotOf(s)
        val l = Layer("L1", LayerSource.BaseCopy, LayerTransform(), 100, BlendMode.MULTIPLY)
        LayerCompositor.compositeLayer(s, CompositeLayer(l, copy))
        for (x in 0 until 30) {
            val v = x * 8
            assertEquals(v * v / 255.0, TestImages.red(px(s, x, 10)).toDouble(), 1.0)
        }
    }

    @Test
    fun aMaskOnACopyOfThePhotoLimitsTheEffectToThatPlace() {
        val s = photo(40, 40) { _, _ -> TestImages.argb(100, 100, 100) }
        val copy = LayerImage.snapshotOf(s)
        val mask = MaskRenderer.render(
            LayerMask(true, listOf(MaskOp.Region(MaskMode.REVEAL, SelectionShapes.rectangle(0f, 0f, 0.5f, 1f), 0f, false))),
            40, 40,
        )
        val l = Layer("L1", LayerSource.BaseCopy, LayerTransform(), 100, BlendMode.SCREEN)
        LayerCompositor.compositeLayer(s, CompositeLayer(l, copy, mask))
        assertTrue(TestImages.red(px(s, 5, 20)) > 150)
        assertEquals(100, TestImages.red(px(s, 35, 20)))
    }

    @Test
    fun layersLieOneOverTheOther() {
        val s = photo(40, 40)
        val items = listOf(
            CompositeLayer(layer(40, 40, fitted(40, 40, 40, 40)), solid(40, 40, red)),
            CompositeLayer(layer(40, 40, LayerTransform.create(0.5f, 0.5f, 0.5f, 0f)), solid(40, 40, blue)),
        )
        LayerCompositor.composite(s, items)
        assertEquals(red, px(s, 2, 2))
        assertEquals(blue, px(s, 20, 20))
    }

    private fun busyScene(): Pair<ArraySurface, List<CompositeLayer>> {
        val base = photo(97, 71) { x, y -> TestImages.argb(x * 2, y * 3, (x + y) % 256) }
        val items = listOf(
            CompositeLayer(
                layer(50, 40, LayerTransform.create(0.45f, 0.55f, 0.8f, 23f, flipH = true), opacity = 80, blend = BlendMode.OVERLAY),
                image(50, 40) { x, y -> TestImages.argb(x * 5, 255 - y * 6, 120) },
                MaskRenderer.render(
                    LayerMask(false, listOf(MaskOp.Stroke(MaskMode.HIDE, listOf(MaskPoint(0.5f, 0.5f)), 0.25f, 30, 100))),
                    50, 40,
                ),
            ),
            CompositeLayer(
                layer(30, 30, LayerTransform.create(0.7f, 0.3f, 0.35f, -40f), blend = BlendMode.COLOR),
                image(30, 30) { x, y -> TestImages.argb(200, x * 8, y * 8, 255 * (x % 2)) },
            ),
        )
        return base to items
    }

    @Test
    fun workingInStripsGivesTheSameAsWorkingAtOnce() {
        val (whole, items) = busyScene()
        val (strips, items2) = busyScene()
        LayerCompositor.composite(whole, items)
        val cuts = intArrayOf(0, 13, 14, 40, 71)
        for (i in 0 until cuts.size - 1) LayerCompositor.composite(strips, items2, cuts[i], cuts[i + 1])
        assertArrayEquals(whole.pixels, strips.pixels)
    }

    @Test
    fun aBandOfRowsOnlyTouchesItsOwnRows() {
        val (base, items) = busyScene()
        val before = base.pixels.copyOf()
        LayerCompositor.composite(base, items, 20, 30)
        for (y in 0 until base.height) {
            val same = (0 until base.width).all { base.pixels[y * base.width + it] == before[y * base.width + it] }
            if (y < 20 || y >= 30) assertTrue("row $y must not change", same)
        }
        assertTrue((20 until 30).any { y -> (0 until base.width).any { base.pixels[y * base.width + it] != before[y * base.width + it] } })
    }

    @Test
    fun theSameSceneAtTwoSizesLooksTheSame() {
        fun scene(w: Int, h: Int): ArraySurface {
            val base = photo(w, h) { x, y -> TestImages.argb(x * 255 / (w - 1), y * 255 / (h - 1), 100) }
            val size = 120
            val picture = image(size, size) { x, y -> TestImages.argb(255 - x * 2, y * 2, 160) }
            val l = layer(size, size, LayerTransform.create(0.55f, 0.45f, 0.5f, 30f), opacity = 70, blend = BlendMode.SOFT_LIGHT)
            val mask = MaskRenderer.render(
                LayerMask(false, listOf(MaskOp.Stroke(MaskMode.HIDE, listOf(MaskPoint(0.3f, 0.3f), MaskPoint(0.7f, 0.7f)), 0.15f, 20, 100))),
                size, size,
            )
            LayerCompositor.compositeLayer(base, CompositeLayer(l, picture, mask))
            return base
        }
        val small = scene(80, 60)
        val large = scene(320, 240)
        var total = 0L
        for (y in 0 until 60) for (x in 0 until 80) {
            val a = px(small, x, y)
            val b = px(large, x * 4 + 2, y * 4 + 2)
            for (shift in intArrayOf(16, 8, 0)) total += abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF))
        }
        val mean = total / (80.0 * 60.0 * 3.0)
        assertTrue("mean difference $mean", mean < 3.0)
    }

    @Test
    fun reducingAPictureAveragesItsBlocks() {
        val picture = image(4, 2) { x, _ -> if (x < 2) red else blue }
        val r = picture.reducedBy(2)
        assertEquals(2, r.width)
        assertEquals(1, r.height)
        assertEquals(red, r.argb[0])
        assertEquals(blue, r.argb[1])
        // A see-through pixel does not dim its neighbour's colour.
        val mixed = LayerImage(2, 1, intArrayOf(red, TestImages.argb(0, 0, 0, 0))).reducedBy(2)
        assertEquals(TestImages.argb(255, 0, 0, 128), mixed.argb[0])
        assertEquals(picture, picture.reducedBy(1))
        assertEquals(1, LayerImage.reductionFor(2560, 2000f))
        assertEquals(2, LayerImage.reductionFor(2560, 1000f))
        assertEquals(LayerImage.MAX_REDUCTION, LayerImage.reductionFor(2560, 0f))
    }

    @Test
    fun cancellingStopsBetweenBands() {
        val s = photo(2000, 1200)
        var calls = 0
        try {
            LayerCompositor.compositeLayer(
                s,
                CompositeLayer(layer(100, 60, fitted(2000, 1200, 100, 60)), solid(100, 60, red)),
            ) {
                calls++
                if (calls == 2) throw IllegalStateException("stop")
            }
            throw AssertionError("should have been cancelled")
        } catch (e: IllegalStateException) {
            assertEquals("stop", e.message)
        }
        // The first band was done, the rest was not.
        assertEquals(red, px(s, 5, 0))
        assertEquals(grey, px(s, 5, 1199))
    }
}
