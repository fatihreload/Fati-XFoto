package com.fatih.photoeditor.domain.filter

import com.fatih.photoeditor.domain.model.Effects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectPresetCatalogTest {

    @Test
    fun idsAreUniqueAndEveryPresetDoesSomething() {
        val ids = EffectPresetCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(EffectPresetCatalog.all.size >= 20)
        for (preset in EffectPresetCatalog.all) assertFalse(preset.id, preset.effects.isNone)
    }

    @Test
    fun presetsAreDistinct() {
        val all = EffectPresetCatalog.all.map { it.effects }
        assertEquals(all.size, all.toSet().size)
        assertTrue(all.none { it == Effects.None })
    }

    @Test
    fun byIdFindsAPreset() {
        assertEquals("glitch", EffectPresetCatalog.byId("glitch")?.id)
        assertEquals(null, EffectPresetCatalog.byId("nope"))
    }
}
