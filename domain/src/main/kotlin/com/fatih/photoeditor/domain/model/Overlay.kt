package com.fatih.photoeditor.domain.model

/**
 * The kinds of drifting overlay that can be laid over a photo, such as snowfall or rain. The id is part of
 * the saved format: never rename one.
 */
enum class OverlayKind(val id: String) {
    SNOW("snow"),
    BLIZZARD("blizzard"),
    RAIN("rain"),
    STORM("storm"),
    FIREFLIES("fireflies"),
    SPARKLE("sparkle"),
    BOKEH("bokeh"),
    HEARTS("hearts"),
    CONFETTI("confetti"),
    PETALS("petals"),
    LEAVES("leaves"),
    BUBBLES("bubbles"),
    DUST("dust"),
    FOG("fog"),
    STARS("stars"),
    METEOR("meteor"),
    LIGHTNING("lightning"),
    RAINBOW("rainbow"),
    RAYS("rays"),
    FLARE("flare"),
    FIREWORKS("fireworks"),
    BALLOONS("balloons"),
    BUTTERFLIES("butterflies"),
    FEATHERS("feathers"),
    CLOUDS("clouds"),
    CRYSTALS("crystals"),
    NOTES("notes"),
    LANTERNS("lanterns"),
    CRESCENTS("crescents"),
    KETUPAT("ketupat"),
    MOSQUE("mosque"),
    FANOUS("fanous"),
    EID_GARLAND("eid_garland"),
    HEART_FRAME("heart_frame"),
    LOVE_SPARKLE("love_sparkle"),
    HEART_RAIN("heart_rain"),
    HEART_BALLOONS("heart_balloons"),
    HEART_BOKEH("heart_bokeh"),
    ROSE_PETALS("rose_petals"),
    ROSES("roses"),
    CUPID("cupid"),
    PINK_GLOW("pink_glow"),
    POPPER("popper"),
    STREAMERS("streamers"),
    SMILEYS("smileys"),
    SUN("sun"),
    FLOWERS("flowers"),
    CANDY("candy"),
    COINS("coins"),
    PARTY_HATS("party_hats"),
    SMILE_STARS("smile_stars"),
    TEARS("tears"),
    WINDOW_RAIN("window_rain"),
    BLUE_MOOD("blue_mood"),
    DARK_CLOUDS("dark_clouds"),
    WILTED_PETALS("wilted_petals"),
    BROKEN_HEART("broken_heart"),
    UMBRELLAS("umbrellas"),
    DIM_BOKEH("dim_bokeh"),
    DARK_FOG("dark_fog"),
    BEARS("bears"),
    CATS("cats"),
    DUCKS("ducks"),
    LADYBUGS("ladybugs"),
    BEES("bees"),
    FISH("fish"),
    ICE_CREAM("ice_cream"),
    PLANETS("planets"),
    DOODLES("doodles"),
    MOUNTAINS("mountains"),
    SUNSET("sunset"),
    FULL_MOON("full_moon"),
    BEACH("beach"),
    PALMS("palms"),
    PINE_FOREST("pine_forest"),
    RICE_FIELD("rice_field"),
    CITY_NIGHT("city_night"),
    AURORA("aurora"),
    FLOWER_FIELD("flower_field"),
    ;

    /** The overlays that lay a landscape or a sky over the picture; the screen lists them in a section of their own. */
    val isScenery: Boolean
        get() = this == MOUNTAINS || this == SUNSET || this == FULL_MOON || this == BEACH || this == PALMS ||
            this == PINE_FOREST || this == RICE_FIELD || this == CITY_NIGHT || this == AURORA ||
            this == FLOWER_FIELD

    /** The overlays made for children; the screen lists them in a section of their own. */
    val isKids: Boolean
        get() = this == BEARS || this == CATS || this == DUCKS || this == LADYBUGS || this == BEES ||
            this == FISH || this == ICE_CREAM || this == PLANETS || this == DOODLES

    /** The overlays made for a gloomy mood; the screen lists them in a section of their own. */
    val isSad: Boolean
        get() = this == TEARS || this == WINDOW_RAIN || this == BLUE_MOOD || this == DARK_CLOUDS ||
            this == WILTED_PETALS || this == BROKEN_HEART || this == UMBRELLAS || this == DIM_BOKEH ||
            this == DARK_FOG

    /** The overlays made for joy; the screen lists them in a section of their own. */
    val isHappy: Boolean
        get() = this == POPPER || this == STREAMERS || this == SMILEYS || this == SUN || this == FLOWERS ||
            this == CANDY || this == COINS || this == PARTY_HATS || this == SMILE_STARS

    /** The overlays made for romance; the screen lists them in a section of their own. */
    val isRomantic: Boolean
        get() = this == HEART_FRAME || this == LOVE_SPARKLE || this == HEART_RAIN || this == HEART_BALLOONS ||
            this == HEART_BOKEH || this == ROSE_PETALS || this == ROSES || this == CUPID || this == PINK_GLOW

    /** The overlays made for Idul Fitri; the screen lists them in a section of their own. */
    val isEid: Boolean
        get() = this == CRESCENTS || this == KETUPAT || this == MOSQUE || this == FANOUS || this == EID_GARLAND

    companion object {
        fun fromId(id: String): OverlayKind? = entries.firstOrNull { it.id == id }
    }
}

/**
 * An overlay of particles laid over the finished picture: one [kind] (null for none), how much of it
 * ([amount]) and the [seed] that decides where every flake or drop falls, so the same overlay looks the same
 * in the preview and in the export, and a new seed shuffles it.
 */
data class Overlay(
    val kind: OverlayKind? = null,
    val amount: Int = DEFAULT_AMOUNT,
    val seed: Int = 1,
) {
    val isNone: Boolean get() = kind == null

    val isValid: Boolean get() = amount in MIN_AMOUNT..MAX_AMOUNT

    companion object {
        const val MIN_AMOUNT = 1
        const val MAX_AMOUNT = 100
        const val DEFAULT_AMOUNT = 50
        val None = Overlay()
    }
}
