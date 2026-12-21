package com.fatih.photoeditor.domain.model

import kotlin.math.roundToInt

/*
 * Stage 7: design tools. Everything here is a small parameter object, so it is cheap to keep in the
 * undo history and in the saved session, and nothing is ever burnt into the photo until it is exported.
 *
 * Coordinates: positions are fractions (0..1) of the finished picture (after turning and cropping), sizes
 * are fractions of its shorter side. A picture of any resolution therefore shows the same design, which is
 * what makes the preview and the export identical.
 *
 * Colours are opaque RGB ints (0xFFRRGGBB); transparency is a separate percentage where it makes sense.
 */

/** The fonts every Android phone has. They are asked for by family name, so nothing is bundled or downloaded. */
enum class FontFamily(val id: String, val systemName: String) {
    SANS("sans", "sans-serif"),
    LIGHT("light", "sans-serif-light"),
    MEDIUM("medium", "sans-serif-medium"),
    BLACK("black", "sans-serif-black"),
    CONDENSED("condensed", "sans-serif-condensed"),
    SERIF("serif", "serif"),
    MONO("mono", "monospace"),
    CURSIVE("cursive", "cursive"),
    CASUAL("casual", "casual"),
    ;

    companion object {
        fun fromId(id: String): FontFamily? = entries.firstOrNull { it.id == id }
    }
}

enum class TextAlign(val id: String) {
    LEFT("l"), CENTER("c"), RIGHT("r");

    companion object {
        fun fromId(id: String): TextAlign? = entries.firstOrNull { it.id == id }
    }
}

enum class ShapeKind(val id: String) {
    RECTANGLE("rect"), ROUNDED("round"), ELLIPSE("ellipse"), TRIANGLE("tri"), DIAMOND("diamond"),
    HEXAGON("hex"), STAR("star"), HEART("heart"), LINE("line"), ARROW("arrow");

    /** A line or an arrow has no inside, only a stroke. */
    val isLinear: Boolean get() = this == LINE || this == ARROW

    companion object {
        fun fromId(id: String): ShapeKind? = entries.firstOrNull { it.id == id }
    }
}

enum class BrushKind(val id: String) {
    /** A solid, round line. */
    PEN("pen"),

    /** Solid but wide, a little see-through. */
    MARKER("marker"),

    /** Wide, flat ended and very see-through, to mark text. */
    HIGHLIGHTER("hl"),

    /** A bright core with a glow around it. */
    NEON("neon");

    companion object {
        fun fromId(id: String): BrushKind? = entries.firstOrNull { it.id == id }
    }
}

enum class FrameStyle(val id: String) {
    POLAROID("polaroid"), FILM("film"), DOUBLE("double"), MAT("mat"), ROUNDED("rounded"),
    CORNERS("corners"), VINTAGE("vintage"), NEON("neon");

    companion object {
        fun fromId(id: String): FrameStyle? = entries.firstOrNull { it.id == id }
    }
}

enum class WatermarkPosition(val id: String) {
    TOP_LEFT("tl"), TOP("t"), TOP_RIGHT("tr"),
    LEFT("l"), CENTER("c"), RIGHT("r"),
    BOTTOM_LEFT("bl"), BOTTOM("b"), BOTTOM_RIGHT("br");

    companion object {
        fun fromId(id: String): WatermarkPosition? = entries.firstOrNull { it.id == id }
    }
}

private fun round4(value: Float): Float = (value * 10000f).roundToInt() / 10000f

private fun isRgb(color: Int): Boolean = (color ushr 24) == 0xFF
private fun isRgbOrNull(color: Int?): Boolean = color == null || isRgb(color)

/** Where an element sits: centre, size, turn and see-throughness. */
data class Placement(
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    /** Font size for text; width for the rest. In fractions of the picture's shorter side. */
    val size: Float = 0.2f,
    /** Degrees, in (-180, 180]. */
    val rotation: Float = 0f,
    /** 100 is solid. */
    val opacity: Int = 100,
) {
    val isValid: Boolean
        get() = cx.isFinite() && cy.isFinite() && size.isFinite() && rotation.isFinite() &&
            cx in MIN_CENTRE..MAX_CENTRE && cy in MIN_CENTRE..MAX_CENTRE &&
            size in MIN_SIZE..MAX_SIZE && rotation > -180f - EPSILON && rotation <= 180f &&
            opacity in MIN_OPACITY..100

    /** The same placement forced into the allowed ranges and rounded, so equal gestures give equal values. */
    fun normalized(): Placement {
        var turn = if (rotation.isFinite()) rotation % 360f else 0f
        if (turn > 180f) turn -= 360f
        if (turn <= -180f) turn += 360f
        return Placement(
            cx = round4(if (cx.isFinite()) cx.coerceIn(MIN_CENTRE, MAX_CENTRE) else 0.5f),
            cy = round4(if (cy.isFinite()) cy.coerceIn(MIN_CENTRE, MAX_CENTRE) else 0.5f),
            size = round4(if (size.isFinite()) size.coerceIn(MIN_SIZE, MAX_SIZE) else 0.2f),
            rotation = round4(turn).let { if (it <= -180f) 180f else it },
            opacity = opacity.coerceIn(MIN_OPACITY, 100),
        )
    }

    companion object {
        const val MIN_SIZE = 0.01f
        const val MAX_SIZE = 3f
        const val MIN_CENTRE = -0.5f
        const val MAX_CENTRE = 1.5f
        const val MIN_OPACITY = 5
        private const val EPSILON = 0.0001f
    }
}

/** A soft shadow behind text. Offsets and blur are fractions of the font size. */
data class TextShadow(
    val color: Int = 0xFF000000.toInt(),
    val opacity: Int = 60,
    val offsetX: Float = 0.06f,
    val offsetY: Float = 0.06f,
    val blur: Float = 0.08f,
) {
    val isValid: Boolean
        get() = isRgb(color) && opacity in 5..100 && offsetX.isFinite() && offsetY.isFinite() && blur.isFinite() &&
            offsetX in -MAX_OFFSET..MAX_OFFSET && offsetY in -MAX_OFFSET..MAX_OFFSET && blur in 0f..MAX_BLUR

    fun normalized(): TextShadow = copy(
        opacity = opacity.coerceIn(5, 100),
        offsetX = round4(offsetX.takeIf { it.isFinite() }?.coerceIn(-MAX_OFFSET, MAX_OFFSET) ?: 0f),
        offsetY = round4(offsetY.takeIf { it.isFinite() }?.coerceIn(-MAX_OFFSET, MAX_OFFSET) ?: 0f),
        blur = round4(blur.takeIf { it.isFinite() }?.coerceIn(0f, MAX_BLUR) ?: 0f),
    )

    companion object {
        const val MAX_OFFSET = 0.4f
        const val MAX_BLUR = 0.5f
    }
}

/** An outline around text; [width] is a fraction of the font size. */
data class TextOutline(val color: Int = 0xFF000000.toInt(), val width: Float = 0.06f) {
    val isValid: Boolean get() = isRgb(color) && width.isFinite() && width in MIN_WIDTH..MAX_WIDTH

    fun normalized(): TextOutline = copy(width = round4(width.takeIf { it.isFinite() }?.coerceIn(MIN_WIDTH, MAX_WIDTH) ?: MIN_WIDTH))

    companion object {
        const val MIN_WIDTH = 0.01f
        const val MAX_WIDTH = 0.25f
    }
}

sealed interface DesignElement {
    val id: String
    val isValid: Boolean
    val pointCount: Int get() = 0
    fun withId(id: String): DesignElement
}

/** An element that has a place and a size, so it can be picked, moved, turned and scaled. */
sealed interface PlacedElement : DesignElement {
    val placement: Placement
    override fun withId(id: String): PlacedElement
    fun withPlacement(placement: Placement): PlacedElement
}

data class TextElement(
    override val id: String,
    override val placement: Placement,
    val text: String,
    val font: FontFamily = FontFamily.SANS,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val align: TextAlign = TextAlign.CENTER,
    val color: Int = 0xFFFFFFFF.toInt(),
    val shadow: TextShadow? = null,
    val outline: TextOutline? = null,
    /** A filled box behind the text, or null for none. */
    val backdrop: Int? = null,
    /** Shows every letter as a capital; [text] itself keeps what was typed. */
    val uppercase: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    /** Extra space after every letter, in font sizes (0.1 is a tenth of the size). */
    val letterSpacing: Float = 0f,
    /** The height of a line, in font sizes. */
    val lineSpacing: Float = DEFAULT_LINE_SPACING,
) : PlacedElement {
    override val isValid: Boolean
        get() = ID.matches(id) && placement.isValid && text.length in 1..MAX_LENGTH && text.isNotBlank() &&
            text.lines().size <= MAX_LINES && isRgb(color) && shadow?.isValid != false &&
            outline?.isValid != false && isRgbOrNull(backdrop) &&
            letterSpacing.isFinite() && letterSpacing in MIN_LETTER_SPACING..MAX_LETTER_SPACING &&
            lineSpacing.isFinite() && lineSpacing in MIN_LINE_SPACING..MAX_LINE_SPACING

    /** The text as it is drawn. */
    val shown: String get() = if (uppercase) text.uppercase() else text

    override fun withId(id: String): TextElement = copy(id = id)
    override fun withPlacement(placement: Placement): TextElement = copy(placement = placement.normalized())

    companion object {
        const val MAX_LENGTH = 300
        const val MAX_LINES = 12
        const val DEFAULT_LINE_SPACING = 1.18f
        const val MIN_LETTER_SPACING = -0.1f
        const val MAX_LETTER_SPACING = 0.5f
        const val MIN_LINE_SPACING = 0.8f
        const val MAX_LINE_SPACING = 2.5f
    }
}

data class StickerElement(
    override val id: String,
    override val placement: Placement,
    val stickerId: String,
    /** Replaces the colour of the parts of the sticker that can be tinted; null keeps its own colours. */
    val tint: Int? = null,
    val flipped: Boolean = false,
) : PlacedElement {
    override val isValid: Boolean
        get() = ID.matches(id) && placement.isValid && STICKER_ID.matches(stickerId) && isRgbOrNull(tint)

    override fun withId(id: String): StickerElement = copy(id = id)
    override fun withPlacement(placement: Placement): StickerElement = copy(placement = placement.normalized())
}

data class ShapeElement(
    override val id: String,
    override val placement: Placement,
    val kind: ShapeKind,
    val fill: Int? = 0xFFC6F135.toInt(),
    val stroke: Int? = null,
    /** Fraction of the picture's shorter side. */
    val strokeWidth: Float = 0.01f,
    /** Height divided by width. */
    val aspect: Float = 1f,
    /** Roundness of [ShapeKind.ROUNDED], 0 (square) to 1 (pill). */
    val corner: Float = 0.25f,
) : PlacedElement {
    override val isValid: Boolean
        get() = ID.matches(id) && placement.isValid && isRgbOrNull(fill) && isRgbOrNull(stroke) &&
            strokeWidth.isFinite() && strokeWidth in 0f..MAX_STROKE && aspect.isFinite() && aspect in MIN_ASPECT..MAX_ASPECT &&
            corner.isFinite() && corner in 0f..1f &&
            if (kind.isLinear) stroke != null && strokeWidth > 0f else fill != null || (stroke != null && strokeWidth > 0f)

    override fun withId(id: String): ShapeElement = copy(id = id)
    override fun withPlacement(placement: Placement): ShapeElement = copy(placement = placement.normalized())

    fun normalized(): ShapeElement = copy(
        placement = placement.normalized(),
        strokeWidth = round4(strokeWidth.takeIf { it.isFinite() }?.coerceIn(0f, MAX_STROKE) ?: 0f),
        aspect = round4(aspect.takeIf { it.isFinite() }?.coerceIn(MIN_ASPECT, MAX_ASPECT) ?: 1f),
        corner = round4(corner.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f),
    )

    companion object {
        const val MAX_STROKE = 0.1f
        const val MIN_ASPECT = 0.1f
        const val MAX_ASPECT = 5f
    }
}

/** One freehand line. [points] are x, y, x, y... as fractions of the picture. */
data class StrokeElement(
    override val id: String,
    val brush: BrushKind,
    val color: Int,
    /** Fraction of the picture's shorter side. */
    val width: Float,
    val opacity: Int,
    val points: List<Float>,
) : DesignElement {
    override val pointCount: Int get() = points.size / 2

    override val isValid: Boolean
        get() = ID.matches(id) && isRgb(color) && width.isFinite() && width in MIN_WIDTH..MAX_WIDTH &&
            opacity in MIN_OPACITY..100 && points.size >= 2 && points.size % 2 == 0 && pointCount <= MAX_POINTS &&
            points.all { it.isFinite() && it in Placement.MIN_CENTRE..Placement.MAX_CENTRE }

    override fun withId(id: String): StrokeElement = copy(id = id)

    companion object {
        const val MIN_WIDTH = 0.001f
        const val MAX_WIDTH = 0.2f
        const val MIN_OPACITY = 5
        const val MAX_POINTS = 600
    }
}

data class Frame(
    val style: FrameStyle,
    val color: Int,
    /** The second colour of the style: a line, the holes of a film, a glow. */
    val accent: Int,
    /** Fraction of the picture's shorter side; what it means depends on the style. */
    val thickness: Float = 0.06f,
) {
    val isValid: Boolean
        get() = isRgb(color) && isRgb(accent) && thickness.isFinite() && thickness in MIN_THICKNESS..MAX_THICKNESS

    fun normalized(): Frame = copy(thickness = round4(thickness.takeIf { it.isFinite() }?.coerceIn(MIN_THICKNESS, MAX_THICKNESS) ?: 0.06f))

    companion object {
        const val MIN_THICKNESS = 0.02f
        const val MAX_THICKNESS = 0.2f
    }
}

/** A plain band round the edge, optionally with rounded picture corners. */
data class Border(
    val color: Int = 0xFFFFFFFF.toInt(),
    /** Fraction of the picture's shorter side. */
    val thickness: Float = 0.03f,
    /** Fraction of the picture's shorter side. */
    val radius: Float = 0f,
) {
    val isValid: Boolean
        get() = isRgb(color) && thickness.isFinite() && thickness in 0f..MAX_THICKNESS && radius.isFinite() &&
            radius in 0f..MAX_RADIUS && (thickness > 0f || radius > 0f)

    fun normalized(): Border = copy(
        thickness = round4(thickness.takeIf { it.isFinite() }?.coerceIn(0f, MAX_THICKNESS) ?: 0f),
        radius = round4(radius.takeIf { it.isFinite() }?.coerceIn(0f, MAX_RADIUS) ?: 0f),
    )

    companion object {
        const val MAX_THICKNESS = 0.15f
        const val MAX_RADIUS = 0.5f
    }
}

/** A line of text printed over the picture, once or repeated across it. */
data class Watermark(
    val text: String,
    val font: FontFamily = FontFamily.SANS,
    val bold: Boolean = false,
    val color: Int = 0xFFFFFFFF.toInt(),
    val opacity: Int = 55,
    /** Font size, fraction of the picture's shorter side. */
    val size: Float = 0.04f,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val tiled: Boolean = false,
) {
    val isValid: Boolean
        get() = text.length in 1..MAX_LENGTH && text.isNotBlank() && '\n' !in text && isRgb(color) &&
            opacity in 5..100 && size.isFinite() && size in MIN_SIZE..MAX_SIZE

    fun normalized(): Watermark = copy(
        opacity = opacity.coerceIn(5, 100),
        size = round4(size.takeIf { it.isFinite() }?.coerceIn(MIN_SIZE, MAX_SIZE) ?: 0.04f),
    )

    companion object {
        const val MAX_LENGTH = 60
        const val MIN_SIZE = 0.015f
        const val MAX_SIZE = 0.15f
    }
}

private val ID = Regex("E[0-9]{1,6}")
private val STICKER_ID = Regex("[a-z0-9_]{1,24}")

/**
 * Everything of the design tools for one picture. Draw order, bottom to top: the frame and the border,
 * then [elements] (lowest first), then the watermark.
 *
 * @property nextId the number the next new element gets
 */
data class Design(
    val elements: List<DesignElement> = emptyList(),
    val frame: Frame? = null,
    val border: Border? = null,
    val watermark: Watermark? = null,
    val nextId: Int = 1,
) {
    val isNone: Boolean get() = elements.isEmpty() && frame == null && border == null && watermark == null

    /** Text, stickers and shapes, in draw order. */
    val placed: List<PlacedElement> get() = elements.filterIsInstance<PlacedElement>()
    val strokes: List<StrokeElement> get() = elements.filterIsInstance<StrokeElement>()
    val pointCount: Int get() = elements.sumOf { it.pointCount }

    val isValid: Boolean
        get() = placed.size <= MAX_OBJECTS && strokes.size <= MAX_STROKES && pointCount <= MAX_TOTAL_POINTS &&
            elements.all { it.isValid } && elements.map { it.id }.toSet().size == elements.size &&
            nextId in 1..MAX_ID && elements.all { (ID_NUMBER.find(it.id)?.value?.toIntOrNull() ?: Int.MAX_VALUE) < nextId } &&
            frame?.isValid != false && border?.isValid != false && watermark?.isValid != false

    fun find(id: String): DesignElement? = elements.firstOrNull { it.id == id }
    fun findPlaced(id: String): PlacedElement? = find(id) as? PlacedElement

    fun canAdd(element: DesignElement): Boolean {
        if (nextId > MAX_ID) return false
        return when (element) {
            is PlacedElement -> placed.size < MAX_OBJECTS
            is StrokeElement -> strokes.size < MAX_STROKES && pointCount + element.pointCount <= MAX_TOTAL_POINTS
        }
    }

    /** Puts [element] on top and gives it its id (whatever id it came with). Unchanged when it does not fit or is invalid. */
    fun added(element: DesignElement): Design {
        val numbered = element.withId("E$nextId")
        if (!canAdd(numbered) || !numbered.isValid) return this
        return copy(elements = elements + numbered, nextId = nextId + 1)
    }

    fun removed(id: String): Design =
        if (find(id) == null) this else copy(elements = elements.filter { it.id != id })

    /** Replaces one placed element; a result that is not valid, or of another kind, changes nothing. */
    fun changed(id: String, change: (PlacedElement) -> PlacedElement): Design {
        val old = findPlaced(id) ?: return this
        val new = change(old)
        if (new.id != id || new::class != old::class || !new.isValid) return this
        return copy(elements = elements.map { if (it.id == id) new else it })
    }

    /** A copy right above the original, a little to the side. */
    fun duplicated(id: String): Design {
        val original = findPlaced(id) ?: return this
        if (placed.size >= MAX_OBJECTS || nextId > MAX_ID) return this
        val p = original.placement
        val twin = original.withId("E$nextId").withPlacement(p.copy(cx = p.cx + DUPLICATE_SHIFT, cy = p.cy + DUPLICATE_SHIFT))
        val at = elements.indexOfFirst { it.id == id } + 1
        return copy(elements = elements.take(at) + twin + elements.drop(at), nextId = nextId + 1)
    }

    /** Moves a placed element [offset] places up (positive) or down among the placed elements; strokes stay where they are. */
    fun moved(id: String, offset: Int): Design {
        val list = placed
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) return this
        val to = (from + offset).coerceIn(0, list.lastIndex)
        if (to == from) return this
        val reordered = list.toMutableList().apply { add(to, removeAt(from)) }
        var next = 0
        return copy(elements = elements.map { if (it is PlacedElement) reordered[next++] else it })
    }

    fun withoutStrokes(): Design = if (strokes.isEmpty()) this else copy(elements = elements.filterNot { it is StrokeElement })

    companion object {
        const val MAX_OBJECTS = 30
        const val MAX_STROKES = 80
        const val MAX_TOTAL_POINTS = 8000
        const val MAX_ID = 999_999
        const val DUPLICATE_SHIFT = 0.04f
        private val ID_NUMBER = Regex("[0-9]+")
        val None = Design()

        /** Builds a design from parts read from outside (a saved session); null when it breaks a limit. */
        fun fromParts(
            elements: List<DesignElement>,
            frame: Frame?,
            border: Border?,
            watermark: Watermark?,
            nextId: Int,
        ): Design? = Design(elements, frame, border, watermark, nextId).takeIf { it.isValid }
    }
}
