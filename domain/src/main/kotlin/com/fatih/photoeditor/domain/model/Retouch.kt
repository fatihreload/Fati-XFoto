package com.fatih.photoeditor.domain.model

import kotlin.math.roundToInt

/**
 * The retouching tools. [id] is what is saved, so it must never change once released.
 *
 * @property usesSource the tool copies pixels from somewhere else; its operation carries an offset
 */
enum class RetouchTool(val id: String, val usesSource: Boolean) {
    SMOOTH("smooth", false),
    ACNE("acne", false),
    BLEMISH("blemish", true),
    WRINKLE("wrinkle", false),
    TEETH("teeth", false),
    EYES("eyes", false),
    FACE("face", false),
    CLONE("clone", true),
    HEAL("heal", true),
    ERASER("eraser", true),
    DODGE("dodge", false),
    BURN("burn", false),
    LIP_TINT("lip_tint", false),
    BLUSH("blush", false),
    SKIN_TONE("skin_tone", false),
    HAIR("hair", false),
    BRIGHTEN("brighten", false),
    HIDE_FACE("hide_face", false),
    PUSH("push", false),
    TWIRL_CCW("twirl_ccw", false),
    TWIRL_CW("twirl_cw", false),
    SHRINK("shrink", false),
    GROW("grow", false),
    /** Takes reshaping back under the brush; it is never saved as a step of its own. */
    RESTORE("restore", false),
    ;

    /** Whether this tool moves pixels around (the "Bentuk ulang" tools). */
    val isReshape: Boolean
        get() = this == PUSH || this == TWIRL_CCW || this == TWIRL_CW || this == SHRINK || this == GROW

    companion object {
        fun fromId(id: String): RetouchTool? = entries.firstOrNull { it.id == id }
    }
}

/** A position on the upright photo, as a fraction of its width and height (0..1). */
data class RetouchPoint(val x: Float, val y: Float) {
    val isValid: Boolean get() = x.isFinite() && y.isFinite() && x in 0f..1f && y in 0f..1f
}

/**
 * A face found by the device, as an ellipse on the upright photo.
 *
 * @property cx centre, as a fraction of the width
 * @property cy centre, as a fraction of the height
 * @property rx half width, as a fraction of the width
 * @property ry half height, as a fraction of the height
 */
data class FaceRegion(val cx: Float, val cy: Float, val rx: Float, val ry: Float) {
    val isValid: Boolean
        get() = cx.isFinite() && cy.isFinite() && rx.isFinite() && ry.isFinite() &&
            cx in 0f..1f && cy in 0f..1f && rx in MIN_HALF..MAX_HALF && ry in MIN_HALF..MAX_HALF

    companion object {
        const val MIN_HALF = 0.01f
        const val MAX_HALF = 1f
    }
}

/**
 * One retouching step: a brush stroke (or a tap, or the faces found), saved as parameters. Positions
 * are fractions of the upright photo and the radius a fraction of its long side, so the same step
 * gives the same result on the small preview and on the full-size export.
 *
 * @property points the centres of the stroke, in order; empty for [RetouchTool.FACE]
 * @property radius brush radius as a fraction of the long side of the photo
 * @property strength 0..100
 * @property offsetX where the pixels come from, relative to the stroke, as a fraction of the width
 * @property offsetY the same for the height; both are 0 for tools that copy nothing
 * @property faces the faces to retouch, only for [RetouchTool.FACE]
 */
data class RetouchOp(
    val tool: RetouchTool,
    val points: List<RetouchPoint>,
    val radius: Float,
    val strength: Int,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val faces: List<FaceRegion> = emptyList(),
) {
    val isValid: Boolean
        get() = radius.isFinite() && radius in MIN_RADIUS..MAX_RADIUS &&
            strength in 0..100 &&
            offsetX.isFinite() && offsetY.isFinite() && offsetX in -1f..1f && offsetY in -1f..1f &&
            if (tool == RetouchTool.FACE) {
                points.isEmpty() && faces.size in 1..MAX_FACES && faces.all { it.isValid } &&
                    offsetX == 0f && offsetY == 0f
            } else {
                faces.isEmpty() && points.size in 1..MAX_POINTS && points.all { it.isValid } &&
                    if (tool.usesSource) (offsetX != 0f || offsetY != 0f) else (offsetX == 0f && offsetY == 0f)
            }

    init {
        require(isValid) { "Invalid retouch operation: $this" }
    }

    companion object {
        const val MIN_RADIUS = 0.002f
        const val MAX_RADIUS = 0.15f
        const val MAX_POINTS = 160
        const val MAX_FACES = 6

        /** Four decimals are plenty (under half a pixel on a 4000 px photo) and keep the saved text short. */
        fun round(value: Float): Float = (value * 10000f).roundToInt() / 10000f

        /** Builds an operation with every number rounded as it will be saved. */
        fun create(
            tool: RetouchTool,
            points: List<RetouchPoint>,
            radius: Float,
            strength: Int,
            offsetX: Float = 0f,
            offsetY: Float = 0f,
            faces: List<FaceRegion> = emptyList(),
        ): RetouchOp = RetouchOp(
            tool,
            points.map { RetouchPoint(round(it.x.coerceIn(0f, 1f)), round(it.y.coerceIn(0f, 1f))) },
            round(radius.coerceIn(MIN_RADIUS, MAX_RADIUS)),
            strength.coerceIn(0, 100),
            round(offsetX),
            round(offsetY),
            faces.map { FaceRegion(round(it.cx), round(it.cy), round(it.rx), round(it.ry)) },
        )
    }
}

/**
 * Every retouching step of a photo, oldest first. They are applied one after the other to the
 * upright photo, before turning, cropping and every other edit, so a later step sees the earlier ones.
 */
data class Retouch(val ops: List<RetouchOp> = emptyList()) {
    val isNone: Boolean get() = ops.isEmpty()

    val totalPoints: Int get() = ops.sumOf { it.points.size }

    val isValid: Boolean get() = ops.size <= MAX_OPS && totalPoints <= MAX_TOTAL_POINTS

    init {
        require(isValid) { "Too much retouching" }
    }

    /** Whether [op] still fits; the limits keep rendering and the saved edit small. */
    fun canAdd(op: RetouchOp): Boolean =
        ops.size < MAX_OPS && totalPoints + op.points.size <= MAX_TOTAL_POINTS

    fun plus(op: RetouchOp): Retouch = if (canAdd(op)) Retouch(ops + op) else this

    /**
     * Takes away every reshaping step ([RetouchTool.isReshape]) that the restoring brush touches: a
     * step is touched when one of its points is within the two brushes' reach of one of [points].
     * [radius] is a fraction of the longer side of a photo [width] by [height].
     */
    fun withoutReshapeNear(points: List<RetouchPoint>, radius: Float, width: Int, height: Int): Retouch {
        if (points.isEmpty() || width <= 0 || height <= 0) return this
        val long = maxOf(width, height).toFloat()
        val kept = ops.filterNot { op ->
            op.tool.isReshape && op.points.any { a ->
                points.any { b ->
                    val dx = (a.x - b.x) * width / long
                    val dy = (a.y - b.y) * height / long
                    kotlin.math.hypot(dx, dy) <= radius + op.radius * 0.5f
                }
            }
        }
        return if (kept.size == ops.size) this else Retouch(kept)
    }

    companion object {
        const val MAX_OPS = 120
        const val MAX_TOTAL_POINTS = 4000
        val None = Retouch()

        fun fromOps(ops: List<RetouchOp>): Retouch? =
            if (ops.size <= MAX_OPS && ops.sumOf { it.points.size } <= MAX_TOTAL_POINTS) Retouch(ops) else null
    }
}
