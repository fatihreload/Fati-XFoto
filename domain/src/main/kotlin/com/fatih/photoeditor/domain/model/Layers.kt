package com.fatih.photoeditor.domain.model

import kotlin.math.roundToInt

/**
 * How a layer's colours mix with what lies under it. [id] is what is saved, so it must never change
 * once released. The sixteen modes and their formulas are the ones of the W3C "Compositing and
 * Blending" specification, which Photoshop and most editors follow.
 */
enum class BlendMode(val id: String) {
    NORMAL("normal"),
    DARKEN("darken"),
    MULTIPLY("multiply"),
    COLOR_BURN("colorburn"),
    LIGHTEN("lighten"),
    SCREEN("screen"),
    COLOR_DODGE("colordodge"),
    OVERLAY("overlay"),
    SOFT_LIGHT("softlight"),
    HARD_LIGHT("hardlight"),
    DIFFERENCE("difference"),
    EXCLUSION("exclusion"),
    HUE("hue"),
    SATURATION("saturation"),
    COLOR("color"),
    LUMINOSITY("luminosity"),
    ;

    companion object {
        fun fromId(id: String): BlendMode? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Where a layer sits on the upright photo.
 *
 * @property cx centre, as a fraction of the photo's width
 * @property cy centre, as a fraction of the photo's height
 * @property scale the layer's width as a fraction of the photo's width; its height follows from its own proportions
 * @property rotation degrees clockwise, in (-180, 180]
 * @property flipH mirrored left to right (before turning)
 * @property flipV mirrored top to bottom (before turning)
 */
data class LayerTransform(
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
) {
    val isValid: Boolean
        get() = cx.isFinite() && cy.isFinite() && scale.isFinite() && rotation.isFinite() &&
            cx in MIN_CENTRE..MAX_CENTRE && cy in MIN_CENTRE..MAX_CENTRE &&
            scale in MIN_SCALE..MAX_SCALE && rotation > -180f - EPSILON && rotation <= 180f

    companion object {
        const val MIN_SCALE = 0.02f
        const val MAX_SCALE = 8f
        const val MIN_CENTRE = -1f
        const val MAX_CENTRE = 2f
        private const val EPSILON = 0.0001f

        /** An angle brought into (-180, 180]. */
        fun normalizeAngle(degrees: Float): Float {
            if (!degrees.isFinite()) return 0f
            var a = degrees % 360f
            if (a > 180f) a -= 360f
            if (a <= -180f) a += 360f
            return a
        }

        private fun round4(v: Float): Float = (v * 10000f).roundToInt() / 10000f
        private fun round2(v: Float): Float = (v * 100f).roundToInt() / 100f

        /** A transform with every number clamped and rounded as it will be saved. */
        fun create(
            cx: Float,
            cy: Float,
            scale: Float,
            rotation: Float,
            flipH: Boolean = false,
            flipV: Boolean = false,
        ): LayerTransform = LayerTransform(
            cx = round4(if (cx.isFinite()) cx.coerceIn(MIN_CENTRE, MAX_CENTRE) else 0.5f),
            cy = round4(if (cy.isFinite()) cy.coerceIn(MIN_CENTRE, MAX_CENTRE) else 0.5f),
            scale = round4(if (scale.isFinite()) scale.coerceIn(MIN_SCALE, MAX_SCALE) else 1f),
            rotation = round2(normalizeAngle(rotation)).let { if (it <= -180f) 180f else it },
            flipH = flipH,
            flipV = flipV,
        )
    }
}

/** Where a layer's pixels come from. */
sealed interface LayerSource {

    /**
     * A picture added from the gallery. The app keeps its own copy under [assetId], at most a few
     * thousand pixels wide; [width] and [height] are the size of that copy.
     */
    data class Image(val assetId: String, val width: Int, val height: Int) : LayerSource {
        val isValid: Boolean
            get() = ASSET_ID.matches(assetId) && width in 1..MAX_EDGE && height in 1..MAX_EDGE

        companion object {
            val ASSET_ID = Regex("[a-z0-9]{8,40}")
            const val MAX_EDGE = 8192
        }
    }

    /** A second copy of the photo itself (after retouching, before the pixel edits), to blend with the photo. */
    data object BaseCopy : LayerSource
}

/** Whether a mask step shows more of the layer or hides more of it. */
enum class MaskMode(val id: String) {
    REVEAL("r"),
    HIDE("h"),
    ;

    companion object {
        fun fromId(id: String): MaskMode? = entries.firstOrNull { it.id == id }
    }
}

/** A position on a layer's own picture: 0..1 across its width and height (a little beyond is allowed). */
data class MaskPoint(val x: Float, val y: Float) {
    val isValid: Boolean
        get() = x.isFinite() && y.isFinite() && x in MIN..MAX && y in MIN..MAX

    companion object {
        const val MIN = -0.5f
        const val MAX = 1.5f

        fun create(x: Float, y: Float) = MaskPoint(
            ((x.coerceIn(MIN, MAX)) * 10000f).roundToInt() / 10000f,
            ((y.coerceIn(MIN, MAX)) * 10000f).roundToInt() / 10000f,
        )
    }
}

/**
 * One step of a layer mask. A mask starts all visible (or all hidden) and the steps are applied one
 * after the other, so what is saved is a few numbers and not a picture. Positions are fractions of the
 * layer's own picture and sizes fractions of its long side, so a step gives the same mask on the small
 * preview and on the full-size export.
 */
sealed interface MaskOp {
    val isValid: Boolean

    /** A brush stroke that shows ([MaskMode.REVEAL], the brush) or hides ([MaskMode.HIDE], the eraser) the layer. */
    data class Stroke(
        val mode: MaskMode,
        val points: List<MaskPoint>,
        val radius: Float,
        val hardness: Int,
        val strength: Int,
    ) : MaskOp {
        override val isValid: Boolean
            get() = points.size in 1..MAX_POINTS && points.all { it.isValid } &&
                radius.isFinite() && radius in MIN_RADIUS..MAX_RADIUS &&
                hardness in 0..100 && strength in 1..100

        companion object {
            const val MAX_POINTS = 160
            const val MIN_RADIUS = 0.002f
            const val MAX_RADIUS = 0.5f

            fun create(mode: MaskMode, points: List<MaskPoint>, radius: Float, hardness: Int, strength: Int) = Stroke(
                mode,
                points.map { MaskPoint.create(it.x, it.y) },
                (radius.coerceIn(MIN_RADIUS, MAX_RADIUS) * 10000f).roundToInt() / 10000f,
                hardness.coerceIn(0, 100),
                strength.coerceIn(1, 100),
            )
        }
    }

    /**
     * A selection (a closed shape, any of rectangle, ellipse or freehand) filled into the mask.
     *
     * @property polygon the corners of the shape; at least three
     * @property feather how far the edge fades, as a fraction of the layer's long side
     * @property invert fill everything outside the shape instead
     */
    data class Region(
        val mode: MaskMode,
        val polygon: List<MaskPoint>,
        val feather: Float,
        val invert: Boolean,
    ) : MaskOp {
        override val isValid: Boolean
            get() = polygon.size in 3..MAX_POINTS && polygon.all { it.isValid } &&
                feather.isFinite() && feather in 0f..MAX_FEATHER

        companion object {
            const val MAX_POINTS = 128
            const val MAX_FEATHER = 0.2f

            fun create(mode: MaskMode, polygon: List<MaskPoint>, feather: Float, invert: Boolean) = Region(
                mode,
                polygon.map { MaskPoint.create(it.x, it.y) },
                ((if (feather.isFinite()) feather.coerceIn(0f, MAX_FEATHER) else 0f) * 10000f).roundToInt() / 10000f,
                invert,
            )
        }
    }

    /**
     * Every pixel of the layer whose colour is close to the given one, wherever it is (like picking a
     * colour range).
     *
     * @property tolerance 0..100: how far a colour may be from the chosen one
     * @property softness 0..100: how much of that distance is a gradual fade
     */
    data class ColorRange(
        val mode: MaskMode,
        val red: Int,
        val green: Int,
        val blue: Int,
        val tolerance: Int,
        val softness: Int,
        val invert: Boolean,
    ) : MaskOp {
        override val isValid: Boolean
            get() = red in 0..255 && green in 0..255 && blue in 0..255 && tolerance in 0..100 && softness in 0..100
    }

    /** Swaps shown and hidden over the whole layer. */
    data object Invert : MaskOp {
        override val isValid: Boolean get() = true
    }
}

/**
 * The mask of a layer: where the layer shows through. [hideAll] says whether it starts all hidden
 * ("hide all") or all visible ("reveal all").
 */
data class LayerMask(val hideAll: Boolean = false, val ops: List<MaskOp> = emptyList()) {

    /** How many positions the steps hold; bounded so the saved edit stays small. */
    val pointCount: Int
        get() = ops.sumOf {
            when (it) {
                is MaskOp.Stroke -> it.points.size
                is MaskOp.Region -> it.polygon.size
                else -> 1
            }
        }

    val isValid: Boolean get() = ops.size <= MAX_OPS && ops.all { it.isValid }

    init {
        require(isValid) { "Invalid layer mask" }
    }

    /** Nothing was done to it yet: the whole layer still shows. */
    val isPlain: Boolean get() = !hideAll && ops.isEmpty()

    fun canAdd(op: MaskOp): Boolean = ops.size < MAX_OPS && op.isValid

    fun plus(op: MaskOp): LayerMask = if (canAdd(op)) copy(ops = ops + op) else this

    companion object {
        const val MAX_OPS = 150

        fun fromParts(hideAll: Boolean, ops: List<MaskOp>): LayerMask? =
            if (ops.size <= MAX_OPS && ops.all { it.isValid }) LayerMask(hideAll, ops) else null
    }
}

/**
 * One layer above the photo.
 *
 * @property id "L" and a number, unique in the edit
 * @property opacity 0..100
 * @property mask null when the layer has none
 */
data class Layer(
    val id: String,
    val source: LayerSource,
    val transform: LayerTransform = LayerTransform(),
    val opacity: Int = 100,
    val blend: BlendMode = BlendMode.NORMAL,
    val visible: Boolean = true,
    val mask: LayerMask? = null,
) {
    val isValid: Boolean
        get() = ID.matches(id) && transform.isValid && opacity in 0..100 &&
            (source !is LayerSource.Image || source.isValid) && (mask?.isValid ?: true)

    /** The number inside [id], for names such as "Layer 3". */
    val number: Int get() = id.drop(1).toIntOrNull() ?: 0

    /** Whether it changes the picture at all. */
    val isShown: Boolean get() = visible && opacity > 0

    companion object {
        val ID = Regex("L[0-9]{1,6}")
    }
}

/**
 * The layers of an edit, lowest first. They are placed on the upright photo after the retouching and
 * before turning, cropping and every pixel edit, so turning or cropping takes them along and
 * adjustments, grading, filters and effects work on the picture as a whole.
 *
 * @property nextId the number the next new layer gets
 */
data class Layers(val items: List<Layer> = emptyList(), val nextId: Int = 1) {
    val isNone: Boolean get() = items.isEmpty()

    /** All the positions saved in masks. */
    val totalPoints: Int get() = items.sumOf { it.mask?.pointCount ?: 0 }

    val isValid: Boolean
        get() = items.size <= MAX_LAYERS && totalPoints <= MAX_TOTAL_POINTS && items.all { it.isValid } &&
            items.map { it.id }.toSet().size == items.size &&
            nextId >= 1 && items.all { it.number < nextId }

    init {
        require(isValid) { "Invalid layers" }
    }

    /** The layers that change the picture, lowest first. */
    val shown: List<Layer> get() = items.filter { it.isShown }

    /** Every file of the app's own picture store that the layers use. */
    val assetIds: Set<String>
        get() = items.mapNotNull { (it.source as? LayerSource.Image)?.assetId }.toSet()

    fun find(id: String): Layer? = items.firstOrNull { it.id == id }

    val canAddLayer: Boolean get() = items.size < MAX_LAYERS && nextId <= MAX_ID

    /** Whether [op] fits on the mask of [id] (a layer without a mask gets a plain one first). */
    fun canAddMaskOp(id: String, op: MaskOp): Boolean {
        val layer = find(id) ?: return false
        val mask = layer.mask ?: LayerMask()
        val points = when (op) {
            is MaskOp.Stroke -> op.points.size
            is MaskOp.Region -> op.polygon.size
            else -> 1
        }
        return mask.canAdd(op) && totalPoints + points <= MAX_TOTAL_POINTS
    }

    /** A new layer on top. Returns this unchanged when the limit is reached. */
    fun added(source: LayerSource, transform: LayerTransform): Layers =
        if (!canAddLayer) this else Layers(items + Layer("L$nextId", source, transform), nextId + 1)

    /** A copy right above [id], with the same mask, opacity and blend. */
    fun duplicated(id: String): Layers {
        val index = items.indexOfFirst { it.id == id }
        if (index < 0 || !canAddLayer) return this
        val original = items[index]
        val copy = original.copy(id = "L$nextId")
        val next = items.toMutableList().also { it.add(index + 1, copy) }
        return if (next.sumOf { it.mask?.pointCount ?: 0 } > MAX_TOTAL_POINTS) this else Layers(next, nextId + 1)
    }

    fun removed(id: String): Layers =
        if (items.none { it.id == id }) this else copy(items = items.filter { it.id != id })

    /** Moves a layer [offset] places towards the top (positive) or the bottom (negative); stops at the ends. */
    fun moved(id: String, offset: Int): Layers {
        val index = items.indexOfFirst { it.id == id }
        if (index < 0 || offset == 0) return this
        val target = (index + offset).coerceIn(0, items.lastIndex)
        if (target == index) return this
        val next = items.toMutableList()
        next.add(target, next.removeAt(index))
        return copy(items = next)
    }

    /** Replaces one layer with the result of [change]; the new layer must be valid and within the limits. */
    fun changed(id: String, change: (Layer) -> Layer): Layers {
        val index = items.indexOfFirst { it.id == id }
        if (index < 0) return this
        val updated = change(items[index])
        if (updated == items[index] || !updated.isValid) return this
        val next = items.toMutableList().also { it[index] = updated }
        return if (next.sumOf { it.mask?.pointCount ?: 0 } > MAX_TOTAL_POINTS) this else copy(items = next)
    }

    companion object {
        const val MAX_LAYERS = 8
        const val MAX_ID = 999_999
        const val MAX_TOTAL_POINTS = 6000
        val None = Layers()

        /** Null when what was read breaks a limit or a rule, so damaged saves are refused instead of crashing. */
        fun fromParts(items: List<Layer>, nextId: Int): Layers? =
            if (items.size <= MAX_LAYERS &&
                items.sumOf { it.mask?.pointCount ?: 0 } <= MAX_TOTAL_POINTS &&
                items.all { it.isValid } &&
                items.map { it.id }.toSet().size == items.size &&
                nextId >= 1 && items.all { it.number < nextId }
            ) {
                Layers(items, nextId)
            } else {
                null
            }
    }
}
