package com.fatih.photoeditor.domain.model

/*
 * Stage 4 parameters: detail and finishing effects, and the filter chosen for the photo.
 * Plain immutable data stored beside the photo (non-destructive). Enum order is part of the
 * saved format: only ever append.
 */

/**
 * The effect sliders, in the order they are shown. Each has its own range and the value that
 * means "unchanged" or, for the shape sliders, a sensible starting point.
 */
enum class EffectKind(val min: Int, val max: Int, val default: Int) {
    CLARITY(-100, 100, 0),
    TEXTURE(-100, 100, 0),
    DEHAZE(-100, 100, 0),
    SHARPNESS(0, 100, 0),
    NOISE_REDUCTION(0, 100, 0),

    /** Negative darkens the edges, positive lightens them. */
    VIGNETTE(-100, 100, 0),
    VIGNETTE_MIDPOINT(0, 100, 50),
    VIGNETTE_FEATHER(0, 100, 50),
    GRAIN(0, 100, 0),
    GRAIN_SIZE(0, 100, 30),

    // Creative effects (the "Effect" section). Appended after the first ten: the order is the saved format.

    /** Soft bloom around the bright parts. */
    GLOW(0, 100, 0),

    /** Blurs the picture towards its edges and keeps the middle sharp. */
    BLUR(0, 100, 0),

    /** Shifts red and blue in opposite directions, more so towards the edges (lens colour fringing). */
    RGB_SPLIT(0, 100, 0),

    /** Lifts the blacks for a faded, matte look. */
    FADE(0, 100, 0),

    /** Paints the shadows in a dark tone of one hue and the highlights in a light tone of a neighbouring hue. */
    DUOTONE(0, 100, 0),

    /** The hue of the duotone, in degrees; only used while [DUOTONE] is above zero. */
    DUOTONE_HUE(0, 359, 210),
}

/**
 * Slider positions of the effects. The sliders that decide *how much* ([AMOUNTS]) are zero when
 * nothing is applied; the others only shape an effect and are ignored while its amount is zero.
 */
data class Effects(val values: List<Int> = EffectKind.entries.map { it.default }) {
    init {
        require(values.size == SIZE) { "Effects need $SIZE values" }
        for (kind in EffectKind.entries) {
            require(values[kind.ordinal] in kind.min..kind.max) { "$kind out of range: ${values[kind.ordinal]}" }
        }
    }

    operator fun get(kind: EffectKind): Int = values[kind.ordinal]

    /** A copy with one slider moved; an out-of-range value is pulled back into range. */
    fun with(kind: EffectKind, value: Int): Effects {
        val next = values.toMutableList()
        next[kind.ordinal] = value.coerceIn(kind.min, kind.max)
        return Effects(next)
    }

    /** True when no effect would change a pixel. */
    val isNone: Boolean get() = AMOUNTS.all { this[it] == 0 }

    /** Every slider back to its starting position. */
    fun reset(): Effects = None

    /**
     * Adds [other] on top, for a filter that brings effects of its own. Amounts add (and stay in
     * range). The shape of vignette and grain comes from whoever actually uses the effect: this
     * one if its amount is set, otherwise [other].
     */
    operator fun plus(other: Effects): Effects {
        var result = this
        for (kind in AMOUNTS) result = result.with(kind, this[kind] + other[kind])
        if (this[EffectKind.VIGNETTE] == 0 && other[EffectKind.VIGNETTE] != 0) {
            result = result
                .with(EffectKind.VIGNETTE_MIDPOINT, other[EffectKind.VIGNETTE_MIDPOINT])
                .with(EffectKind.VIGNETTE_FEATHER, other[EffectKind.VIGNETTE_FEATHER])
        }
        if (this[EffectKind.GRAIN] == 0 && other[EffectKind.GRAIN] != 0) {
            result = result.with(EffectKind.GRAIN_SIZE, other[EffectKind.GRAIN_SIZE])
        }
        if (this[EffectKind.DUOTONE] == 0 && other[EffectKind.DUOTONE] != 0) {
            result = result.with(EffectKind.DUOTONE_HUE, other[EffectKind.DUOTONE_HUE])
        }
        return result
    }

    /** The same effects at [strength] percent: amounts scale, shapes stay. */
    fun scaled(strength: Int): Effects {
        var result = this
        for (kind in AMOUNTS) result = result.with(kind, scale(this[kind], strength))
        return result
    }

    companion object {
        val SIZE = EffectKind.entries.size
        val None = Effects()

        /** How many sliders saves of the first versions hold; the creative effects came after. */
        private const val CLASSIC_SIZE = 10

        /** The sliders whose zero means "off". */
        val AMOUNTS = listOf(
            EffectKind.CLARITY,
            EffectKind.TEXTURE,
            EffectKind.DEHAZE,
            EffectKind.SHARPNESS,
            EffectKind.NOISE_REDUCTION,
            EffectKind.VIGNETTE,
            EffectKind.GRAIN,
            EffectKind.GLOW,
            EffectKind.BLUR,
            EffectKind.RGB_SPLIT,
            EffectKind.FADE,
            EffectKind.DUOTONE,
        )

        /**
         * Builds effects from saved numbers, or null when they do not fit. A save from before the
         * creative effects holds only [CLASSIC_SIZE] numbers; the effects it lacks stay off.
         */
        fun fromValues(values: List<Int>): Effects? {
            if (values.size != SIZE && values.size != CLASSIC_SIZE) return null
            val full = EffectKind.entries.map { kind -> values.getOrElse(kind.ordinal) { kind.default } }
            return if (EffectKind.entries.all { full[it.ordinal] in it.min..it.max }) Effects(full) else null
        }

        internal fun scale(value: Int, strength: Int): Int =
            Math.round(value * strength.coerceIn(0, 100) / 100f)
    }
}

/** Which filter is applied and how strongly (0..100 percent). The filter itself lives in the catalog. */
data class FilterSelection(val id: String, val strength: Int = DEFAULT_STRENGTH) {
    val isValid: Boolean get() = LutSelection.isValidId(id) && strength in 0..MAX_STRENGTH

    companion object {
        const val MAX_STRENGTH = 100
        const val DEFAULT_STRENGTH = 100
    }
}
