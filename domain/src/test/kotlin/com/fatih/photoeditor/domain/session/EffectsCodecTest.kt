package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.Orientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EffectsCodecTest {

    private val rich = EditState(
        orientation = Orientation(1, false),
        adjustments = Adjustments(exposure = 12),
        effects = Effects.None
            .with(EffectKind.CLARITY, -35)
            .with(EffectKind.SHARPNESS, 60)
            .with(EffectKind.VIGNETTE, -45)
            .with(EffectKind.VIGNETTE_MIDPOINT, 20)
            .with(EffectKind.GRAIN, 25)
            .with(EffectKind.GRAIN_SIZE, 80),
        filter = FilterSelection("golden-hour", 65),
    )

    private fun parts(): MutableList<String> = EditStateCodec.encode(rich).split(';').toMutableList()

    private fun broken(index: Int, value: String): EditState? {
        val p = parts()
        p[index] = value
        return EditStateCodec.decode(p.joinToString(";"))
    }

    @Test
    fun effectsAndFilterSurviveSavingAndLoading() {
        assertEquals(rich, EditStateCodec.decode(EditStateCodec.encode(rich)))
    }

    @Test
    fun theCreativeEffectsSurviveSavingAndLoading() {
        val state = EditState(
            effects = Effects.None
                .with(EffectKind.GLOW, 35)
                .with(EffectKind.BLUR, 20)
                .with(EffectKind.RGB_SPLIT, 55)
                .with(EffectKind.FADE, 40)
                .with(EffectKind.DUOTONE, 70)
                .with(EffectKind.DUOTONE_HUE, 300),
        )
        assertEquals(state, EditStateCodec.decode(EditStateCodec.encode(state)))
    }

    @Test
    fun aSaveFromBeforeTheCreativeEffectsStillOpens() {
        // Ten slider values, as every earlier version wrote them.
        val p = parts()
        p[13] = "20,0,0,60,0,-45,20,50,25,80"
        val state = EditStateCodec.decode(p.joinToString(";"))
        assertEquals(20, state?.effects?.get(EffectKind.CLARITY))
        assertEquals(25, state?.effects?.get(EffectKind.GRAIN))
        assertEquals(0, state?.effects?.get(EffectKind.GLOW))
        assertEquals(0, state?.effects?.get(EffectKind.DUOTONE))
    }

    @Test
    fun aFilterWithoutEffectsAndEffectsWithoutAFilterBothRoundTrip() {
        val onlyFilter = EditState(filter = FilterSelection("bw", 100))
        val onlyEffects = EditState(effects = Effects.None.with(EffectKind.DEHAZE, 40))
        assertEquals(onlyFilter, EditStateCodec.decode(EditStateCodec.encode(onlyFilter)))
        assertEquals(onlyEffects, EditStateCodec.decode(EditStateCodec.encode(onlyEffects)))
    }

    @Test
    fun aSessionCarriesItsEffectsAndFilter() {
        val session = EditSession("content://x/2", "foto.jpg", rich, 7L)
        val decoded = EditSessionCodec.decode("content://x/2", EditSessionCodec.encode(session))
        assertEquals(rich.effects, decoded?.state?.effects)
        assertEquals(rich.filter, decoded?.state?.filter)
    }

    @Test
    fun savesFromEarlierVersionsOpenWithoutEffectsOrFilter() {
        val v1 = EditStateCodec.decode("v1;1;0;0.0;0.0;1.0;1.0")
        val v2 = EditStateCodec.decode("v2;1;0;0.0;0.0;1.0;1.0;5,0,0,0,0,0,0,0,0,0,0")
        for (state in listOf(v1, v2)) {
            assertEquals(Effects.None, state?.effects)
            assertNull(state?.filter)
        }
    }

    @Test
    fun damagedEffectsAreRejectedNotCrashed() {
        assertNotNull(broken(13, parts()[13]))
        assertNull("count", broken(13, "1,2,3"))
        assertNull("text", broken(13, List(Effects.SIZE) { "x" }.joinToString(",")))
        assertNull("range", broken(13, List(Effects.SIZE) { "500" }.joinToString(",")))
        assertNull("empty", broken(13, ""))
    }

    @Test
    fun damagedFiltersAreRejectedNotCrashed() {
        assertNotNull(broken(14, "-"))
        assertNull("shape", broken(14, "bw"))
        assertNull("too many", broken(14, "bw,50,1"))
        assertNull("strength text", broken(14, "bw,x"))
        assertNull("strength range", broken(14, "bw,101"))
        assertNull("negative", broken(14, "bw,-1"))
        assertNull("id", broken(14, "a b,50"))
        assertNull("empty id", broken(14, ",50"))
    }

    @Test
    fun anUnknownButWellFormedFilterIdIsKeptSoANewerSaveSurvivesADowngrade() {
        // The catalogue may lose or gain presets between versions; the edit itself must still open.
        val state = broken(14, "filter-from-the-future,40")
        assertEquals(FilterSelection("filter-from-the-future", 40), state?.filter)
    }
}
