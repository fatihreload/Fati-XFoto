package com.fatih.photoeditor.domain.model

/*
 * Stage 3 parameters. Everything here is plain, immutable data stored beside the photo
 * (non-destructive). Enum order is part of the saved format: only ever append.
 */

enum class HslBand { RED, ORANGE, YELLOW, GREEN, AQUA, BLUE, PURPLE, MAGENTA }

enum class HslChannel { HUE, SATURATION, LUMINANCE }

/** Hue, saturation and luminance shifts for the eight colour bands, each -100..100. */
data class HslSettings(val values: List<Int> = List(SIZE) { 0 }) {
    init {
        require(values.size == SIZE) { "HSL needs $SIZE values" }
    }

    val isNone: Boolean get() = values.all { it == 0 }

    operator fun get(band: HslBand, channel: HslChannel): Int = values[index(band, channel)]

    fun with(band: HslBand, channel: HslChannel, value: Int): HslSettings {
        val next = values.toMutableList()
        next[index(band, channel)] = value.coerceIn(MIN, MAX)
        return HslSettings(next)
    }

    /** Puts one band back to zero. */
    fun resetBand(band: HslBand): HslSettings {
        var result = this
        for (channel in HslChannel.entries) result = result.with(band, channel, 0)
        return result
    }

    companion object {
        const val MIN = -100
        const val MAX = 100
        val SIZE = HslBand.entries.size * HslChannel.entries.size
        val None = HslSettings()

        fun index(band: HslBand, channel: HslChannel): Int =
            band.ordinal * HslChannel.entries.size + channel.ordinal
    }
}

enum class CurveChannel { MASTER, RED, GREEN, BLUE }

/** A control point of a curve. Both coordinates are in permille (0..1000). */
data class CurvePoint(val x: Int, val y: Int)

/**
 * One tone curve: control points sorted by x, the first at x = 0 and the last at x = 1000.
 * The end points can move up and down (lifting blacks, dimming whites) but not sideways.
 */
data class Curve(val points: List<CurvePoint> = listOf(CurvePoint(0, 0), CurvePoint(FULL, FULL))) {

    val isIdentity: Boolean get() = this == Identity

    val isValid: Boolean
        get() = points.size in 2..MAX_POINTS &&
            points.first().x == 0 &&
            points.last().x == FULL &&
            points.all { it.y in 0..FULL } &&
            points.zipWithNext().all { (a, b) -> b.x - a.x >= MIN_GAP }

    /** Index of the point nearest to ([x], [y]) within [radius] permille, or -1. */
    fun nearest(x: Int, y: Int, radius: Int): Int {
        var best = -1
        var bestDistance = Long.MAX_VALUE
        for ((index, point) in points.withIndex()) {
            val dx = (point.x - x).toLong()
            val dy = (point.y - y).toLong()
            val distance = dx * dx + dy * dy
            if (distance <= radius.toLong() * radius && distance < bestDistance) {
                best = index
                bestDistance = distance
            }
        }
        return best
    }

    /** Moves a point; neighbours and the ends stay in order. */
    fun move(index: Int, x: Int, y: Int): Curve {
        if (index !in points.indices) return this
        val newY = y.coerceIn(0, FULL)
        val newX = when (index) {
            0 -> 0
            points.lastIndex -> FULL
            else -> x.coerceIn(points[index - 1].x + MIN_GAP, points[index + 1].x - MIN_GAP)
        }
        val next = points.toMutableList()
        next[index] = CurvePoint(newX, newY)
        return Curve(next)
    }

    /** Adds a point and returns the new curve; unchanged if it is too close to another or full. */
    fun insert(x: Int, y: Int): Curve {
        if (points.size >= MAX_POINTS) return this
        val newX = x.coerceIn(0, FULL)
        if (points.any { kotlin.math.abs(it.x - newX) < MIN_GAP }) return this
        val next = (points + CurvePoint(newX, y.coerceIn(0, FULL))).sortedBy { it.x }
        return Curve(next)
    }

    /** Removes an inner point. The two end points can never be removed. */
    fun remove(index: Int): Curve {
        if (index <= 0 || index >= points.lastIndex) return this
        return Curve(points.filterIndexed { i, _ -> i != index })
    }

    companion object {
        const val FULL = 1000
        const val MAX_POINTS = 12
        const val MIN_GAP = 20
        val Identity = Curve()
    }
}

/** The master curve, applied after the three single-channel curves. */
data class Curves(
    val master: Curve = Curve.Identity,
    val red: Curve = Curve.Identity,
    val green: Curve = Curve.Identity,
    val blue: Curve = Curve.Identity,
) {
    val isNone: Boolean get() = master.isIdentity && red.isIdentity && green.isIdentity && blue.isIdentity

    operator fun get(channel: CurveChannel): Curve = when (channel) {
        CurveChannel.MASTER -> master
        CurveChannel.RED -> red
        CurveChannel.GREEN -> green
        CurveChannel.BLUE -> blue
    }

    fun with(channel: CurveChannel, curve: Curve): Curves = when (channel) {
        CurveChannel.MASTER -> copy(master = curve)
        CurveChannel.RED -> copy(red = curve)
        CurveChannel.GREEN -> copy(green = curve)
        CurveChannel.BLUE -> copy(blue = curve)
    }

    val isValid: Boolean get() = CurveChannel.entries.all { this[it].isValid }

    companion object {
        val None = Curves()
    }
}

enum class WheelRange { SHADOWS, MIDTONES, HIGHLIGHTS, GLOBAL }

/**
 * One colour wheel: the direction ([hue], degrees) and strength ([saturation]) of a tint,
 * plus a brightness shift ([luminance]) for the tones that wheel covers.
 */
data class Wheel(val hue: Int = 0, val saturation: Int = 0, val luminance: Int = 0) {
    /** The hue means nothing without saturation. */
    val isNone: Boolean get() = saturation == 0 && luminance == 0

    val isValid: Boolean
        get() = hue in 0 until FULL_TURN && saturation in 0..MAX_SATURATION &&
            luminance in MIN_LUMINANCE..MAX_LUMINANCE

    companion object {
        const val FULL_TURN = 360
        const val MAX_SATURATION = 100
        const val MIN_LUMINANCE = -100
        const val MAX_LUMINANCE = 100
        val None = Wheel()
    }
}

/**
 * Shadows and highlights wheels act as split toning; the global wheel tints everything.
 */
data class ColorWheels(
    val shadows: Wheel = Wheel.None,
    val midtones: Wheel = Wheel.None,
    val highlights: Wheel = Wheel.None,
    val global: Wheel = Wheel.None,
) {
    val isNone: Boolean get() = shadows.isNone && midtones.isNone && highlights.isNone && global.isNone

    operator fun get(range: WheelRange): Wheel = when (range) {
        WheelRange.SHADOWS -> shadows
        WheelRange.MIDTONES -> midtones
        WheelRange.HIGHLIGHTS -> highlights
        WheelRange.GLOBAL -> global
    }

    fun with(range: WheelRange, wheel: Wheel): ColorWheels = when (range) {
        WheelRange.SHADOWS -> copy(shadows = wheel)
        WheelRange.MIDTONES -> copy(midtones = wheel)
        WheelRange.HIGHLIGHTS -> copy(highlights = wheel)
        WheelRange.GLOBAL -> copy(global = wheel)
    }

    companion object {
        val None = ColorWheels()
    }
}

enum class TonalRange { SHADOWS, MIDTONES, HIGHLIGHTS }

enum class BalanceAxis { CYAN_RED, MAGENTA_GREEN, YELLOW_BLUE }

/** Moves one tonal range toward red / green / blue (positive) or cyan / magenta / yellow (negative). */
data class BalanceRange(
    val cyanRed: Int = 0,
    val magentaGreen: Int = 0,
    val yellowBlue: Int = 0,
) {
    val isNone: Boolean get() = cyanRed == 0 && magentaGreen == 0 && yellowBlue == 0

    operator fun get(axis: BalanceAxis): Int = when (axis) {
        BalanceAxis.CYAN_RED -> cyanRed
        BalanceAxis.MAGENTA_GREEN -> magentaGreen
        BalanceAxis.YELLOW_BLUE -> yellowBlue
    }

    fun with(axis: BalanceAxis, value: Int): BalanceRange {
        val v = value.coerceIn(MIN, MAX)
        return when (axis) {
            BalanceAxis.CYAN_RED -> copy(cyanRed = v)
            BalanceAxis.MAGENTA_GREEN -> copy(magentaGreen = v)
            BalanceAxis.YELLOW_BLUE -> copy(yellowBlue = v)
        }
    }

    val isValid: Boolean
        get() = cyanRed in MIN..MAX && magentaGreen in MIN..MAX && yellowBlue in MIN..MAX

    companion object {
        const val MIN = -100
        const val MAX = 100
    }
}

data class ColorBalance(
    val shadows: BalanceRange = BalanceRange(),
    val midtones: BalanceRange = BalanceRange(),
    val highlights: BalanceRange = BalanceRange(),
    /** Keeps the brightness of every pixel while its colour moves. */
    val preserveLuminosity: Boolean = true,
) {
    /** The luminosity switch alone changes nothing, so it does not count. */
    val isNone: Boolean get() = shadows.isNone && midtones.isNone && highlights.isNone

    operator fun get(range: TonalRange): BalanceRange = when (range) {
        TonalRange.SHADOWS -> shadows
        TonalRange.MIDTONES -> midtones
        TonalRange.HIGHLIGHTS -> highlights
    }

    fun with(range: TonalRange, value: BalanceRange): ColorBalance = when (range) {
        TonalRange.SHADOWS -> copy(shadows = value)
        TonalRange.MIDTONES -> copy(midtones = value)
        TonalRange.HIGHLIGHTS -> copy(highlights = value)
    }

    val isValid: Boolean get() = shadows.isValid && midtones.isValid && highlights.isValid

    companion object {
        val None = ColorBalance()
    }
}

/**
 * Which look-up table is applied and how strongly. The table itself lives outside the edit
 * (built in, or a copy of an imported file), so the edit stays small and is never tied to a
 * file path that may disappear.
 */
data class LutSelection(val id: String, val strength: Int = DEFAULT_STRENGTH) {
    val isValid: Boolean get() = isValidId(id) && strength in 0..MAX_STRENGTH

    companion object {
        const val MAX_STRENGTH = 100
        const val DEFAULT_STRENGTH = 100
        private const val MAX_ID_LENGTH = 64

        /** Letters, digits and `- _ . :` only, so an id can never break the saved format. */
        fun isValidId(id: String): Boolean =
            id.isNotEmpty() && id.length <= MAX_ID_LENGTH &&
                id.all { it.isLetterOrDigit() && it.code < 128 || it in "-_.:" }
    }
}

/** Everything Stage 3 can change about the colours of a photo. */
data class ColorGrading(
    val hsl: HslSettings = HslSettings.None,
    val curves: Curves = Curves.None,
    val wheels: ColorWheels = ColorWheels.None,
    val balance: ColorBalance = ColorBalance.None,
    val lut: LutSelection? = null,
) {
    val isNone: Boolean
        get() = hsl.isNone && curves.isNone && wheels.isNone && balance.isNone && lut == null

    val isValid: Boolean
        get() = curves.isValid && balance.isValid && lut?.isValid != false &&
            WheelRange.entries.all { wheels[it].isValid } &&
            hsl.values.all { it in HslSettings.MIN..HslSettings.MAX }

    companion object {
        val None = ColorGrading()
    }
}
