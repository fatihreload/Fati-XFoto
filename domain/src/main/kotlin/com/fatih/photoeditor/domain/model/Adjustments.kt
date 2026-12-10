package com.fatih.photoeditor.domain.model

/**
 * The adjustment sliders, in the order they are shown.
 * Append only: the order is part of the saved-edit format.
 */
enum class AdjustmentKind {
    EXPOSURE,
    BRIGHTNESS,
    CONTRAST,
    HIGHLIGHTS,
    SHADOWS,
    WHITES,
    BLACKS,
    SATURATION,
    VIBRANCE,
    TEMPERATURE,
    TINT,
}

/**
 * Slider positions, each from -100 to +100 with 0 meaning "unchanged".
 * Whole numbers keep equality exact, so undo history never records a no-op.
 */
data class Adjustments(
    val exposure: Int = 0,
    val brightness: Int = 0,
    val contrast: Int = 0,
    val highlights: Int = 0,
    val shadows: Int = 0,
    val whites: Int = 0,
    val blacks: Int = 0,
    val saturation: Int = 0,
    val vibrance: Int = 0,
    val temperature: Int = 0,
    val tint: Int = 0,
) {
    init {
        for (kind in AdjustmentKind.entries) {
            require(get(kind) in RANGE) { "$kind out of range: ${get(kind)}" }
        }
    }

    val isNone: Boolean get() = this == None

    operator fun get(kind: AdjustmentKind): Int = when (kind) {
        AdjustmentKind.EXPOSURE -> exposure
        AdjustmentKind.BRIGHTNESS -> brightness
        AdjustmentKind.CONTRAST -> contrast
        AdjustmentKind.HIGHLIGHTS -> highlights
        AdjustmentKind.SHADOWS -> shadows
        AdjustmentKind.WHITES -> whites
        AdjustmentKind.BLACKS -> blacks
        AdjustmentKind.SATURATION -> saturation
        AdjustmentKind.VIBRANCE -> vibrance
        AdjustmentKind.TEMPERATURE -> temperature
        AdjustmentKind.TINT -> tint
    }

    /** A copy with one slider moved; out-of-range values are pulled back to the range. */
    fun withValue(kind: AdjustmentKind, value: Int): Adjustments {
        val v = value.coerceIn(MIN, MAX)
        return when (kind) {
            AdjustmentKind.EXPOSURE -> copy(exposure = v)
            AdjustmentKind.BRIGHTNESS -> copy(brightness = v)
            AdjustmentKind.CONTRAST -> copy(contrast = v)
            AdjustmentKind.HIGHLIGHTS -> copy(highlights = v)
            AdjustmentKind.SHADOWS -> copy(shadows = v)
            AdjustmentKind.WHITES -> copy(whites = v)
            AdjustmentKind.BLACKS -> copy(blacks = v)
            AdjustmentKind.SATURATION -> copy(saturation = v)
            AdjustmentKind.VIBRANCE -> copy(vibrance = v)
            AdjustmentKind.TEMPERATURE -> copy(temperature = v)
            AdjustmentKind.TINT -> copy(tint = v)
        }
    }

    companion object {
        const val MIN = -100
        const val MAX = 100

        /** The exposure slider's full travel, in stops (EV), in each direction. */
        const val EXPOSURE_RANGE_EV = 2f
        val RANGE = MIN..MAX
        val None = Adjustments()
    }
}
