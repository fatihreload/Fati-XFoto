package com.fatih.photoeditor.domain.editor

import com.fatih.photoeditor.domain.design.DesignFixtures
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.Orientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BasePhotoSwapTest {

    private val turned = Orientation(quarterTurns = 1)
    private val crop = CropRect(0.1f, 0.2f, 0.9f, 0.8f)

    @Test
    fun anUntouchedPhotoStaysUntouched() {
        assertTrue(BasePhotoSwap.carriedState(EditState.Original).isOriginal)
    }

    @Test
    fun pixelEditsAreDroppedBecauseTheAiPictureAlreadyHasThem() {
        val edited = EditState(adjustments = Adjustments.None.withValue(AdjustmentKind.BRIGHTNESS, 40))
        assertTrue(BasePhotoSwap.carriedState(edited).hasNoPixelEdits)
    }

    @Test
    fun turnAndCropStayWhileNoEffectBakedThemIn() {
        val edited = EditState(
            orientation = turned,
            crop = crop,
            adjustments = Adjustments.None.withValue(AdjustmentKind.BRIGHTNESS, 40),
        )
        val carried = BasePhotoSwap.carriedState(edited)
        assertEquals(turned, carried.orientation)
        assertEquals(crop, carried.crop)
    }

    @Test
    fun turnAndCropAreDroppedWhenAnEffectBakedThemIn() {
        val edited = EditState(
            orientation = turned,
            crop = crop,
            effects = Effects.None.with(EffectKind.VIGNETTE, -40),
        )
        val carried = BasePhotoSwap.carriedState(edited)
        assertTrue(carried.orientation.isIdentity)
        assertTrue(carried.crop.isFull)
        assertTrue(carried.effects.isNone)
    }

    @Test
    fun theDesignAlwaysStays() {
        val design = DesignFixtures.rich()
        val plain = EditState(design = design)
        val withEffect = EditState(design = design, effects = Effects.None.with(EffectKind.GRAIN, 30))
        assertEquals(design, BasePhotoSwap.carriedState(plain).design)
        assertEquals(design, BasePhotoSwap.carriedState(withEffect).design)
    }
}
