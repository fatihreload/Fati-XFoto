package com.fatih.photoeditor.domain.filter

import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.adjust.TestImages
import com.fatih.photoeditor.domain.adjust.ImagePipeline
import com.fatih.photoeditor.domain.lut.BuiltInLuts
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.LutSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FilterCatalogTest {

    private val width = 48
    private val height = 32
    private val scene = TestImages.scene(width, height)

    private fun spec(id: String, strength: Int): RenderSpec =
        RenderSpec.of(EditState(filter = FilterSelection(id, strength))) { BuiltInLuts.lut(it) }

    private fun render(spec: RenderSpec): IntArray =
        spec.forFinishedPicture(width, height).processAll(scene.copyOf(), height)

    @Test
    fun theCatalogCoversEveryFilterTheSpecificationNames() {
        // Cinematic, Portrait, Vintage, Film, Black and White, Landscape, HDR, Warm, Cool, Matte, professional presets.
        val groups = FilterCatalog.all.map { it.group }.toSet()
        assertEquals(FilterGroup.entries.toSet(), groups)
        for (group in FilterGroup.entries) {
            assertTrue("$group", FilterCatalog.all.count { it.group == group } >= 2)
        }
        assertTrue(FilterCatalog.all.count { it.group == FilterGroup.PROFESSIONAL } >= 5)
    }

    @Test
    fun theBeautyFiltersFlatterSkinSoftenAndKeepTheBrightnessAndTheColour() {
        val beauty = FilterCatalog.all.filter { it.group == FilterGroup.BEAUTY }
        assertTrue("only ${beauty.size} beauty filters", beauty.size >= 8)
        val base = TestImages.meanLuma(scene)
        for (preset in beauty) {
            // Never more texture (it would show every pore), never a darker or colourless picture.
            assertTrue("${preset.id} adds texture", preset.look.effects[EffectKind.TEXTURE] <= 0)
            val out = render(spec(preset.id, 100))
            assertTrue("${preset.id} darkens the picture", TestImages.meanLuma(out) > base - 4.0)
            val gap = out.maxOf { maxOf(abs(TestImages.red(it) - TestImages.green(it)), abs(TestImages.green(it) - TestImages.blue(it))) }
            assertTrue("${preset.id} loses its colour", gap > 10)
        }
    }

    @Test
    fun theObjectFiltersMakeTheSubjectStandOut() {
        val objects = FilterCatalog.all.filter { it.group == FilterGroup.OBJECT }
        assertTrue("only ${objects.size} object filters", objects.size >= 10)
        for (preset in objects) {
            val e = preset.look.effects
            val standsOut = e[EffectKind.SHARPNESS] > 0 || e[EffectKind.GLOW] > 0 || e[EffectKind.BLUR] > 0 || e[EffectKind.CLARITY] > 0
            assertTrue("${preset.id} does nothing for the subject", standsOut)
        }
    }

    @Test
    fun theCreativeEffectsAreUsedByFiltersAndScaleWithTheirStrength() {
        val spotlight = FilterCatalog.find("subject-spotlight")!!.look
        assertEquals(35, spotlight.effects[EffectKind.BLUR])
        assertTrue(spotlight.at(50).effects[EffectKind.BLUR] in 17..18)
        assertTrue(spotlight.at(0).effects.isNone)
        val glass = FilterCatalog.find("glass-skin")!!.look
        assertEquals(22, glass.effects[EffectKind.GLOW])
        assertEquals(11, glass.at(50).effects[EffectKind.GLOW])
    }

    @Test
    fun skinFiltersBrightenOrangeTonesMoreThanBlueOnes() {
        // A skin-like patch: a beauty filter should lift it, not dull it.
        val skin = IntArray(width * height) { TestImages.argb(205, 150, 125) }
        val before = TestImages.meanLuma(skin)
        for (id in listOf("porcelain", "glass-skin", "radiant", "rosy-glow")) {
            val out = spec(id, 100).forFinishedPicture(width, height).processAll(skin.copyOf(), height)
            assertTrue("$id: skin ${TestImages.meanLuma(out)} vs $before", TestImages.meanLuma(out) > before + 1.0)
        }
    }

    @Test
    fun idsAreUniqueAndSafeToSave() {
        val ids = FilterCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (id in ids) {
            assertTrue(id, FilterSelection(id).isValid)
            assertNotNull(FilterCatalog.find(id))
        }
        assertNull(FilterCatalog.find("does-not-exist"))
    }

    @Test
    fun everyLookIsAValidEdit() {
        for (preset in FilterCatalog.all) {
            val grading = preset.look.grading
            assertTrue("${preset.id} grading", grading.isValid)
            grading.lut?.let { assertTrue("${preset.id} lut ${it.id}", it.id in BuiltInLuts.ids) }
            assertFalse("${preset.id} does nothing", spec(preset.id, 100).isIdentity)
        }
    }

    @Test
    fun strengthZeroChangesNothing() {
        for (preset in FilterCatalog.all) {
            val zero = spec(preset.id, 0)
            assertTrue("${preset.id} at 0", zero.isIdentity)
            assertTrue(preset.look.at(0).effects.isNone)
            assertTrue(preset.look.at(0).adjustments.isNone)
        }
    }

    @Test
    fun strengthMakesTheLookStrongerStepByStep() {
        for (preset in FilterCatalog.all) {
            val low = TestImages.difference(scene, render(spec(preset.id, 30)))
            val full = TestImages.difference(scene, render(spec(preset.id, 100)))
            assertTrue("${preset.id}: 30% differs by $low", low > 0.0)
            assertTrue("${preset.id}: 100% ($full) should differ more than 30% ($low)", full > low)
        }
    }

    @Test
    fun fullStrengthKeepsTheLookExactlyAndHalfScalesIt() {
        val portrait = FilterCatalog.find("portrait")!!.look
        assertEquals(portrait, portrait.at(100))
        assertEquals(3, portrait.at(50).adjustments.exposure)
        assertEquals(-10, portrait.at(50).effects[EffectKind.TEXTURE])
    }

    @Test
    fun aScaledCurveStaysAValidCurveAndAFullyScaledOneIsNoCurve() {
        val matte = FilterCatalog.find("matte")!!.look.grading
        assertFalse(matte.curves.isNone)
        val half = matte.scaled(50)
        assertTrue(half.curves.master.isValid)
        assertEquals(45, half.curves.master.points.first().y)
        assertTrue(matte.scaled(0).curves.isNone)
    }

    @Test
    fun blackAndWhiteFiltersReallyDropTheColour() {
        for (id in listOf("bw", "bw-contrast", "bw-soft")) {
            val out = render(spec(id, 100))
            val worst = out.maxOf { maxOf(abs(TestImages.red(it) - TestImages.green(it)), abs(TestImages.green(it) - TestImages.blue(it))) }
            assertTrue("$id leaves colour (max channel gap $worst)", worst <= 2)
        }
    }

    @Test
    fun warmIsWarmerAndCoolIsCoolerThanTheOriginal() {
        fun redMinusBlue(pixels: IntArray) = pixels.map { TestImages.red(it) - TestImages.blue(it) }.average()
        val base = redMinusBlue(scene)
        assertTrue(redMinusBlue(render(spec("warm", 100))) > base + 5)
        assertTrue(redMinusBlue(render(spec("cool", 100))) < base - 5)
    }

    @Test
    fun matteLiftsTheBlacks() {
        val dark = TestImages.gray(width, height, 0)
        val out = spec("matte", 100).forFinishedPicture(width, height).processAll(dark, height)
        assertTrue(TestImages.meanLuma(out) > 15.0)
    }

    @Test
    fun anUnknownOrBrokenFilterIsIgnoredNotACrash() {
        val unknown = RenderSpec.of(EditState(filter = FilterSelection("gone-in-a-later-version", 100))) { null }
        assertTrue(unknown.isIdentity)
        val broken = RenderSpec.of(EditState(filter = FilterSelection("cinematic", 500))) { null }
        assertTrue(broken.isIdentity)
    }

    @Test
    fun theFilterSitsOnTopOfThePersonsOwnEdits() {
        val own = EditState(adjustments = Adjustments(exposure = 20))
        val withFilter = own.copy(filter = FilterSelection("warm", 100))
        val plain = RenderSpec.of(own) { BuiltInLuts.lut(it) }.forFinishedPicture(width, height).processAll(scene.copyOf(), height)
        val both = RenderSpec.of(withFilter) { BuiltInLuts.lut(it) }.forFinishedPicture(width, height).processAll(scene.copyOf(), height)
        // A warm filter mostly shifts colour, so compare the channels, not just the brightness.
        assertTrue(TestImages.colourDifference(plain, both) > 1.0)
        assertTrue(TestImages.colourDifference(scene, plain) > 5.0)
        // The filter really is stacked on the edit: the result is not just the filter alone.
        val alone = RenderSpec.of(EditState(filter = FilterSelection("warm", 100))) { BuiltInLuts.lut(it) }
            .forFinishedPicture(width, height).processAll(scene.copyOf(), height)
        assertTrue(TestImages.colourDifference(alone, both) > 3.0)
    }

    @Test
    fun userEffectsAndFilterEffectsAddUp() {
        val state = EditState(
            effects = Effects.None.with(EffectKind.CLARITY, 10),
            filter = FilterSelection("hdr", 100),
        )
        val spec = RenderSpec.of(state) { null }
        assertEquals(55, spec.effects[EffectKind.CLARITY])
    }

    @Test
    fun aMissingUserLutIsReportedAndSkipped() {
        val state = EditState(grading = ColorGrading(lut = LutSelection("u-gone", 100)))
        val spec = RenderSpec.of(state) { null }
        assertTrue(spec.lutMissing)
        assertTrue(spec.isIdentity)
        assertFalse(RenderSpec.of(EditState()) { null }.lutMissing)
    }

    @Test
    fun thumbnailsOfEveryFilterCanBeMadeFast() {
        // 26 small pictures through the whole pipeline: the filter strip does this on every edit.
        val small = TestImages.scene(96, 64)
        val started = System.nanoTime()
        for (preset in FilterCatalog.all) {
            val pipeline: ImagePipeline = spec(preset.id, 100).forFinishedPicture(96, 64)
            pipeline.processAll(small.copyOf(), 64)
        }
        val millis = (System.nanoTime() - started) / 1_000_000
        assertTrue("took $millis ms", millis < 3000)
    }
}
