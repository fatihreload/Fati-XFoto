package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.Orientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RenderSpecTest {

    private val turned = Orientation(1, true)
    private val crop = CropRect(0.1f, 0.1f, 0.9f, 0.8f)

    @Test
    fun turningAndCroppingDoNotChangeThePreviewKeyWhileNoEffectIsOn() {
        val plain = EditState(adjustments = Adjustments(exposure = 10), filter = FilterSelection("warm", 80))
        assertEquals(RenderSpec.previewKey(plain), RenderSpec.previewKey(plain.copy(orientation = turned, crop = crop)))
    }

    @Test
    fun theyDoChangeItOnceAnEffectIsOn() {
        val withEffect = EditState(effects = Effects.None.with(EffectKind.VIGNETTE, -30))
        assertNotEquals(RenderSpec.previewKey(withEffect), RenderSpec.previewKey(withEffect.copy(orientation = turned)))
        assertNotEquals(RenderSpec.previewKey(withEffect), RenderSpec.previewKey(withEffect.copy(crop = crop)))
    }

    @Test
    fun aFilterThatBringsItsOwnEffectsCountsToo() {
        // hdr carries clarity, so its result depends on the frame; warm carries no effect at all.
        val hdr = EditState(filter = FilterSelection("hdr", 100))
        assertNotEquals(RenderSpec.previewKey(hdr), RenderSpec.previewKey(hdr.copy(crop = crop)))
        // At strength 0 the look is nothing, so nothing depends on the frame.
        val off = EditState(filter = FilterSelection("hdr", 0))
        assertEquals(RenderSpec.previewKey(off), RenderSpec.previewKey(off.copy(crop = crop)))
    }

    @Test
    fun theKeyStillSeesEveryColourEdit() {
        val base = EditState()
        assertNotEquals(RenderSpec.previewKey(base), RenderSpec.previewKey(base.copy(adjustments = Adjustments(exposure = 1))))
        assertNotEquals(RenderSpec.previewKey(base), RenderSpec.previewKey(base.copy(filter = FilterSelection("bw", 100))))
        assertNotEquals(RenderSpec.previewKey(base), RenderSpec.previewKey(base.copy(effects = Effects.None.with(EffectKind.GRAIN, 5))))
        assertNotEquals(
            RenderSpec.previewKey(base.copy(filter = FilterSelection("bw", 100))),
            RenderSpec.previewKey(base.copy(filter = FilterSelection("bw", 60))),
        )
    }

    @Test
    fun theTablesAStateNeedsAreItsOwnAndTheFiltersWithoutDuplicates() {
        assertEquals(emptyList<String>(), RenderSpec.lutIdsOf(EditState()))
        val own = EditState(grading = ColorGrading(lut = LutSelection("abc123", 80)))
        assertEquals(listOf("abc123"), RenderSpec.lutIdsOf(own))
        val both = own.copy(filter = FilterSelection("cinematic", 100))
        assertEquals(listOf("abc123", "builtin:cinematic"), RenderSpec.lutIdsOf(both))
        val same = EditState(
            grading = ColorGrading(lut = LutSelection("builtin:cinematic", 50)),
            filter = FilterSelection("cinematic", 100),
        )
        assertEquals(listOf("builtin:cinematic"), RenderSpec.lutIdsOf(same))
        // An unknown or broken filter needs nothing.
        assertEquals(emptyList<String>(), RenderSpec.lutIdsOf(EditState(filter = FilterSelection("gone", 100))))
        assertEquals(emptyList<String>(), RenderSpec.lutIdsOf(EditState(filter = FilterSelection("cinematic", 900))))
    }

    @Test
    fun pixelEditsAreSeparateFromTurningAndCropping() {
        assertTrue(EditState().hasNoPixelEdits)
        assertTrue(EditState(orientation = turned, crop = crop).hasNoPixelEdits)
        assertFalse(EditState(filter = FilterSelection("bw", 100)).hasNoPixelEdits)
        assertFalse(EditState(effects = Effects.None.with(EffectKind.CLARITY, 5)).hasNoPixelEdits)
        assertFalse(EditState(adjustments = Adjustments(exposure = 5)).hasNoPixelEdits)
    }
}
