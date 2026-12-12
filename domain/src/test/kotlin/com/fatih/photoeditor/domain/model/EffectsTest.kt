package com.fatih.photoeditor.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectsTest {

    @Test
    fun startsAtTheDefaultsAndDoesNothing() {
        val none = Effects.None
        for (kind in EffectKind.entries) assertEquals(kind.default, none[kind])
        assertTrue(none.isNone)
        assertEquals(10, EffectKind.entries.size)
    }

    @Test
    fun everyKindHasASaneRangeAndDefault() {
        for (kind in EffectKind.entries) {
            assertTrue("$kind", kind.min < kind.max)
            assertTrue("$kind", kind.default in kind.min..kind.max)
        }
    }

    @Test
    fun withPullsValuesBackIntoRange() {
        assertEquals(100, Effects.None.with(EffectKind.CLARITY, 500)[EffectKind.CLARITY])
        assertEquals(-100, Effects.None.with(EffectKind.CLARITY, -500)[EffectKind.CLARITY])
        assertEquals(0, Effects.None.with(EffectKind.SHARPNESS, -20)[EffectKind.SHARPNESS])
    }

    @Test
    fun theShapeSlidersAloneDoNotCountAsAnEffect() {
        val shaped = Effects.None
            .with(EffectKind.VIGNETTE_MIDPOINT, 80)
            .with(EffectKind.VIGNETTE_FEATHER, 10)
            .with(EffectKind.GRAIN_SIZE, 90)
        assertTrue(shaped.isNone)
        assertFalse(Effects.None.with(EffectKind.GRAIN, 1).isNone)
        assertFalse(Effects.None.with(EffectKind.VIGNETTE, -1).isNone)
    }

    @Test
    fun valuesOutOfRangeAreRefused() {
        assertThrows(IllegalArgumentException::class.java) { Effects(List(10) { 500 }) }
        assertThrows(IllegalArgumentException::class.java) { Effects(listOf(0, 0)) }
        assertNull(Effects.fromValues(List(10) { 500 }))
        assertNull(Effects.fromValues(listOf(1, 2, 3)))
        assertEquals(Effects.None, Effects.fromValues(EffectKind.entries.map { it.default }))
    }

    @Test
    fun amountsAddAndStayInRange() {
        val mine = Effects.None.with(EffectKind.CLARITY, 80).with(EffectKind.SHARPNESS, 20)
        val theirs = Effects.None.with(EffectKind.CLARITY, 40).with(EffectKind.SHARPNESS, 30)
        val both = mine + theirs
        assertEquals(100, both[EffectKind.CLARITY])
        assertEquals(50, both[EffectKind.SHARPNESS])
    }

    @Test
    fun theShapeComesFromWhoeverUsesTheEffect() {
        val filter = Effects.None
            .with(EffectKind.VIGNETTE, -30).with(EffectKind.VIGNETTE_MIDPOINT, 70).with(EffectKind.VIGNETTE_FEATHER, 20)
            .with(EffectKind.GRAIN, 10).with(EffectKind.GRAIN_SIZE, 80)

        // The person set no vignette and no grain: the filter's shapes are used.
        val adopted = Effects.None + filter
        assertEquals(70, adopted[EffectKind.VIGNETTE_MIDPOINT])
        assertEquals(20, adopted[EffectKind.VIGNETTE_FEATHER])
        assertEquals(80, adopted[EffectKind.GRAIN_SIZE])

        // The person has their own vignette: their shape stays.
        val own = Effects.None.with(EffectKind.VIGNETTE, -10).with(EffectKind.VIGNETTE_MIDPOINT, 30)
        val kept = own + filter
        assertEquals(30, kept[EffectKind.VIGNETTE_MIDPOINT])
        assertEquals(-40, kept[EffectKind.VIGNETTE])
    }

    @Test
    fun scalingKeepsTheShapeAndScalesTheAmounts() {
        val e = Effects.None.with(EffectKind.CLARITY, 40).with(EffectKind.VIGNETTE, -30).with(EffectKind.VIGNETTE_MIDPOINT, 70)
        val half = e.scaled(50)
        assertEquals(20, half[EffectKind.CLARITY])
        assertEquals(-15, half[EffectKind.VIGNETTE])
        assertEquals(70, half[EffectKind.VIGNETTE_MIDPOINT])
        assertTrue(e.scaled(0).isNone)
        assertEquals(e, e.scaled(100))
    }

    @Test
    fun filterSelectionsValidateIdAndStrength() {
        assertTrue(FilterSelection("cinematic").isValid)
        assertTrue(FilterSelection("teal-orange", 0).isValid)
        assertFalse(FilterSelection("", 50).isValid)
        assertFalse(FilterSelection("bad id;", 50).isValid)
        assertFalse(FilterSelection("cinematic", 101).isValid)
        assertFalse(FilterSelection("cinematic", -1).isValid)
    }
}
