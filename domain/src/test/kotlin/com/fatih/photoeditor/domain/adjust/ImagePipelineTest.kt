package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.geometry.Affine
import com.fatih.photoeditor.domain.geometry.FrameInfo
import com.fatih.photoeditor.domain.geometry.PixelRect
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.Orientation
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ImagePipelineTest {

    private fun fx(vararg values: Pair<EffectKind, Int>): Effects =
        values.fold(Effects.None) { result, (kind, value) -> result.with(kind, value) }

    private fun pipeline(
        effects: Effects,
        width: Int,
        height: Int,
        color: PixelPipeline = PixelPipeline(),
    ) = ImagePipeline(color, effects, FrameInfo.identity(width, height), width)

    private fun run(effects: Effects, pixels: IntArray, width: Int, color: PixelPipeline = PixelPipeline()): IntArray =
        pipeline(effects, width, pixels.size / width, color).processAll(pixels.copyOf(), pixels.size / width)

    private val allEffects = fx(
        EffectKind.NOISE_REDUCTION to 40,
        EffectKind.CLARITY to 30,
        EffectKind.TEXTURE to 25,
        EffectKind.SHARPNESS to 50,
        EffectKind.DEHAZE to 40,
        EffectKind.VIGNETTE to -40,
        EffectKind.GRAIN to 30,
    )

    // ---- the invariant that makes banded, multi-threaded rendering safe ---------------------

    /** Renders [pixels] in bands of [bandRows] rows, exactly as the renderer does. */
    private fun banded(pipeline: ImagePipeline, pixels: IntArray, width: Int, height: Int, bandRows: Int): IntArray {
        val analysis = pipeline.analyse { y, rows, into -> System.arraycopy(pixels, y * width, into, 0, rows * width) }
        val scratch = ImagePipeline.Scratch()
        val result = IntArray(pixels.size)
        var y0 = 0
        while (y0 < height) {
            val y1 = minOf(height, y0 + bandRows)
            val above = minOf(pipeline.halo, y0)
            val below = minOf(pipeline.halo, height - y1)
            val input = pixels.copyOfRange((y0 - above) * width, (y1 + below) * width)
            val output = IntArray((y1 - y0) * width)
            pipeline.processBand(y0, y1, above, below, input, output, analysis, scratch)
            System.arraycopy(output, 0, result, y0 * width, output.size)
            y0 = y1
        }
        return result
    }

    @Test
    fun anyBandSizeGivesExactlyTheSameResultAsTheWholePicture() {
        val width = 37
        val height = 61
        val source = TestImages.scene(width, height).also { p ->
            // A little noise so every effect has something to do.
            val noise = TestImages.noisyGray(width, height, 0, 6)
            for (i in p.indices) {
                val n = TestImages.red(noise[i]) - 0
                p[i] = TestImages.argb(
                    (TestImages.red(p[i]) + n - 3).coerceIn(0, 255),
                    (TestImages.green(p[i]) + n - 3).coerceIn(0, 255),
                    (TestImages.blue(p[i]) + n - 3).coerceIn(0, 255),
                )
            }
        }
        val color = PixelPipeline(Adjustments(exposure = 10, contrast = 15, saturation = 10))
        val pipeline = pipeline(allEffects, width, height, color)
        assertTrue("needs neighbours", pipeline.halo > 0)
        val whole = pipeline.processAll(source.copyOf(), height)
        for (bandRows in listOf(1, 2, 3, 5, 7, 16, 30, 61, 100)) {
            assertArrayEquals("band of $bandRows rows", whole, banded(pipeline, source, width, height, bandRows))
        }
    }

    @Test
    fun theSameHoldForALargerRadiusAndForAnAbsurdlyTallNarrowPicture() {
        val width = 3
        val height = 90
        val source = TestImages.random(width, height, seed = 3).map { it or (0xFF shl 24) }.toIntArray()
        val pipeline = ImagePipeline(
            PixelPipeline(),
            fx(EffectKind.TEXTURE to 80, EffectKind.SHARPNESS to 80, EffectKind.NOISE_REDUCTION to 80),
            FrameInfo.identity(4000, 3000), // long side 4000: the large radii
            width,
        )
        val whole = pipeline.processAll(source.copyOf(), height)
        for (bandRows in listOf(1, 4, 9, 90)) {
            assertArrayEquals("band of $bandRows rows", whole, banded(pipeline, source, width, height, bandRows))
        }
    }

    // ---- nothing on, nothing changes -----------------------------------------------------------

    @Test
    fun withoutEffectsOrColourEditsThePicturePassesThroughUnchanged() {
        val source = TestImages.random(16, 16)
        val out = run(Effects.None, source, 16)
        assertArrayEquals(source, out)
        assertTrue(pipeline(Effects.None, 16, 16).isIdentity)
        assertEquals(0, pipeline(Effects.None, 16, 16).halo)
    }

    @Test
    fun shapeSlidersWithoutAnAmountChangeNothing() {
        val source = TestImages.scene(30, 20)
        val shaped = fx(EffectKind.VIGNETTE_MIDPOINT to 90, EffectKind.VIGNETTE_FEATHER to 5, EffectKind.GRAIN_SIZE to 100)
        assertArrayEquals(source, run(shaped, source, 30))
    }

    @Test
    fun noAnalysisIsBuiltWhenNothingNeedsIt() {
        val source = TestImages.scene(20, 20)
        val plain = pipeline(fx(EffectKind.SHARPNESS to 50, EffectKind.VIGNETTE to -20), 20, 20)
        assertNull(plain.analyse { y, rows, into -> System.arraycopy(source, y * 20, into, 0, rows * 20) })
        val clear = pipeline(fx(EffectKind.CLARITY to 20), 20, 20)
        assertNotNull(clear.analyse { y, rows, into -> System.arraycopy(source, y * 20, into, 0, rows * 20) })
        // Negative dehaze adds a fixed veil and needs no map; positive dehaze needs one.
        assertNull(pipeline(fx(EffectKind.DEHAZE to -30), 20, 20).analyse { _, _, _ -> })
    }

    // ---- sharpness, texture, clarity ---------------------------------------------------------------

    private fun stepEdge(width: Int, height: Int, dark: Int, bright: Int): IntArray =
        IntArray(width * height) { if (it % width < width / 2) TestImages.argb(dark, dark, dark) else TestImages.argb(bright, bright, bright) }

    @Test
    fun sharpnessOvershootsAtAnEdgeAndLeavesFlatAreasAlone() {
        val width = 40
        val source = stepEdge(width, 10, 80, 170)
        val out = run(fx(EffectKind.SHARPNESS to 60), source, width)
        val row = 5 * width
        assertTrue("bright side of the edge gets brighter", TestImages.red(out[row + 20]) > 170)
        assertTrue("dark side of the edge gets darker", TestImages.red(out[row + 19]) < 80)
        assertEquals(80, TestImages.red(out[row + 3]))
        assertEquals(170, TestImages.red(out[row + 37]))
    }

    @Test
    fun sharpnessDoesNotTurnTinyNoiseIntoTexture() {
        val source = TestImages.noisyGray(40, 40, 128, 1)
        val out = run(fx(EffectKind.SHARPNESS to 100), source, 40)
        assertTrue(TestImages.difference(source, out) < 0.6)
    }

    @Test
    fun positiveTextureAddsLocalContrastAndNegativeTextureSmooths() {
        val source = TestImages.noisyGray(48, 48, 128, 12)
        val before = TestImages.stdDev(source)
        assertTrue(TestImages.stdDev(run(fx(EffectKind.TEXTURE to 80), source, 48)) > before)
        assertTrue(TestImages.stdDev(run(fx(EffectKind.TEXTURE to -80), source, 48)) < before * 0.8)
    }

    private fun checker(width: Int, height: Int, cell: Int, low: Int, high: Int): IntArray =
        IntArray(width * height) {
            val v = if (((it % width) / cell + (it / width) / cell) % 2 == 0) low else high
            TestImages.argb(v, v, v)
        }

    @Test
    fun clarityRaisesLocalContrastAndNegativeClarityLowersIt() {
        val source = checker(96, 96, 8, 100, 150)
        val before = TestImages.stdDev(source)
        assertTrue(TestImages.stdDev(run(fx(EffectKind.CLARITY to 70), source, 96)) > before * 1.2)
        assertTrue(TestImages.stdDev(run(fx(EffectKind.CLARITY to -70), source, 96)) < before * 0.9)
    }

    @Test
    fun clarityBarelyTouchesPureHighlightsAndShadows() {
        // Midtones are the target: a pure white and a pure black area next to each other stay put.
        val width = 60
        val source = IntArray(width * 20) { if (it % width < 30) TestImages.argb(0, 0, 0) else TestImages.argb(255, 255, 255) }
        val out = run(fx(EffectKind.CLARITY to 100), source, width)
        assertEquals(0, TestImages.red(out[5 * width + 5]))
        assertEquals(255, TestImages.red(out[5 * width + 55]))
    }

    // ---- noise reduction -------------------------------------------------------------------------------

    @Test
    fun noiseReductionSmoothsFlatNoiseButKeepsAStrongEdge() {
        val width = 60
        val height = 30
        val random = kotlin.random.Random(5)
        val source = IntArray(width * height) {
            val base = if (it % width < width / 2) 60 else 190
            val v = (base + random.nextInt(-9, 10)).coerceIn(0, 255)
            TestImages.argb(v, v, v)
        }
        val out = run(fx(EffectKind.NOISE_REDUCTION to 60), source, width)

        fun region(pixels: IntArray, x0: Int, x1: Int) =
            IntArray((x1 - x0) * height) { pixels[(it / (x1 - x0)) * width + x0 + it % (x1 - x0)] }
        assertTrue(TestImages.stdDev(region(out, 4, 24)) < TestImages.stdDev(region(source, 4, 24)) * 0.6)
        assertTrue(TestImages.stdDev(region(out, 36, 56)) < TestImages.stdDev(region(source, 36, 56)) * 0.6)
        // The edge is not smeared: the pixel just left of it is still dark, just right still bright.
        assertTrue(TestImages.red(out[10 * width + 29]) < 90)
        assertTrue(TestImages.red(out[10 * width + 30]) > 160)
    }

    // ---- vignette ---------------------------------------------------------------------------------------

    @Test
    fun aNegativeVignetteDarkensTheCornersAndLeavesTheCentre() {
        val w = 40
        val h = 30
        val out = run(fx(EffectKind.VIGNETTE to -80), TestImages.gray(w, h, 150), w)
        val centre = TestImages.red(out[(h / 2) * w + w / 2])
        val corner = TestImages.red(out[0])
        assertEquals(150, centre)
        assertTrue("corner $corner", corner < 90)
        // The four corners are alike.
        val corners = listOf(0, w - 1, (h - 1) * w, h * w - 1).map { TestImages.red(out[it]) }
        assertTrue(corners.max() - corners.min() <= 1)
    }

    @Test
    fun aPositiveVignetteLightensTheCorners() {
        val out = run(fx(EffectKind.VIGNETTE to 70), TestImages.gray(40, 30, 100), 40)
        assertTrue(TestImages.red(out[0]) > 150)
        assertEquals(100, TestImages.red(out[15 * 40 + 20]))
    }

    @Test
    fun midpointAndFeatherShapeTheVignette() {
        val w = 60
        val h = 60
        val gray = TestImages.gray(w, h, 150)
        val wide = run(fx(EffectKind.VIGNETTE to -80, EffectKind.VIGNETTE_MIDPOINT to 10), gray, w)
        val tight = run(fx(EffectKind.VIGNETTE to -80, EffectKind.VIGNETTE_MIDPOINT to 90), gray, w)
        // Halfway between the centre and a corner: a low midpoint already darkens, a high one does not.
        val probe = 15 * w + 15
        assertTrue(TestImages.red(wide[probe]) < TestImages.red(tight[probe]))
    }

    @Test
    fun theVignetteFollowsTheCropFrameForEveryOrientation() {
        val width = 40
        val height = 30
        val source = TestImages.scene(width, height)
        val effects = fx(EffectKind.VIGNETTE to -70, EffectKind.VIGNETTE_MIDPOINT to 30)
        val crop = CropRect(0.1f, 0.15f, 0.85f, 0.9f)
        for (turns in 0..3) for (mirrored in listOf(false, true)) {
            val state = EditState(Orientation(turns, mirrored), crop)
            val plan = RenderGeometry.plan(width, height, state)

            // Preview way: effects on the whole upright photo, placed by the frame.
            val preview = RenderSpec(PixelPipeline(), effects, state.orientation, state.crop)
                .forWholePhoto(width, height)
                .processAll(source.copyOf(), height)
            // Export way: turn and crop first, then effects on the finished picture.
            val finished = RenderSpec(PixelPipeline(), effects, state.orientation, state.crop)
                .forFinishedPicture(plan.outputWidth, plan.outputHeight)
                .processAll(turned(source, width, height, plan.transform, plan.outputWidth, plan.outputHeight), plan.outputHeight)
            val previewTurned = turned(preview, width, height, plan.transform, plan.outputWidth, plan.outputHeight)

            val worst = finished.indices.maxOf { abs(TestImages.luma(finished[it]) - TestImages.luma(previewTurned[it])) }
            assertTrue("turns=$turns mirrored=$mirrored differ by up to $worst", worst <= 1.5)
        }
    }

    /** Moves every source pixel to where [transform] says it ends up; what the geometry renderer does for right angles. */
    private fun turned(source: IntArray, width: Int, height: Int, transform: Affine, outWidth: Int, outHeight: Int): IntArray {
        val out = IntArray(outWidth * outHeight)
        for (y in 0 until height) for (x in 0 until width) {
            val ox = Math.floor(transform.mapX(x + 0.5f, y + 0.5f).toDouble()).toInt()
            val oy = Math.floor(transform.mapY(x + 0.5f, y + 0.5f).toDouble()).toInt()
            if (ox in 0 until outWidth && oy in 0 until outHeight) out[oy * outWidth + ox] = source[y * width + x]
        }
        return out
    }

    @Test
    fun noiseReductionRemovesColourSpeckle() {
        val random = kotlin.random.Random(7)
        val source = IntArray(40 * 40) {
            TestImages.argb(128 + random.nextInt(-20, 21), 128, 128 + random.nextInt(-20, 21))
        }
        val out = run(fx(EffectKind.NOISE_REDUCTION to 60), source, 40)
        fun speckle(p: IntArray) = p.sumOf { kotlin.math.abs(TestImages.red(it) - TestImages.green(it)) }
        assertTrue(speckle(out) < speckle(source) / 4)
    }

    // ---- grain ----------------------------------------------------------------------------------------------

    @Test
    fun grainAddsTheSameNoiseEveryTime() {
        val gray = TestImages.gray(64, 64, 128)
        val a = run(fx(EffectKind.GRAIN to 50), gray, 64)
        val b = run(fx(EffectKind.GRAIN to 50), gray, 64)
        assertArrayEquals(a, b)
        assertTrue(TestImages.stdDev(a) > 2.0)
    }

    @Test
    fun moreGrainMeansMoreNoise() {
        val gray = TestImages.gray(64, 64, 128)
        val light = TestImages.stdDev(run(fx(EffectKind.GRAIN to 20), gray, 64))
        val heavy = TestImages.stdDev(run(fx(EffectKind.GRAIN to 90), gray, 64))
        assertTrue("$light vs $heavy", heavy > light * 2)
    }

    @Test
    fun grainSizeChangesTheLookNotTheAmount() {
        // A 200 px strip cut out of a 4000 px wide frame, so the grain cells are several pixels wide.
        val width = 200
        val height = 40
        val gray = TestImages.gray(width, height, 128)
        fun grained(size: Int): IntArray = ImagePipeline(
            PixelPipeline(),
            fx(EffectKind.GRAIN to 60, EffectKind.GRAIN_SIZE to size),
            FrameInfo.identity(4000, 3000),
            width,
        ).processAll(gray.copyOf(), height)
        val fine = grained(0)
        val coarse = grained(100)
        // Coarse grain changes slowly from pixel to pixel; fine grain jumps around.
        fun roughness(p: IntArray) = (1 until p.size).map { abs(TestImages.luma(p[it]) - TestImages.luma(p[it - 1])) }.average()
        assertTrue("fine ${roughness(fine)} coarse ${roughness(coarse)}", roughness(coarse) < roughness(fine) * 0.6)
        // Both are visible grain.
        assertTrue(TestImages.stdDev(fine) > 2.0)
        assertTrue(TestImages.stdDev(coarse) > 2.0)
    }

    @Test
    fun grainIsStrongestInTheMidtones() {
        val dark = TestImages.stdDev(run(fx(EffectKind.GRAIN to 100), TestImages.gray(64, 64, 8), 64))
        val mid = TestImages.stdDev(run(fx(EffectKind.GRAIN to 100), TestImages.gray(64, 64, 128), 64))
        assertTrue(mid > dark)
    }

    // ---- dehaze ---------------------------------------------------------------------------------------------

    private fun hazy(width: Int, height: Int): IntArray {
        val clear = TestImages.scene(width, height)
        return IntArray(clear.size) {
            val p = clear[it]
            fun mix(c: Int) = (c * 0.55f + 215f * 0.45f).toInt()
            TestImages.argb(mix(TestImages.red(p)), mix(TestImages.green(p)), mix(TestImages.blue(p)))
        }
    }

    @Test
    fun dehazeRestoresContrastToAHazyPicture() {
        val source = hazy(64, 48)
        val out = run(fx(EffectKind.DEHAZE to 80), source, 64)
        assertTrue(TestImages.stdDev(out) > TestImages.stdDev(source) * 1.3)
        assertTrue(TestImages.meanLuma(out) < TestImages.meanLuma(source))
    }

    @Test
    fun negativeDehazeAddsHaze() {
        val source = TestImages.scene(64, 48)
        val out = run(fx(EffectKind.DEHAZE to -80), source, 64)
        assertTrue(TestImages.stdDev(out) < TestImages.stdDev(source) * 0.8)
    }

    // ---- safety ---------------------------------------------------------------------------------------------

    @Test
    fun alphaIsNeverTouchedAndExtremeSettingsDoNotBreakAnything() {
        val width = 23
        val height = 17
        val source = TestImages.random(width, height)
        val extreme = fx(
            EffectKind.NOISE_REDUCTION to 100, EffectKind.CLARITY to 100, EffectKind.TEXTURE to 100,
            EffectKind.SHARPNESS to 100, EffectKind.DEHAZE to 100, EffectKind.VIGNETTE to -100, EffectKind.GRAIN to 100,
        )
        for (effects in listOf(extreme, extreme.with(EffectKind.CLARITY, -100).with(EffectKind.TEXTURE, -100).with(EffectKind.DEHAZE, -100).with(EffectKind.VIGNETTE, 100))) {
            val out = run(effects, source, width)
            for (i in source.indices) assertEquals("alpha of pixel $i", source[i] ushr 24, out[i] ushr 24)
        }
    }

    @Test
    fun tinyPicturesWork() {
        for ((w, h) in listOf(1 to 1, 2 to 1, 1 to 5, 3 to 3)) {
            val out = run(allEffects, TestImages.scene(w, h), w)
            assertEquals(w * h, out.size)
        }
    }

    @Test
    fun colourEditsRunBeforeTheEffects() {
        // A colour edit that darkens, then a sharpen at an edge: both must show.
        val width = 40
        val source = stepEdge(width, 10, 120, 200)
        val color = PixelPipeline(Adjustments.None.withValue(AdjustmentKind.EXPOSURE, -50))
        val darker = run(Effects.None, source, width, color)
        assertTrue(TestImages.red(darker[5 * width + 3]) < 120)
        val both = run(fx(EffectKind.SHARPNESS to 60), source, width, color)
        assertTrue(TestImages.red(both[5 * width + 20]) > TestImages.red(darker[5 * width + 20]))
    }

    @Test
    fun theHaloGrowsWithTheEffectsThatNeedNeighbours() {
        assertEquals(0, pipeline(fx(EffectKind.VIGNETTE to -30, EffectKind.GRAIN to 30, EffectKind.CLARITY to 30, EffectKind.DEHAZE to 30), 100, 100).halo)
        val sharp = pipeline(fx(EffectKind.SHARPNESS to 30), 100, 100).halo
        val both = pipeline(fx(EffectKind.SHARPNESS to 30, EffectKind.NOISE_REDUCTION to 30), 100, 100).halo
        assertTrue(sharp >= 1)
        assertTrue(both > sharp)
    }

    // ---- creative effects (the "Effect" section) ------------------------------------------------------

    private val creative = fx(
        EffectKind.GLOW to 70,
        EffectKind.BLUR to 80,
        EffectKind.RGB_SPLIT to 90,
        EffectKind.FADE to 30,
        EffectKind.DUOTONE to 50,
        EffectKind.DUOTONE_HUE to 40,
    )

    @Test
    fun creativeEffectsGiveTheSameResultInAnyBand() {
        val width = 29
        val height = 83
        val source = TestImages.scene(width, height).also { p ->
            val noise = TestImages.noisyGray(width, height, 0, 12)
            for (i in p.indices) {
                val n = TestImages.red(noise[i]) - 6
                p[i] = TestImages.argb(
                    (TestImages.red(p[i]) + n).coerceIn(0, 255),
                    (TestImages.green(p[i]) + n).coerceIn(0, 255),
                    (TestImages.blue(p[i]) + n).coerceIn(0, 255),
                )
            }
        }
        val everything = creative.with(EffectKind.NOISE_REDUCTION, 40).with(EffectKind.SHARPNESS, 40).with(EffectKind.GRAIN, 30)
        val color = PixelPipeline(Adjustments(exposure = 10, saturation = 10))
        // The picture is small but stands for a large one (long side 4000), so the radii are at their largest;
        // once upright, once turned a quarter and mirrored, so a shift along the frame is a shift across the rows.
        val upright = FrameInfo.identity(4000, 3000)
        val turned = FrameInfo(Affine(0f, -1f, 3000f, 1f, 0f, 0f), 4000, 3000, PixelRect(0, 0, width, height))
        val mirrored = FrameInfo(Affine(0f, 1f, 0f, -1f, 0f, 4000f), 3000, 4000, PixelRect(0, 0, width, height))
        for ((name, frame) in listOf("upright" to upright, "turned" to turned, "mirrored" to mirrored)) {
            val pipeline = ImagePipeline(color, everything, frame, width)
            assertTrue("$name needs neighbours", pipeline.halo > 20)
            val whole = pipeline.processAll(source.copyOf(), height)
            for (bandRows in listOf(1, 4, 9, 33, 83)) {
                assertArrayEquals("$name, band of $bandRows rows", whole, banded(pipeline, source, width, height, bandRows))
            }
        }
    }

    @Test
    fun theHaloStaysSmallEnoughForTheBandsOfTheRenderer() {
        // The renderer cuts bands of at most 64 rows and needs a halo that fits in one.
        val huge = ImagePipeline(PixelPipeline(), creative.with(EffectKind.NOISE_REDUCTION, 100), FrameInfo.identity(12000, 9000), 12000)
        assertTrue("halo ${huge.halo}", huge.halo in 1..64)
    }

    @Test
    fun onlyTheEffectsThatLookAtNeighboursNeedAHalo() {
        assertEquals(0, pipeline(fx(EffectKind.FADE to 50, EffectKind.DUOTONE to 50), 100, 100).halo)
        for (kind in listOf(EffectKind.GLOW, EffectKind.BLUR, EffectKind.RGB_SPLIT)) {
            assertTrue("$kind", pipeline(fx(kind to 50), 100, 100).halo >= 1)
        }
    }

    @Test
    fun creativeShapeSlidersWithoutAnAmountChangeNothing() {
        val source = TestImages.scene(30, 20)
        assertArrayEquals(source, run(fx(EffectKind.DUOTONE_HUE to 10), source, 30))
    }

    @Test
    fun fadeLiftsTheBlacksAndKeepsTheWhites() {
        val source = intArrayOf(TestImages.argb(0, 0, 0), TestImages.argb(255, 255, 255), TestImages.argb(128, 128, 128))
        val out = run(fx(EffectKind.FADE to 100), source, 3)
        assertEquals(56, TestImages.red(out[0]))
        assertEquals(255, TestImages.red(out[1]))
        val mid = TestImages.red(out[2])
        assertTrue("mid $mid", mid > 128)
        val half = run(fx(EffectKind.FADE to 50), source, 3)
        assertTrue(TestImages.red(half[0]) in 20..40)
    }

    @Test
    fun duotoneTurnsShadowsAndHighlightsIntoTwoTones() {
        val source = intArrayOf(TestImages.argb(0, 0, 0), TestImages.argb(255, 255, 255))
        val red = run(fx(EffectKind.DUOTONE to 100, EffectKind.DUOTONE_HUE to 0), source, 2)
        // Shadows take the hue itself (red), highlights its light neighbour: neither is neutral any more.
        assertTrue(TestImages.red(red[0]) > TestImages.green(red[0]) + 20)
        assertTrue(TestImages.luma(red[1]) > TestImages.luma(red[0]) + 100)
        assertTrue(TestImages.red(red[1]) != TestImages.blue(red[1]))
        val blue = run(fx(EffectKind.DUOTONE to 100, EffectKind.DUOTONE_HUE to 220), source, 2)
        assertTrue(TestImages.blue(blue[0]) > TestImages.red(blue[0]) + 20)
        // Half the amount stays between the picture and the full effect.
        val half = run(fx(EffectKind.DUOTONE to 50, EffectKind.DUOTONE_HUE to 0), source, 2)
        assertTrue(TestImages.red(half[0]) in 1 until TestImages.red(red[0]))
    }

    @Test
    fun glowOnlyBloomsTheBrightParts() {
        val dark = TestImages.gray(20, 20, 30)
        assertArrayEquals(dark, run(fx(EffectKind.GLOW to 100), dark, 20))
        val bright = TestImages.gray(20, 20, 230)
        val glowing = run(fx(EffectKind.GLOW to 100), bright, 20)
        assertTrue(TestImages.red(glowing[10 * 20 + 10]) > 240)
        val weaker = run(fx(EffectKind.GLOW to 30), bright, 20)
        assertTrue(TestImages.red(weaker[10 * 20 + 10]) in 231 until TestImages.red(glowing[10 * 20 + 10]))
    }

    @Test
    fun theEdgeBlurLeavesTheMiddleSharpAndSoftensTheEdges() {
        val width = 80
        val height = 80
        val source = TestImages.random(width, height).map { it or (0xFF shl 24) }.toIntArray()
        val out = run(fx(EffectKind.BLUR to 100), source, width)
        // Near the middle nothing moves at all.
        for (y in 36..44) for (x in 36..44) assertEquals("($x,$y)", source[y * width + x], out[y * width + x])
        // In a corner the speckle is smoothed away.
        fun corner(pixels: IntArray) = IntArray(100) { pixels[(it / 10) * width + it % 10] }
        assertTrue(TestImages.stdDev(corner(out)) < TestImages.stdDev(corner(source)) * 0.6)
    }

    @Test
    fun anEvenAmountOfBlurDoesNotShiftTheBrightnessOfFlatAreas() {
        val flat = TestImages.gray(60, 60, 140)
        assertArrayEquals(flat, run(fx(EffectKind.BLUR to 100), flat, 60))
    }

    @Test
    fun rgbSplitFringesTheEdgesAndLeavesTheMiddleAlone() {
        val width = 100
        val height = 20
        // A white bar on black, near the right edge of the frame.
        val source = IntArray(width * height) { i -> if (i % width in 80..84) TestImages.argb(255, 255, 255) else TestImages.argb(0, 0, 0) }
        val out = run(fx(EffectKind.RGB_SPLIT to 100), source, width)
        val row = 10 * width
        // Left of the bar, red reaches in from the bar; right of it, blue does. Green never moves.
        assertTrue(TestImages.red(out[row + 79]) > 100 && TestImages.blue(out[row + 79]) == 0)
        assertTrue(TestImages.blue(out[row + 85]) > 100 && TestImages.red(out[row + 85]) == 0)
        for (x in 0 until width) assertEquals(TestImages.green(source[row + x]), TestImages.green(out[row + x]))
        // The exact middle of the frame has no shift.
        val grey = TestImages.scene(width, height)
        val middle = run(fx(EffectKind.RGB_SPLIT to 100), grey, width)
        assertEquals(grey[row + 50], middle[row + 50])
    }

    @Test
    fun theSplitAndTheBlurFollowTheCropFrameForEveryOrientation() {
        val width = 120
        val height = 90
        val source = TestImages.scene(width, height)
        val effects = fx(EffectKind.RGB_SPLIT to 100, EffectKind.BLUR to 100)
        val crop = CropRect(0.1f, 0.15f, 0.85f, 0.9f)
        for (turns in 0..3) for (mirrored in listOf(false, true)) {
            val state = EditState(Orientation(turns, mirrored), crop)
            val plan = RenderGeometry.plan(width, height, state)
            val preview = RenderSpec(PixelPipeline(), effects, state.orientation, state.crop)
                .forWholePhoto(width, height)
                .processAll(source.copyOf(), height)
            val finished = RenderSpec(PixelPipeline(), effects, state.orientation, state.crop)
                .forFinishedPicture(plan.outputWidth, plan.outputHeight)
                .processAll(turned(source, width, height, plan.transform, plan.outputWidth, plan.outputHeight), plan.outputHeight)
            val previewTurned = turned(preview, width, height, plan.transform, plan.outputWidth, plan.outputHeight)

            // Edges of the picture may differ by a pixel of shift, so judge how many pixels differ at all.
            val far = finished.indices.count { abs(TestImages.luma(finished[it]) - TestImages.luma(previewTurned[it])) > 12 }
            assertTrue("turns=$turns mirrored=$mirrored: $far of ${finished.size} pixels differ", far < finished.size / 50)
        }
    }

    @Test
    fun theHslColoursAreRight() {
        fun near(expected: FloatArray, actual: FloatArray) {
            for (i in 0..2) assertEquals(expected[i].toDouble(), actual[i].toDouble(), 0.01)
        }
        near(floatArrayOf(1f, 0f, 0f), hslToRgb(0f, 1f, 0.5f))
        near(floatArrayOf(0f, 1f, 0f), hslToRgb(120f, 1f, 0.5f))
        near(floatArrayOf(0f, 0f, 1f), hslToRgb(240f, 1f, 0.5f))
        near(floatArrayOf(0.5f, 0.5f, 0.5f), hslToRgb(77f, 0f, 0.5f))
        near(hslToRgb(10f, 0.6f, 0.4f), hslToRgb(370f, 0.6f, 0.4f))
    }
}
