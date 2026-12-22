package com.fatih.photoeditor.domain.filter

import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.AdjustmentKind.BLACKS
import com.fatih.photoeditor.domain.model.AdjustmentKind.BRIGHTNESS
import com.fatih.photoeditor.domain.model.AdjustmentKind.CONTRAST
import com.fatih.photoeditor.domain.model.AdjustmentKind.EXPOSURE
import com.fatih.photoeditor.domain.model.AdjustmentKind.HIGHLIGHTS
import com.fatih.photoeditor.domain.model.AdjustmentKind.SATURATION
import com.fatih.photoeditor.domain.model.AdjustmentKind.SHADOWS
import com.fatih.photoeditor.domain.model.AdjustmentKind.TEMPERATURE
import com.fatih.photoeditor.domain.model.AdjustmentKind.TINT
import com.fatih.photoeditor.domain.model.AdjustmentKind.VIBRANCE
import com.fatih.photoeditor.domain.model.AdjustmentKind.WHITES
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.BalanceRange
import com.fatih.photoeditor.domain.model.ColorBalance
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.ColorWheels
import com.fatih.photoeditor.domain.model.Curve
import com.fatih.photoeditor.domain.model.CurvePoint
import com.fatih.photoeditor.domain.model.Curves
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.EffectKind.CLARITY
import com.fatih.photoeditor.domain.model.EffectKind.DEHAZE
import com.fatih.photoeditor.domain.model.EffectKind.GRAIN
import com.fatih.photoeditor.domain.model.EffectKind.NOISE_REDUCTION
import com.fatih.photoeditor.domain.model.EffectKind.SHARPNESS
import com.fatih.photoeditor.domain.model.EffectKind.TEXTURE
import com.fatih.photoeditor.domain.model.EffectKind.VIGNETTE
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.HslBand
import com.fatih.photoeditor.domain.model.HslChannel
import com.fatih.photoeditor.domain.model.HslSettings
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.Wheel
import com.fatih.photoeditor.domain.model.WheelRange

/** The kinds of filter, in the order the screen shows them. */
enum class FilterGroup {
    CINEMATIC, PORTRAIT,

    /** Looks that flatter a face: even, bright skin, soft texture, a little glow. */
    BEAUTY,

    /** Looks that make a thing look its best: food, flowers, jewellery, pets, sky and water. */
    OBJECT,
    VINTAGE, FILM, BLACK_WHITE, LANDSCAPE, HDR, WARM, COOL, MATTE, PROFESSIONAL,
}

/**
 * What a filter changes: the same parameters the sliders edit, so a filter is nothing but a
 * saved set of them and goes through exactly the same pixel pipeline.
 */
data class Look(
    val adjustments: Adjustments = Adjustments.None,
    val grading: ColorGrading = ColorGrading.None,
    val effects: Effects = Effects.None,
) {
    /**
     * The look at [strength] percent: every amount is scaled towards "no change", so 0 changes
     * nothing and 100 is the full look.
     */
    fun at(strength: Int): Look {
        val percent = strength.coerceIn(0, 100)
        if (percent == 100) return this
        return Look(
            adjustments = AdjustmentKind.entries.fold(Adjustments.None) { result, kind ->
                result.withValue(kind, Effects.scale(adjustments[kind], percent))
            },
            grading = grading.scaled(percent),
            effects = effects.scaled(percent),
        )
    }
}

/** A named look. The name shown to the user comes from the app's resources, keyed by [id]. */
class FilterPreset(val id: String, val group: FilterGroup, val look: Look)

object FilterCatalog {

    val all: List<FilterPreset> = buildList {
        // ---- Cinematic -------------------------------------------------------------------
        add(
            "cinematic", FilterGroup.CINEMATIC,
            adj(CONTRAST to 12, HIGHLIGHTS to -15, SHADOWS to 8),
            ColorGrading(
                wheels = wheels(shadows = Wheel(200, 30, 0), highlights = Wheel(35, 25, 0)),
                lut = LutSelection("builtin:cinematic", 80),
            ),
            fx(VIGNETTE to -30, GRAIN to 8),
        )
        add(
            "teal-orange", FilterGroup.CINEMATIC,
            adj(CONTRAST to 15, SATURATION to -5),
            ColorGrading(
                hsl = hsl(Triple(HslBand.ORANGE, HslChannel.SATURATION, 10)),
                wheels = wheels(shadows = Wheel(195, 45, 0), highlights = Wheel(30, 40, 0)),
            ),
            fx(VIGNETTE to -25),
        )

        // ---- Portrait --------------------------------------------------------------------
        add(
            "portrait", FilterGroup.PORTRAIT,
            adj(EXPOSURE to 6, HIGHLIGHTS to -15, SHADOWS to 15, VIBRANCE to 10, TEMPERATURE to 6, SATURATION to -4, CONTRAST to -6),
            ColorGrading(hsl = hsl(Triple(HslBand.RED, HslChannel.SATURATION, -8), Triple(HslBand.ORANGE, HslChannel.LUMINANCE, 10))),
            fx(CLARITY to -15, TEXTURE to -20, SHARPNESS to 15),
        )
        add(
            "portrait-glow", FilterGroup.PORTRAIT,
            adj(EXPOSURE to 10, BRIGHTNESS to 8, CONTRAST to -12, HIGHLIGHTS to -20, SHADOWS to 20, TEMPERATURE to 8),
            ColorGrading(curves = master(0 to 30, 1000 to 1000)),
            fx(CLARITY to -25, TEXTURE to -15, VIGNETTE to -10),
        )

        // ---- Vintage ---------------------------------------------------------------------
        add(
            "vintage", FilterGroup.VINTAGE,
            adj(TEMPERATURE to 18, TINT to 4, SATURATION to -15, CONTRAST to -8),
            ColorGrading(
                curves = master(0 to 60, 250 to 240, 750 to 760, 1000 to 940),
                wheels = wheels(shadows = Wheel(40, 25, 0), highlights = Wheel(55, 20, 0)),
                lut = LutSelection("builtin:faded", 60),
            ),
            fx(GRAIN to 30, VIGNETTE to -35),
        )
        add(
            "faded-film", FilterGroup.VINTAGE,
            adj(SATURATION to -10, TEMPERATURE to 6),
            ColorGrading(curves = master(0 to 80, 1000 to 950), lut = LutSelection("builtin:faded", 100)),
            fx(GRAIN to 20, VIGNETTE to -15),
        )

        // ---- Film ------------------------------------------------------------------------
        add(
            "film", FilterGroup.FILM,
            adj(CONTRAST to 6, SATURATION to 4),
            ColorGrading(curves = master(0 to 0, 250 to 225, 750 to 775, 1000 to 1000), lut = LutSelection("builtin:warm-film", 100)),
            fx(GRAIN to 22, VIGNETTE to -12),
        )
        add(
            "film-cool", FilterGroup.FILM,
            adj(TEMPERATURE to -10, TINT to -3, CONTRAST to 10, SATURATION to -5),
            ColorGrading(
                hsl = hsl(Triple(HslBand.GREEN, HslChannel.SATURATION, -10), Triple(HslBand.BLUE, HslChannel.LUMINANCE, -8)),
                wheels = wheels(shadows = Wheel(190, 20, 0), highlights = Wheel(50, 12, 0)),
            ),
            fx(GRAIN to 18),
        )

        // ---- Black and white -------------------------------------------------------------
        add(
            "bw", FilterGroup.BLACK_WHITE,
            adj(SATURATION to -100, CONTRAST to 12, SHADOWS to 5, WHITES to 8),
            ColorGrading.None,
            fx(SHARPNESS to 15),
        )
        add(
            "bw-contrast", FilterGroup.BLACK_WHITE,
            adj(SATURATION to -100, CONTRAST to 35, BLACKS to -20, WHITES to 15, HIGHLIGHTS to -10),
            ColorGrading.None,
            fx(CLARITY to 25, VIGNETTE to -30, GRAIN to 15),
        )
        add(
            "bw-soft", FilterGroup.BLACK_WHITE,
            adj(SATURATION to -100, CONTRAST to -8, BRIGHTNESS to 5),
            ColorGrading(curves = master(0 to 50, 1000 to 960)),
            fx(TEXTURE to -10, GRAIN to 25),
        )

        // ---- Landscape -------------------------------------------------------------------
        add(
            "landscape", FilterGroup.LANDSCAPE,
            adj(VIBRANCE to 30, SATURATION to 8, CONTRAST to 10, HIGHLIGHTS to -20, SHADOWS to 20),
            ColorGrading(
                hsl = hsl(
                    Triple(HslBand.GREEN, HslChannel.SATURATION, 12),
                    Triple(HslBand.BLUE, HslChannel.SATURATION, 15),
                    Triple(HslBand.BLUE, HslChannel.LUMINANCE, -8),
                ),
            ),
            fx(DEHAZE to 20, CLARITY to 15, SHARPNESS to 25),
        )
        add(
            "landscape-deep", FilterGroup.LANDSCAPE,
            adj(CONTRAST to 18, SATURATION to 10, VIBRANCE to 20, BLACKS to -10, WHITES to 6),
            ColorGrading(hsl = hsl(Triple(HslBand.BLUE, HslChannel.LUMINANCE, -15), Triple(HslBand.ORANGE, HslChannel.SATURATION, 10))),
            fx(DEHAZE to 30, CLARITY to 25, TEXTURE to 15, VIGNETTE to -20, SHARPNESS to 30),
        )

        // ---- HDR -------------------------------------------------------------------------
        add(
            "hdr", FilterGroup.HDR,
            adj(HIGHLIGHTS to -45, SHADOWS to 45, WHITES to 10, BLACKS to -10, CONTRAST to 8, VIBRANCE to 20),
            ColorGrading.None,
            fx(CLARITY to 45, TEXTURE to 30, DEHAZE to 15, SHARPNESS to 25),
        )
        add(
            "hdr-soft", FilterGroup.HDR,
            adj(HIGHLIGHTS to -30, SHADOWS to 30, SATURATION to -5),
            ColorGrading.None,
            fx(CLARITY to 25, TEXTURE to 15),
        )

        // ---- Warm ------------------------------------------------------------------------
        add(
            "warm", FilterGroup.WARM,
            adj(TEMPERATURE to 30, TINT to 4, SATURATION to 4, CONTRAST to 4),
            ColorGrading(wheels = wheels(highlights = Wheel(40, 15, 0))),
            Effects.None,
        )
        add(
            "golden-hour", FilterGroup.WARM,
            adj(TEMPERATURE to 38, EXPOSURE to 4, HIGHLIGHTS to -12, SHADOWS to 12, VIBRANCE to 10, SATURATION to 4),
            ColorGrading(wheels = wheels(shadows = Wheel(20, 12, 0), highlights = Wheel(38, 30, 0))),
            fx(VIGNETTE to -15),
        )

        // ---- Cool ------------------------------------------------------------------------
        add(
            "cool", FilterGroup.COOL,
            adj(TEMPERATURE to -28, TINT to -3, CONTRAST to 4),
            ColorGrading(wheels = wheels(shadows = Wheel(215, 15, 0))),
            Effects.None,
        )
        add(
            "arctic", FilterGroup.COOL,
            adj(TEMPERATURE to -38, SATURATION to -10, EXPOSURE to 4, CONTRAST to 6, BRIGHTNESS to 4),
            ColorGrading(wheels = wheels(shadows = Wheel(220, 20, 0), highlights = Wheel(200, 15, 0))),
            Effects.None,
        )

        // ---- Matte -----------------------------------------------------------------------
        add(
            "matte", FilterGroup.MATTE,
            adj(CONTRAST to -10, BLACKS to 20, SATURATION to -8),
            ColorGrading(curves = master(0 to 90, 250 to 255, 1000 to 950)),
            Effects.None,
        )
        add(
            "matte-warm", FilterGroup.MATTE,
            adj(TEMPERATURE to 10, SATURATION to -10, CONTRAST to -6),
            ColorGrading(
                curves = master(0 to 80, 1000 to 945),
                wheels = wheels(shadows = Wheel(30, 10, 0)),
            ),
            Effects.None,
        )

        // ---- Professional presets --------------------------------------------------------
        add(
            "clean-pro", FilterGroup.PROFESSIONAL,
            adj(EXPOSURE to 4, CONTRAST to 8, HIGHLIGHTS to -12, SHADOWS to 12, WHITES to 6, BLACKS to -4, VIBRANCE to 14),
            ColorGrading.None,
            fx(CLARITY to 10, SHARPNESS to 20, NOISE_REDUCTION to 10),
        )
        add(
            "bright-airy", FilterGroup.PROFESSIONAL,
            adj(EXPOSURE to 14, BRIGHTNESS to 8, CONTRAST to -8, HIGHLIGHTS to -10, SHADOWS to 25, WHITES to 10, SATURATION to -6, TEMPERATURE to 4),
            ColorGrading(curves = master(0 to 40, 1000 to 1000)),
            fx(CLARITY to -5),
        )
        add(
            "moody", FilterGroup.PROFESSIONAL,
            adj(EXPOSURE to -10, CONTRAST to 20, HIGHLIGHTS to -25, SHADOWS to -10, BLACKS to -15, SATURATION to -10),
            ColorGrading(wheels = wheels(shadows = Wheel(210, 25, 0))),
            fx(VIGNETTE to -40, CLARITY to 15, GRAIN to 10),
        )
        add(
            "urban", FilterGroup.PROFESSIONAL,
            adj(CONTRAST to 22, SATURATION to -18, VIBRANCE to 6, BLACKS to -12),
            ColorGrading(hsl = hsl(Triple(HslBand.ORANGE, HslChannel.SATURATION, -10), Triple(HslBand.BLUE, HslChannel.SATURATION, -10))),
            fx(CLARITY to 30, TEXTURE to 25, SHARPNESS to 30, VIGNETTE to -15),
        )
        add(
            "food", FilterGroup.PROFESSIONAL,
            adj(TEMPERATURE to 12, SATURATION to 14, VIBRANCE to 16, CONTRAST to 10, EXPOSURE to 6, SHADOWS to 10),
            ColorGrading(
                hsl = hsl(
                    Triple(HslBand.RED, HslChannel.SATURATION, 10),
                    Triple(HslBand.ORANGE, HslChannel.SATURATION, 10),
                    Triple(HslBand.ORANGE, HslChannel.LUMINANCE, 5),
                    Triple(HslBand.GREEN, HslChannel.SATURATION, 8),
                ),
            ),
            fx(TEXTURE to 20, SHARPNESS to 25),
        )
        // ---- Additional looks & creative effects (Stage 10) -------------------------------
        add("neon-night", FilterGroup.CINEMATIC,
            adj(CONTRAST to 22, SATURATION to 18, TEMPERATURE to -12, BLACKS to -12),
            ColorGrading(wheels = wheels(shadows = Wheel(265, 28, 0), highlights = Wheel(190, 22, 0))),
            fx(EffectKind.CLARITY to 18, EffectKind.VIGNETTE to -28, EffectKind.GRAIN to 8))
        add("cyberpunk", FilterGroup.CINEMATIC,
            adj(CONTRAST to 28, SATURATION to 25, TEMPERATURE to -18, TINT to 12),
            ColorGrading(wheels = wheels(shadows = Wheel(285, 40, 0), midtones = Wheel(315, 18, 0), highlights = Wheel(185, 38, 0))),
            fx(EffectKind.CLARITY to 28, EffectKind.DEHAZE to 12, EffectKind.VIGNETTE to -35))
        add("dreamy", FilterGroup.PORTRAIT,
            adj(EXPOSURE to 8, CONTRAST to -18, HIGHLIGHTS to -22, SHADOWS to 20, SATURATION to -5),
            ColorGrading(curves = master(0 to 35, 1000 to 980), wheels = wheels(highlights = Wheel(330, 10, 8))),
            fx(EffectKind.CLARITY to -30, EffectKind.TEXTURE to -25, EffectKind.GRAIN to 5))
        add("soft-skin", FilterGroup.PORTRAIT,
            adj(EXPOSURE to 5, CONTRAST to -8, SHADOWS to 12, TEMPERATURE to 4, VIBRANCE to 5),
            ColorGrading(hsl = hsl(Triple(HslBand.ORANGE, HslChannel.LUMINANCE, 12), Triple(HslBand.RED, HslChannel.SATURATION, -8))),
            fx(EffectKind.TEXTURE to -35, EffectKind.CLARITY to -18, EffectKind.NOISE_REDUCTION to 18))
        add("wedding", FilterGroup.PORTRAIT,
            adj(EXPOSURE to 10, BRIGHTNESS to 5, CONTRAST to -12, HIGHLIGHTS to -15, SHADOWS to 18, TEMPERATURE to 8, SATURATION to -6),
            ColorGrading(curves = master(0 to 45, 1000 to 990), wheels = wheels(highlights = Wheel(38, 15, 5))),
            fx(EffectKind.CLARITY to -12, EffectKind.VIGNETTE to -12))
        add("pastel", FilterGroup.MATTE,
            adj(CONTRAST to -18, SATURATION to -12, BRIGHTNESS to 8, WHITES to 8, BLACKS to 18),
            ColorGrading(curves = master(0 to 95, 500 to 520, 1000 to 970), wheels = wheels(highlights = Wheel(320, 12, 8))),
            fx(EffectKind.GRAIN to 8, EffectKind.CLARITY to -12))
        add("sunset-glow", FilterGroup.WARM,
            adj(TEMPERATURE to 28, TINT to 8, SATURATION to 12, EXPOSURE to 5, HIGHLIGHTS to -20),
            ColorGrading(wheels = wheels(shadows = Wheel(20, 15, 0), highlights = Wheel(28, 38, 8))),
            fx(EffectKind.VIGNETTE to -18, EffectKind.GRAIN to 8))
        add("desert", FilterGroup.WARM,
            adj(TEMPERATURE to 24, TINT to 5, SATURATION to -8, CONTRAST to 12, BLACKS to -8),
            ColorGrading(hsl = hsl(Triple(HslBand.YELLOW, HslChannel.SATURATION, 18), Triple(HslBand.BLUE, HslChannel.SATURATION, -25)), wheels = wheels(highlights = Wheel(35, 25, 0))),
            fx(EffectKind.DEHAZE to 10, EffectKind.GRAIN to 10))
        add("autumn", FilterGroup.WARM,
            adj(TEMPERATURE to 18, SATURATION to 8, VIBRANCE to 18, CONTRAST to 8),
            ColorGrading(hsl = hsl(Triple(HslBand.ORANGE, HslChannel.SATURATION, 18), Triple(HslBand.YELLOW, HslChannel.HUE, -12), Triple(HslBand.GREEN, HslChannel.SATURATION, -35))),
            fx(EffectKind.TEXTURE to 12, EffectKind.VIGNETTE to -15))
        add("aqua", FilterGroup.COOL,
            adj(TEMPERATURE to -18, TINT to -5, SATURATION to 8, CONTRAST to 8),
            ColorGrading(hsl = hsl(Triple(HslBand.AQUA, HslChannel.SATURATION, 25), Triple(HslBand.BLUE, HslChannel.SATURATION, 18))),
            fx(EffectKind.DEHAZE to 18, EffectKind.CLARITY to 12))
        add("emerald", FilterGroup.LANDSCAPE,
            adj(TEMPERATURE to -5, SATURATION to 10, VIBRANCE to 22, CONTRAST to 12),
            ColorGrading(hsl = hsl(Triple(HslBand.GREEN, HslChannel.HUE, -12), Triple(HslBand.GREEN, HslChannel.SATURATION, 28), Triple(HslBand.YELLOW, HslChannel.SATURATION, 10))),
            fx(EffectKind.TEXTURE to 18, EffectKind.SHARPNESS to 18))
        add("spring", FilterGroup.LANDSCAPE,
            adj(EXPOSURE to 8, SATURATION to 6, VIBRANCE to 20, CONTRAST to -5, TEMPERATURE to 5),
            ColorGrading(hsl = hsl(Triple(HslBand.GREEN, HslChannel.LUMINANCE, 12), Triple(HslBand.YELLOW, HslChannel.SATURATION, 12))),
            fx(EffectKind.CLARITY to -5, EffectKind.SHARPNESS to 12))
        add("winter", FilterGroup.COOL,
            adj(TEMPERATURE to -25, SATURATION to -12, EXPOSURE to 6, HIGHLIGHTS to 10, CONTRAST to 5),
            ColorGrading(wheels = wheels(shadows = Wheel(210, 18, 0), highlights = Wheel(195, 12, 8))),
            fx(EffectKind.DEHAZE to 12, EffectKind.CLARITY to 8))
        add("noir", FilterGroup.BLACK_WHITE,
            adj(SATURATION to -100, CONTRAST to 28, BLACKS to -22, WHITES to 12, HIGHLIGHTS to -12),
            ColorGrading(curves = master(0 to 0, 250 to 210, 750 to 800, 1000 to 1000)),
            fx(EffectKind.CLARITY to 24, EffectKind.VIGNETTE to -38, EffectKind.GRAIN to 18))
        add("dramatic", FilterGroup.CINEMATIC,
            adj(EXPOSURE to -5, CONTRAST to 30, HIGHLIGHTS to -30, SHADOWS to -18, BLACKS to -18, SATURATION to -8),
            ColorGrading(wheels = wheels(shadows = Wheel(215, 20, -5))),
            fx(EffectKind.CLARITY to 28, EffectKind.DEHAZE to 12, EffectKind.VIGNETTE to -30))
        add("instant-film", FilterGroup.FILM,
            adj(CONTRAST to -8, SATURATION to -10, TEMPERATURE to 8, BRIGHTNESS to 4),
            ColorGrading(curves = master(0 to 75, 1000 to 955), wheels = wheels(highlights = Wheel(42, 12, 0))),
            fx(EffectKind.GRAIN to 24, EffectKind.VIGNETTE to -12))
        add("polaroid", FilterGroup.VINTAGE,
            adj(EXPOSURE to 8, CONTRAST to -15, SATURATION to -18, TEMPERATURE to 12, SHADOWS to 12),
            ColorGrading(curves = master(0 to 90, 1000 to 940), wheels = wheels(highlights = Wheel(45, 18, 6))),
            fx(EffectKind.GRAIN to 18, EffectKind.CLARITY to -10))
        add("retro-80s", FilterGroup.VINTAGE,
            adj(CONTRAST to 18, SATURATION to 18, TEMPERATURE to 8, TINT to 10),
            ColorGrading(wheels = wheels(shadows = Wheel(285, 28, 0), highlights = Wheel(35, 24, 0))),
            fx(EffectKind.GRAIN to 16, EffectKind.VIGNETTE to -20))
        add("bleach-bypass", FilterGroup.FILM,
            adj(CONTRAST to 35, SATURATION to -38, HIGHLIGHTS to -18, BLACKS to -18),
            ColorGrading(curves = master(0 to 0, 300 to 260, 700 to 760, 1000 to 1000)),
            fx(EffectKind.CLARITY to 32, EffectKind.TEXTURE to 22, EffectKind.GRAIN to 8))
        add("teal-shadow", FilterGroup.CINEMATIC,
            adj(CONTRAST to 15, TEMPERATURE to 4, SATURATION to 4),
            ColorGrading(wheels = wheels(shadows = Wheel(190, 38, -5), highlights = Wheel(35, 18, 4))),
            fx(EffectKind.VIGNETTE to -20, EffectKind.CLARITY to 12))
        add("studio", FilterGroup.PROFESSIONAL,
            adj(EXPOSURE to 5, CONTRAST to 8, HIGHLIGHTS to -18, SHADOWS to 15, WHITES to 6, VIBRANCE to 8),
            ColorGrading.None,
            fx(EffectKind.SHARPNESS to 18, EffectKind.NOISE_REDUCTION to 22, EffectKind.CLARITY to 5))
        add("product-clean", FilterGroup.PROFESSIONAL,
            adj(EXPOSURE to 8, BRIGHTNESS to 5, CONTRAST to 12, WHITES to 14, BLACKS to -8, SATURATION to 4),
            ColorGrading(hsl = hsl(Triple(HslBand.ORANGE, HslChannel.LUMINANCE, 5))),
            fx(EffectKind.TEXTURE to 15, EffectKind.SHARPNESS to 28, EffectKind.NOISE_REDUCTION to 12))
        add("macro-detail", FilterGroup.PROFESSIONAL,
            adj(CONTRAST to 12, WHITES to 5, BLACKS to -8, SATURATION to 3),
            ColorGrading.None,
            fx(EffectKind.TEXTURE to 38, EffectKind.SHARPNESS to 42, EffectKind.CLARITY to 25, EffectKind.NOISE_REDUCTION to 8))
        add("soft-bloom-look", FilterGroup.PORTRAIT,
            adj(EXPOSURE to 6, CONTRAST to -14, HIGHLIGHTS to -18, SHADOWS to 15, SATURATION to -4),
            ColorGrading(curves = master(0 to 45, 1000 to 985), wheels = wheels(highlights = Wheel(330, 12, 8))),
            fx(EffectKind.CLARITY to -22, EffectKind.TEXTURE to -18, EffectKind.GRAIN to 4))
        add("film-grain", FilterGroup.FILM,
            adj(CONTRAST to 8, SATURATION to -5, TEMPERATURE to 4),
            ColorGrading(curves = master(0 to 35, 1000 to 975)),
            fx(EffectKind.GRAIN to 42, EffectKind.GRAIN_SIZE to 55, EffectKind.VIGNETTE to -10))
        add("vignette-focus", FilterGroup.PROFESSIONAL,
            adj(CONTRAST to 8, SHADOWS to 8),
            ColorGrading.None,
            fx(EffectKind.VIGNETTE to -48, EffectKind.VIGNETTE_MIDPOINT to 42, EffectKind.VIGNETTE_FEATHER to 78, EffectKind.CLARITY to 8))
        add("crisp-detail", FilterGroup.PROFESSIONAL,
            adj(CONTRAST to 10, WHITES to 5, BLACKS to -5),
            ColorGrading.None,
            fx(EffectKind.CLARITY to 24, EffectKind.TEXTURE to 28, EffectKind.SHARPNESS to 35, EffectKind.NOISE_REDUCTION to 10))

        // ---- Beauty: flattering looks for faces and skin ----------------------------------
        add("porcelain", FilterGroup.BEAUTY,
            adj(EXPOSURE to 8, BRIGHTNESS to 4, CONTRAST to -6, HIGHLIGHTS to -12, SHADOWS to 14, TEMPERATURE to -2, SATURATION to -6),
            ColorGrading(hsl = hsl(Triple(HslBand.ORANGE, HslChannel.LUMINANCE, 14), Triple(HslBand.RED, HslChannel.SATURATION, -10), Triple(HslBand.ORANGE, HslChannel.SATURATION, -6))),
            fx(TEXTURE to -30, CLARITY to -15, NOISE_REDUCTION to 15, EffectKind.GLOW to 15))
        add("rosy-glow", FilterGroup.BEAUTY,
            adj(EXPOSURE to 5, TEMPERATURE to 4, TINT to 6, VIBRANCE to 8),
            ColorGrading(
                hsl = hsl(Triple(HslBand.RED, HslChannel.SATURATION, 10), Triple(HslBand.RED, HslChannel.LUMINANCE, 6), Triple(HslBand.ORANGE, HslChannel.LUMINANCE, 8)),
                wheels = wheels(highlights = Wheel(350, 12, 4)),
            ),
            fx(TEXTURE to -25, CLARITY to -12, EffectKind.GLOW to 18))
        add("sun-kissed", FilterGroup.BEAUTY,
            adj(TEMPERATURE to 16, EXPOSURE to 4, CONTRAST to 6, VIBRANCE to 12, SHADOWS to 8),
            ColorGrading(hsl = hsl(Triple(HslBand.ORANGE, HslChannel.SATURATION, 12), Triple(HslBand.ORANGE, HslChannel.LUMINANCE, -4)), wheels = wheels(highlights = Wheel(35, 25, 0))),
            fx(EffectKind.GLOW to 12, TEXTURE to -10, VIGNETTE to -10))
        add("glass-skin", FilterGroup.BEAUTY,
            adj(EXPOSURE to 10, BRIGHTNESS to 6, CONTRAST to -10, HIGHLIGHTS to -8, SHADOWS to 18, TEMPERATURE to -4, SATURATION to -8, WHITES to 8),
            ColorGrading(curves = master(0 to 30, 1000 to 1000)),
            fx(TEXTURE to -38, CLARITY to -20, NOISE_REDUCTION to 20, EffectKind.GLOW to 22))
        add("natural-beauty", FilterGroup.BEAUTY,
            adj(EXPOSURE to 4, VIBRANCE to 10, SHADOWS to 10, HIGHLIGHTS to -8, CONTRAST to 2, TEMPERATURE to 3),
            ColorGrading(hsl = hsl(Triple(HslBand.RED, HslChannel.SATURATION, -6), Triple(HslBand.ORANGE, HslChannel.LUMINANCE, 6))),
            fx(TEXTURE to -15, SHARPNESS to 12, NOISE_REDUCTION to 10))
        add("peach-blush", FilterGroup.BEAUTY,
            adj(TEMPERATURE to 10, TINT to 8, EXPOSURE to 6, SATURATION to -4, CONTRAST to -8),
            ColorGrading(curves = master(0 to 40, 1000 to 985), wheels = wheels(shadows = Wheel(350, 12, 0), highlights = Wheel(18, 22, 6))),
            fx(TEXTURE to -22, EffectKind.GLOW to 14))
        add("radiant", FilterGroup.BEAUTY,
            adj(EXPOSURE to 12, BRIGHTNESS to 6, WHITES to 12, SHADOWS to 15, HIGHLIGHTS to -14, VIBRANCE to 12, CONTRAST to 4),
            ColorGrading.None,
            fx(EffectKind.GLOW to 25, TEXTURE to -18, SHARPNESS to 15))
        add("soft-korea", FilterGroup.BEAUTY,
            adj(EXPOSURE to 10, TEMPERATURE to -3, TINT to 6, SATURATION to -8, CONTRAST to -12),
            ColorGrading(curves = master(0 to 50, 1000 to 980), wheels = wheels(highlights = Wheel(335, 14, 6))),
            fx(EffectKind.GLOW to 16, TEXTURE to -25))
        add("portrait-pop", FilterGroup.BEAUTY,
            adj(CONTRAST to 10, VIBRANCE to 14),
            ColorGrading(hsl = hsl(Triple(HslBand.RED, HslChannel.SATURATION, 15))),
            fx(CLARITY to 14, SHARPNESS to 28, TEXTURE to -12, VIGNETTE to -14))

        // ---- Objects: make the subject look its best --------------------------------------
        add("flower-bloom", FilterGroup.OBJECT,
            adj(VIBRANCE to 28, SATURATION to 10, CONTRAST to 8, EXPOSURE to 4),
            ColorGrading(hsl = hsl(Triple(HslBand.RED, HslChannel.SATURATION, 14), Triple(HslBand.MAGENTA, HslChannel.SATURATION, 16), Triple(HslBand.PURPLE, HslChannel.SATURATION, 10))),
            fx(CLARITY to 10, TEXTURE to 12, SHARPNESS to 22, EffectKind.GLOW to 8))
        add("sweet-dessert", FilterGroup.OBJECT,
            adj(TEMPERATURE to 8, TINT to 6, EXPOSURE to 8, SATURATION to 12, VIBRANCE to 12, CONTRAST to 4),
            ColorGrading(hsl = hsl(Triple(HslBand.RED, HslChannel.SATURATION, 12), Triple(HslBand.ORANGE, HslChannel.LUMINANCE, 6))),
            fx(EffectKind.GLOW to 10, TEXTURE to 14, SHARPNESS to 22))
        add("fresh-fruit", FilterGroup.OBJECT,
            adj(SATURATION to 14, VIBRANCE to 22, CONTRAST to 10, EXPOSURE to 5),
            ColorGrading(hsl = hsl(Triple(HslBand.GREEN, HslChannel.SATURATION, 14), Triple(HslBand.YELLOW, HslChannel.SATURATION, 12), Triple(HslBand.ORANGE, HslChannel.SATURATION, 14), Triple(HslBand.RED, HslChannel.SATURATION, 10))),
            fx(CLARITY to 14, TEXTURE to 18, SHARPNESS to 25, DEHAZE to 6))
        add("coffee-cozy", FilterGroup.OBJECT,
            adj(TEMPERATURE to 20, TINT to 4, CONTRAST to 12, SATURATION to -4, SHADOWS to 6, BLACKS to -6),
            ColorGrading(hsl = hsl(Triple(HslBand.ORANGE, HslChannel.SATURATION, 10)), wheels = wheels(shadows = Wheel(28, 18, -4), highlights = Wheel(40, 22, 0))),
            fx(GRAIN to 8, VIGNETTE to -22, TEXTURE to 10, CLARITY to 10))
        add("gem-sparkle", FilterGroup.OBJECT,
            adj(CONTRAST to 18, WHITES to 10, BLACKS to -10, SATURATION to 10, VIBRANCE to 16),
            ColorGrading.None,
            fx(CLARITY to 22, SHARPNESS to 38, TEXTURE to 20, EffectKind.GLOW to 20))
        add("luxury-gold", FilterGroup.OBJECT,
            adj(TEMPERATURE to 14, CONTRAST to 16, SATURATION to 4, BLACKS to -14, EXPOSURE to -2),
            ColorGrading(hsl = hsl(Triple(HslBand.YELLOW, HslChannel.SATURATION, 16), Triple(HslBand.ORANGE, HslChannel.SATURATION, 8), Triple(HslBand.YELLOW, HslChannel.LUMINANCE, 4)), wheels = wheels(shadows = Wheel(30, 15, -6), highlights = Wheel(44, 28, 4))),
            fx(CLARITY to 16, VIGNETTE to -26, SHARPNESS to 20, EffectKind.GLOW to 8))
        add("sky-blue", FilterGroup.OBJECT,
            adj(SATURATION to 6, VIBRANCE to 16, CONTRAST to 10, HIGHLIGHTS to -18, TEMPERATURE to -6),
            ColorGrading(hsl = hsl(Triple(HslBand.BLUE, HslChannel.SATURATION, 22), Triple(HslBand.BLUE, HslChannel.LUMINANCE, -12), Triple(HslBand.AQUA, HslChannel.SATURATION, 14))),
            fx(DEHAZE to 22, CLARITY to 14))
        add("ocean-blue", FilterGroup.OBJECT,
            adj(TEMPERATURE to -14, SATURATION to 8, VIBRANCE to 18, CONTRAST to 8),
            ColorGrading(hsl = hsl(Triple(HslBand.AQUA, HslChannel.SATURATION, 24), Triple(HslBand.AQUA, HslChannel.LUMINANCE, 4), Triple(HslBand.BLUE, HslChannel.SATURATION, 14))),
            fx(DEHAZE to 16, CLARITY to 12, SHARPNESS to 15))
        add("pet-fur", FilterGroup.OBJECT,
            adj(EXPOSURE to 6, SHADOWS to 18, HIGHLIGHTS to -12, VIBRANCE to 12, TEMPERATURE to 6, CONTRAST to 4),
            ColorGrading(hsl = hsl(Triple(HslBand.ORANGE, HslChannel.LUMINANCE, 6))),
            fx(TEXTURE to 28, CLARITY to 14, SHARPNESS to 30, NOISE_REDUCTION to 8))
        add("vivid-pop", FilterGroup.OBJECT,
            adj(SATURATION to 20, VIBRANCE to 26, CONTRAST to 14, EXPOSURE to 3),
            ColorGrading.None,
            fx(CLARITY to 12, SHARPNESS to 20))
        add("crystal-clear", FilterGroup.OBJECT,
            adj(CONTRAST to 10, WHITES to 8, BLACKS to -6, HIGHLIGHTS to -10, SHADOWS to 12),
            ColorGrading.None,
            fx(DEHAZE to 14, CLARITY to 20, TEXTURE to 18, SHARPNESS to 32, NOISE_REDUCTION to 12))
        add("warm-sparkle", FilterGroup.OBJECT,
            adj(TEMPERATURE to 22, EXPOSURE to 6, HIGHLIGHTS to -14, SHADOWS to 10, VIBRANCE to 12),
            ColorGrading(wheels = wheels(highlights = Wheel(40, 30, 4))),
            fx(EffectKind.GLOW to 24, VIGNETTE to -14))
        // The edge blur keeps the middle sharp, so the eye goes to the subject.
        add("subject-spotlight", FilterGroup.OBJECT,
            adj(VIBRANCE to 10, CONTRAST to 6),
            ColorGrading.None,
            fx(EffectKind.BLUR to 35, VIGNETTE to -25, CLARITY to 14, SHARPNESS to 25))
    }

    private val byId: Map<String, FilterPreset> = all.associateBy { it.id }

    fun find(id: String): FilterPreset? = byId[id]

    // ---- small builders, so the table above reads like a list of settings ---------------------

    private fun MutableList<FilterPreset>.add(
        id: String,
        group: FilterGroup,
        adjustments: Adjustments,
        grading: ColorGrading,
        effects: Effects,
    ) {
        add(FilterPreset(id, group, Look(adjustments, grading, effects)))
    }

    private fun adj(vararg values: Pair<AdjustmentKind, Int>): Adjustments =
        values.fold(Adjustments.None) { result, (kind, value) -> result.withValue(kind, value) }

    private fun fx(vararg values: Pair<EffectKind, Int>): Effects =
        values.fold(Effects.None) { result, (kind, value) -> result.with(kind, value) }

    private fun hsl(vararg values: Triple<HslBand, HslChannel, Int>): HslSettings =
        values.fold(HslSettings.None) { result, (band, channel, value) -> result.with(band, channel, value) }

    private fun master(vararg points: Pair<Int, Int>): Curves =
        Curves(master = Curve(points.map { CurvePoint(it.first, it.second) }))

    private fun wheels(
        shadows: Wheel = Wheel.None,
        midtones: Wheel = Wheel.None,
        highlights: Wheel = Wheel.None,
    ): ColorWheels = ColorWheels(shadows, midtones, highlights)
}

/** Every amount of this grading scaled to [percent] of its size. */
internal fun ColorGrading.scaled(percent: Int): ColorGrading {
    fun scale(value: Int) = Effects.scale(value, percent)
    fun scale(curve: Curve): Curve {
        val scaled = Curve(curve.points.map { CurvePoint(it.x, it.x + scale(it.y - it.x)) })
        // A curve scaled all the way down lies on the diagonal: call it what it is, "no curve".
        return if (scaled.points.all { it.x == it.y }) Curve.Identity else scaled
    }
    fun scale(wheel: Wheel) = Wheel(wheel.hue, scale(wheel.saturation), scale(wheel.luminance))
    fun scale(range: BalanceRange) = BalanceRange(scale(range.cyanRed), scale(range.magentaGreen), scale(range.yellowBlue))
    return ColorGrading(
        hsl = HslSettings(hsl.values.map { scale(it) }),
        curves = Curves(scale(curves.master), scale(curves.red), scale(curves.green), scale(curves.blue)),
        wheels = ColorWheels(
            scale(wheels[WheelRange.SHADOWS]),
            scale(wheels[WheelRange.MIDTONES]),
            scale(wheels[WheelRange.HIGHLIGHTS]),
            scale(wheels[WheelRange.GLOBAL]),
        ),
        balance = ColorBalance(
            scale(balance.shadows),
            scale(balance.midtones),
            scale(balance.highlights),
            balance.preserveLuminosity,
        ),
        lut = lut?.let { LutSelection(it.id, scale(it.strength)) },
    )
}
