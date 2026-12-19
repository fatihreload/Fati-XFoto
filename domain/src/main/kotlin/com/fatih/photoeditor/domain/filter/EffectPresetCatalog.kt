package com.fatih.photoeditor.domain.filter

import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.EffectKind.BLUR
import com.fatih.photoeditor.domain.model.EffectKind.CLARITY
import com.fatih.photoeditor.domain.model.EffectKind.DEHAZE
import com.fatih.photoeditor.domain.model.EffectKind.DUOTONE
import com.fatih.photoeditor.domain.model.EffectKind.DUOTONE_HUE
import com.fatih.photoeditor.domain.model.EffectKind.FADE
import com.fatih.photoeditor.domain.model.EffectKind.GLOW
import com.fatih.photoeditor.domain.model.EffectKind.GRAIN
import com.fatih.photoeditor.domain.model.EffectKind.GRAIN_SIZE
import com.fatih.photoeditor.domain.model.EffectKind.NOISE_REDUCTION
import com.fatih.photoeditor.domain.model.EffectKind.RGB_SPLIT
import com.fatih.photoeditor.domain.model.EffectKind.SHARPNESS
import com.fatih.photoeditor.domain.model.EffectKind.TEXTURE
import com.fatih.photoeditor.domain.model.EffectKind.VIGNETTE
import com.fatih.photoeditor.domain.model.EffectKind.VIGNETTE_FEATHER
import com.fatih.photoeditor.domain.model.EffectKind.VIGNETTE_MIDPOINT
import com.fatih.photoeditor.domain.model.Effects

/**
 * A ready-made set of effect sliders, applied with one tap. It only moves the existing sliders, so
 * the result can be fine-tuned afterwards and nothing new is stored in a saved edit.
 */
data class EffectPreset(val id: String, val effects: Effects)

/** The ready-to-use effects of the Effect tab, in the order the screen shows them. */
object EffectPresetCatalog {

    private fun preset(id: String, vararg values: Pair<EffectKind, Int>): EffectPreset {
        var effects = Effects.None
        for ((kind, value) in values) effects = effects.with(kind, value)
        return EffectPreset(id, effects)
    }

    val all: List<EffectPreset> = listOf(
        preset("dreamy", GLOW to 65, FADE to 20, CLARITY to -20),
        preset("soft-glow", GLOW to 40, TEXTURE to -15),
        preset("pastel-dream", FADE to 35, GLOW to 45, VIGNETTE to 25),
        preset("soft-portrait", CLARITY to -30, TEXTURE to -25, GLOW to 25, NOISE_REDUCTION to 20),
        preset("matte", FADE to 45, VIGNETTE to -10),
        preset("old-film", FADE to 35, GRAIN to 45, GRAIN_SIZE to 40, VIGNETTE to -30),
        preset("vintage-lens", RGB_SPLIT to 30, FADE to 25, VIGNETTE to -40, GRAIN to 25),
        preset("rough-grain", GRAIN to 70, GRAIN_SIZE to 65, FADE to 10),
        preset("retro-rgb", RGB_SPLIT to 55, GRAIN to 15),
        preset("glitch", RGB_SPLIT to 85, BLUR to 10, SHARPNESS to 30),
        preset("center-focus", BLUR to 55, VIGNETTE to -25, CLARITY to 15),
        preset("night-cinema", DUOTONE to 35, DUOTONE_HUE to 200, VIGNETTE to -35, FADE to 10, CLARITY to 10),
        preset("duo-blue", DUOTONE to 80, DUOTONE_HUE to 215),
        preset("duo-red", DUOTONE to 80, DUOTONE_HUE to 350),
        preset("duo-green", DUOTONE to 75, DUOTONE_HUE to 140),
        preset("duo-purple", DUOTONE to 80, DUOTONE_HUE to 280),
        preset("duo-gold", DUOTONE to 70, DUOTONE_HUE to 40),
        preset("hd-sharp", CLARITY to 35, TEXTURE to 30, SHARPNESS to 55, DEHAZE to 15, NOISE_REDUCTION to 10),
        preset("dehaze", DEHAZE to 60, CLARITY to 20, TEXTURE to 10),
        preset("dramatic", CLARITY to 45, TEXTURE to 20, DEHAZE to 25, VIGNETTE to -35),
        preset("dark-vignette", VIGNETTE to -60, VIGNETTE_MIDPOINT to 35, VIGNETTE_FEATHER to 60),
        preset("light-vignette", VIGNETTE to 55, FADE to 10, GLOW to 20),
    )

    fun byId(id: String): EffectPreset? = all.firstOrNull { it.id == id }
}
