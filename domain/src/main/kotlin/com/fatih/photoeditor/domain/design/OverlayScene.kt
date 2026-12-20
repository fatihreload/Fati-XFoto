package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.geometry.Affine
import com.fatih.photoeditor.domain.model.Overlay
import com.fatih.photoeditor.domain.model.OverlayKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Turns an [Overlay] into the draw operations of a picture [width] by [height]: flakes, drops, hearts and so
 * on, all as filled or stroked paths, so the preview and the export play the very same operations (see
 * DesignScene). Everything is placed as a fraction of the picture and sized as a fraction of its long side,
 * and chosen by the overlay's seed alone, so a small preview and the full-size export show the same scene.
 */
object OverlayScene {

    private const val MAX_PARTICLES = 700

    fun build(overlay: Overlay, width: Int, height: Int): List<DrawOp> {
        val kind = overlay.kind ?: return emptyList()
        if (width <= 0 || height <= 0) return emptyList()
        val amount = overlay.amount.coerceIn(Overlay.MIN_AMOUNT, Overlay.MAX_AMOUNT)
        val b = Builder(width.toFloat(), height.toFloat(), amount, Random(overlay.seed * 31 + kind.ordinal))
        when (kind) {
            OverlayKind.SNOW -> b.snow(heavy = false)
            OverlayKind.BLIZZARD -> b.snow(heavy = true)
            OverlayKind.RAIN -> b.rain(storm = false)
            OverlayKind.STORM -> b.rain(storm = true)
            OverlayKind.FIREFLIES -> b.fireflies()
            OverlayKind.SPARKLE -> b.sparkle()
            OverlayKind.BOKEH -> b.bokeh()
            OverlayKind.HEARTS -> b.hearts()
            OverlayKind.CONFETTI -> b.confetti()
            OverlayKind.PETALS -> b.petals()
            OverlayKind.LEAVES -> b.leaves()
            OverlayKind.BUBBLES -> b.bubbles()
            OverlayKind.DUST -> b.dust()
            OverlayKind.FOG -> b.fog()
            OverlayKind.STARS -> b.stars()
            OverlayKind.METEOR -> b.meteor()
            OverlayKind.LIGHTNING -> b.lightning()
            OverlayKind.RAINBOW -> b.rainbow()
            OverlayKind.RAYS -> b.rays()
            OverlayKind.FLARE -> b.flare()
            OverlayKind.FIREWORKS -> b.fireworks()
            OverlayKind.BALLOONS -> b.balloons()
            OverlayKind.BUTTERFLIES -> b.butterflies()
            OverlayKind.FEATHERS -> b.feathers()
            OverlayKind.CLOUDS -> b.clouds()
            OverlayKind.CRYSTALS -> b.crystals()
            OverlayKind.NOTES -> b.notes()
            OverlayKind.LANTERNS -> b.lanterns()
            OverlayKind.CRESCENTS -> b.crescents()
            OverlayKind.KETUPAT -> b.ketupat()
            OverlayKind.MOSQUE -> b.mosque()
            OverlayKind.FANOUS -> b.fanous()
            OverlayKind.EID_GARLAND -> b.eidGarland()
            OverlayKind.HEART_FRAME -> b.heartFrame()
            OverlayKind.LOVE_SPARKLE -> b.loveSparkle()
            OverlayKind.HEART_RAIN -> b.heartRain()
            OverlayKind.HEART_BALLOONS -> b.heartBalloons()
            OverlayKind.HEART_BOKEH -> b.heartBokeh()
            OverlayKind.ROSE_PETALS -> b.rosePetals()
            OverlayKind.ROSES -> b.roses()
            OverlayKind.CUPID -> b.cupid()
            OverlayKind.PINK_GLOW -> b.pinkGlow()
            OverlayKind.POPPER -> b.popper()
            OverlayKind.STREAMERS -> b.streamers()
            OverlayKind.SMILEYS -> b.smileys()
            OverlayKind.SUN -> b.sun()
            OverlayKind.FLOWERS -> b.flowers()
            OverlayKind.CANDY -> b.candy()
            OverlayKind.COINS -> b.coins()
            OverlayKind.PARTY_HATS -> b.partyHats()
            OverlayKind.SMILE_STARS -> b.smileStars()
            OverlayKind.TEARS -> b.tears()
            OverlayKind.WINDOW_RAIN -> b.windowRain()
            OverlayKind.BLUE_MOOD -> b.blueMood()
            OverlayKind.DARK_CLOUDS -> b.darkClouds()
            OverlayKind.WILTED_PETALS -> b.wiltedPetals()
            OverlayKind.BROKEN_HEART -> b.brokenHeart()
            OverlayKind.UMBRELLAS -> b.umbrellas()
            OverlayKind.DIM_BOKEH -> b.dimBokeh()
            OverlayKind.DARK_FOG -> b.darkFog()
            OverlayKind.BEARS -> b.bears()
            OverlayKind.CATS -> b.cats()
            OverlayKind.DUCKS -> b.ducks()
            OverlayKind.LADYBUGS -> b.ladybugs()
            OverlayKind.BEES -> b.bees()
            OverlayKind.FISH -> b.fish()
            OverlayKind.ICE_CREAM -> b.iceCream()
            OverlayKind.PLANETS -> b.planets()
            OverlayKind.DOODLES -> b.doodles()
            OverlayKind.MOUNTAINS -> b.mountains()
            OverlayKind.SUNSET -> b.sunset()
            OverlayKind.FULL_MOON -> b.fullMoon()
            OverlayKind.BEACH -> b.beach()
            OverlayKind.PALMS -> b.palms()
            OverlayKind.PINE_FOREST -> b.pineForest()
            OverlayKind.RICE_FIELD -> b.riceField()
            OverlayKind.CITY_NIGHT -> b.cityNight()
            OverlayKind.AURORA -> b.aurora()
            OverlayKind.FLOWER_FIELD -> b.flowerField()
        }
        return b.ops
    }

    // ---- Shapes, drawn in a unit box around the origin ------------------------------------------

    private val CIRCLE: PathData = PathBuilder().oval(0f, 0f, 1f, 1f).build()
    private val SQUARE: PathData = PathBuilder().rect(0f, 0f, 1f, 1f).build()
    private val CONFETTI_PIECE: PathData = PathBuilder().rect(-1f, -0.5f, 1f, 0.5f).build()

    private val STAR4: PathData = run {
        val xy = FloatArray(16)
        for (i in 0 until 8) {
            val radius = if (i % 2 == 0) 1f else 0.26f
            val angle = -PI / 2 + i * PI / 4
            xy[i * 2] = (radius * cos(angle)).toFloat()
            xy[i * 2 + 1] = (radius * sin(angle)).toFloat()
        }
        PathBuilder().polygon(*xy).build()
    }

    private val HEART: PathData = PathBuilder()
        .moveTo(0f, 0.9f)
        .cubicTo(-0.9f, 0.3f, -1.1f, -0.2f, -1.0f, -0.45f)
        .cubicTo(-0.9f, -0.9f, -0.3f, -1.0f, 0f, -0.5f)
        .cubicTo(0.3f, -1.0f, 0.9f, -0.9f, 1.0f, -0.45f)
        .cubicTo(1.1f, -0.2f, 0.9f, 0.3f, 0f, 0.9f)
        .close()
        .build()

    private val PETAL: PathData = PathBuilder()
        .moveTo(0f, 1f)
        .cubicTo(-0.9f, 0.4f, -0.8f, -0.6f, -0.2f, -1f)
        .lineTo(0f, -0.7f)
        .lineTo(0.2f, -1f)
        .cubicTo(0.8f, -0.6f, 0.9f, 0.4f, 0f, 1f)
        .close()
        .build()

    private val LEAF: PathData = PathBuilder()
        .moveTo(0f, -1f)
        .cubicTo(0.9f, -0.4f, 0.9f, 0.5f, 0f, 1f)
        .cubicTo(-0.9f, 0.5f, -0.9f, -0.4f, 0f, -1f)
        .close()
        .build()

    /** Three lines crossing in the middle: the arms of a snow crystal. */
    private val CRYSTAL: PathData = run {
        val b = PathBuilder()
        for (i in 0 until 3) {
            val angle = i * PI / 3
            val x = cos(angle).toFloat()
            val y = sin(angle).toFloat()
            b.moveTo(-x, -y).lineTo(x, y)
        }
        b.build()
    }

    private val STAR5: PathData = run {
        val xy = FloatArray(20)
        for (i in 0 until 10) {
            val radius = if (i % 2 == 0) 1f else 0.42f
            val angle = -PI / 2 + i * PI / 5
            xy[i * 2] = (radius * cos(angle)).toFloat()
            xy[i * 2 + 1] = (radius * sin(angle)).toFloat()
        }
        PathBuilder().polygon(*xy).build()
    }

    /** A snow crystal: six arms, each with two small side branches. */
    private val CRYSTAL_FANCY: PathData = run {
        val b = PathBuilder()
        for (i in 0 until 6) {
            val a = i * PI / 3
            b.moveTo(0f, 0f).lineTo(cos(a).toFloat(), sin(a).toFloat())
            for ((t, len) in listOf(0.55 to 0.3, 0.8 to 0.18)) {
                val px = (cos(a) * t).toFloat()
                val py = (sin(a) * t).toFloat()
                for (side in intArrayOf(-1, 1)) {
                    val branch = a + side * PI / 3.6
                    b.moveTo(px, py).lineTo(px + (cos(branch) * len).toFloat(), py + (sin(branch) * len).toFloat())
                }
            }
        }
        b.build()
    }

    /** The upper half of a circle, as a line to stroke. */
    private val HALF_RING: PathData = PathBuilder()
        .moveTo(-1f, 0f)
        .cubicTo(-1f, -0.5523f, -0.5523f, -1f, 0f, -1f)
        .cubicTo(0.5523f, -1f, 1f, -0.5523f, 1f, 0f)
        .build()

    private val LINE: PathData = PathBuilder().moveTo(0f, 0f).lineTo(1f, 0f).build()
    private val HANG_LINE: PathData = PathBuilder().moveTo(0f, 0f).lineTo(0f, -1f).build()
    private val STRING: PathData = PathBuilder().moveTo(0f, 0f).quadTo(0.5f, 0.35f, 0f, 0.7f).quadTo(-0.5f, 1.05f, 0f, 1.4f).build()
    private val KNOT: PathData = PathBuilder().polygon(0f, -1f, 1f, 1f, -1f, 1f).build()

    private val WINGS: PathData = PathBuilder()
        .oval(-0.55f, -0.3f, 0.55f, 0.45f)
        .oval(0.55f, -0.3f, 0.55f, 0.45f)
        .oval(-0.45f, 0.4f, 0.38f, 0.32f)
        .oval(0.45f, 0.4f, 0.38f, 0.32f)
        .build()
    private val BODY: PathData = PathBuilder().oval(0f, 0.05f, 0.07f, 0.6f).build()

    private val NOTE: PathData = PathBuilder()
        .oval(-0.2f, 0.75f, 0.36f, 0.25f)
        .rect(0.1f, -0.9f, 0.2f, 0.75f)
        .moveTo(0.2f, -0.9f)
        .cubicTo(0.6f, -0.7f, 0.75f, -0.4f, 0.5f, -0.1f)
        .cubicTo(0.65f, -0.45f, 0.45f, -0.65f, 0.2f, -0.6f)
        .close()
        .build()

    private val LANTERN_BODY: PathData = PathBuilder().roundRect(-0.75f, -1f, 0.75f, 1f, 0.5f).build()
    private val LANTERN_CAP: PathData = PathBuilder().rect(-0.45f, -1.18f, 0.45f, -0.98f).rect(-0.45f, 0.98f, 0.45f, 1.18f).build()
    private val TASSEL: PathData = PathBuilder().rect(-0.05f, 1.18f, 0.05f, 2.0f).build()

    /** A crescent that opens to the right: the part of a circle outside a smaller circle pushed to the right. */
    private val CRESCENT: PathData = run {
        val outer = 1.0
        val inner = 0.8
        val d = 0.35
        val x = (d * d + outer * outer - inner * inner) / (2 * d)
        val y = kotlin.math.sqrt(outer * outer - x * x)
        val a0 = kotlin.math.atan2(-y, x)
        val b = PathBuilder().moveTo(x.toFloat(), (-y).toFloat())
        val steps = 28
        // Round the outside, the long way past the left edge, down to the lower tip.
        for (i in 1..steps) {
            val a = a0 - (2 * PI - 2 * kotlin.math.abs(a0)) * i / steps
            b.lineTo((outer * cos(a)).toFloat(), (outer * sin(a)).toFloat())
        }
        // Back along the inside edge to the upper tip.
        val c0 = kotlin.math.atan2(y, x - d)
        for (i in 1..steps) {
            val a = c0 + (2 * PI - 2 * c0) * i / steps
            b.lineTo((d + inner * cos(a)).toFloat(), (inner * sin(a)).toFloat())
        }
        b.close().build()
    }

    /** A ketupat: a diamond, the weave across it, and a tassel under it. */
    private val KETUPAT_BODY: PathData = PathBuilder().polygon(0f, -1f, 0.8f, 0f, 0f, 1f, -0.8f, 0f).build()
    private val KETUPAT_WEAVE: PathData = run {
        val b = PathBuilder()
        for (t in floatArrayOf(0.25f, 0.5f, 0.75f)) {
            // Parallel to the upper left edge, then to the upper right edge.
            b.moveTo(0.8f * t, -1f + t).lineTo(-0.8f + 0.8f * t, t)
            b.moveTo(-0.8f * t, -1f + t).lineTo(0.8f - 0.8f * t, t)
        }
        b.build()
    }
    private val KETUPAT_TASSEL: PathData = PathBuilder()
        .polygon(-0.16f, 1f, 0.16f, 1f, 0.1f, 1.8f, -0.1f, 1.8f)
        .build()

    /** An Arabic lantern: a six sided body, a dome with a spike, a base and a tassel. */
    private val FANOUS_BODY: PathData = PathBuilder()
        .polygon(-0.5f, -0.7f, 0.5f, -0.7f, 0.72f, 0f, 0.5f, 0.75f, -0.5f, 0.75f, -0.72f, 0f)
        .build()
    private val FANOUS_TOP: PathData = PathBuilder()
        .moveTo(-0.55f, -0.7f)
        .cubicTo(-0.55f, -1.0f, -0.3f, -1.1f, 0f, -1.1f)
        .cubicTo(0.3f, -1.1f, 0.55f, -1.0f, 0.55f, -0.7f)
        .close()
        .rect(-0.04f, -1.4f, 0.04f, -1.1f)
        .rect(-0.5f, 0.75f, 0.5f, 0.92f)
        .rect(-0.05f, 0.92f, 0.05f, 1.5f)
        .build()

    /** The curl in the middle of a rose: a spiral of two and a half turns. */
    private val ROSE_SPIRAL: PathData = run {
        val b = PathBuilder().moveTo(0f, 0f)
        val steps = 48
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val a = t * 2.5 * 2 * PI
            b.lineTo((0.5f * t * cos(a)).toFloat(), (0.5f * t * sin(a)).toFloat())
        }
        b.build()
    }

    /** A ribbon that waves three times along its length. */
    private val WAVE: PathData = run {
        val b = PathBuilder().moveTo(0f, 0f)
        val steps = 40
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            b.lineTo(t, (0.13 * sin(t * 3 * 2 * PI)).toFloat())
        }
        b.build()
    }

    /** The face of a smiley in a circle of radius 1: two eyes, and a mouth to stroke. */
    private val SMILE_EYES: PathData = PathBuilder().oval(-0.36f, -0.22f, 0.11f, 0.16f).oval(0.36f, -0.22f, 0.11f, 0.16f).build()
    private val SMILE_MOUTH: PathData = PathBuilder().moveTo(-0.5f, 0.2f).quadTo(0f, 0.85f, 0.5f, 0.2f).build()

    /** Twelve points of sunlight around a disc of radius 0.62. */
    private val SUN_RAYS: PathData = run {
        val b = PathBuilder()
        for (i in 0 until 12) {
            val a = i * PI / 6
            b.polygon(
                (cos(a - 0.13) * 0.7).toFloat(), (sin(a - 0.13) * 0.7).toFloat(),
                cos(a).toFloat(), sin(a).toFloat(),
                (cos(a + 0.13) * 0.7).toFloat(), (sin(a + 0.13) * 0.7).toFloat(),
            )
        }
        b.build()
    }

    /** Six round petals around the middle. */
    private val FLOWER_PETALS: PathData = run {
        val b = PathBuilder()
        for (i in 0 until 6) {
            val a = i * PI / 3
            b.oval((cos(a) * 0.55).toFloat(), (sin(a) * 0.55).toFloat(), 0.34f, 0.34f)
        }
        b.build()
    }

    private val CANDY_STICK: PathData = PathBuilder().rect(-0.06f, 0.6f, 0.06f, 2.0f).build()
    private val CANDY_WRAP: PathData = PathBuilder()
        .polygon(-0.6f, 0f, -1.3f, -0.5f, -1.3f, 0.5f)
        .polygon(0.6f, 0f, 1.3f, -0.5f, 1.3f, 0.5f)
        .build()

    private val HAT_CONE: PathData = PathBuilder().polygon(0f, -1f, 0.62f, 0.8f, -0.62f, 0.8f).build()
    private val HAT_BAND: PathData = PathBuilder().rect(-0.64f, 0.72f, 0.64f, 0.92f).build()
    private val HAT_STRIPES: PathData = PathBuilder()
        .moveTo(-0.2f, -0.35f).lineTo(0.3f, 0.2f)
        .moveTo(0.2f, -0.35f).lineTo(-0.3f, 0.2f)
        .moveTo(-0.4f, 0.1f).lineTo(0.05f, 0.62f)
        .moveTo(0.4f, 0.1f).lineTo(-0.05f, 0.62f)
        .build()

    /** A drop of water with its point up. */
    private val DROP: PathData = PathBuilder()
        .moveTo(0f, -1f)
        .cubicTo(0.2f, -0.5f, 0.7f, 0f, 0.7f, 0.35f)
        .cubicTo(0.7f, 0.8f, 0.35f, 1f, 0f, 1f)
        .cubicTo(-0.35f, 1f, -0.7f, 0.8f, -0.7f, 0.35f)
        .cubicTo(-0.7f, 0f, -0.2f, -0.5f, 0f, -1f)
        .close()
        .build()

    /** A jagged crack down the middle of a heart. */
    private val CRACK: PathData = PathBuilder()
        .moveTo(0.05f, -0.55f).lineTo(-0.12f, -0.3f).lineTo(0.1f, -0.1f)
        .lineTo(-0.1f, 0.15f).lineTo(0.08f, 0.4f).lineTo(0f, 0.9f)
        .build()

    private val UMBRELLA_TOP: PathData = PathBuilder()
        .moveTo(-1f, 0f)
        .cubicTo(-1f, -0.55f, -0.55f, -1f, 0f, -1f)
        .cubicTo(0.55f, -1f, 1f, -0.55f, 1f, 0f)
        .quadTo(0.83f, 0.2f, 0.66f, 0f)
        .quadTo(0.5f, 0.2f, 0.33f, 0f)
        .quadTo(0.17f, 0.2f, 0f, 0f)
        .quadTo(-0.17f, 0.2f, -0.33f, 0f)
        .quadTo(-0.5f, 0.2f, -0.66f, 0f)
        .quadTo(-0.83f, 0.2f, -1f, 0f)
        .close()
        .build()
    private val UMBRELLA_RIBS: PathData = PathBuilder()
        .moveTo(0f, -1f).lineTo(-0.66f, 0f)
        .moveTo(0f, -1f).lineTo(-0.33f, 0f)
        .moveTo(0f, -1f).lineTo(0f, 0f)
        .moveTo(0f, -1f).lineTo(0.33f, 0f)
        .moveTo(0f, -1f).lineTo(0.66f, 0f)
        .build()
    private val UMBRELLA_HANDLE: PathData = PathBuilder()
        .moveTo(0f, 0f).lineTo(0f, 1f).cubicTo(0f, 1.4f, -0.4f, 1.4f, -0.4f, 1.1f)
        .build()

    // ---- Parts of the little animals and treats, in a unit box around the origin --------------------

    private val CAT_EARS: PathData = PathBuilder()
        .polygon(-0.9f, -0.15f, -0.6f, -1.05f, -0.1f, -0.75f)
        .polygon(0.9f, -0.15f, 0.6f, -1.05f, 0.1f, -0.75f)
        .build()
    private val CAT_EARS_INNER: PathData = PathBuilder()
        .polygon(-0.78f, -0.28f, -0.6f, -0.82f, -0.3f, -0.66f)
        .polygon(0.78f, -0.28f, 0.6f, -0.82f, 0.3f, -0.66f)
        .build()
    private val CAT_MOUTH: PathData = PathBuilder()
        .moveTo(0f, 0.2f).quadTo(-0.15f, 0.42f, -0.3f, 0.26f)
        .moveTo(0f, 0.2f).quadTo(0.15f, 0.42f, 0.3f, 0.26f)
        .build()
    private val CAT_WHISKERS: PathData = PathBuilder()
        .moveTo(-0.55f, 0.15f).lineTo(-1.15f, 0.02f)
        .moveTo(-0.55f, 0.25f).lineTo(-1.15f, 0.3f)
        .moveTo(0.55f, 0.15f).lineTo(1.15f, 0.02f)
        .moveTo(0.55f, 0.25f).lineTo(1.15f, 0.3f)
        .build()

    private val LB_HEAD: PathData = PathBuilder().oval(0f, -0.82f, 0.42f, 0.36f).build()
    private val LB_BODY: PathData = PathBuilder().oval(0f, 0.1f, 0.8f, 0.9f).build()
    private val LB_LINE: PathData = PathBuilder().moveTo(0f, -0.75f).lineTo(0f, 1f).build()
    private val LB_SPOTS: PathData = PathBuilder()
        .oval(-0.42f, -0.12f, 0.17f, 0.17f).oval(0.42f, -0.12f, 0.17f, 0.17f)
        .oval(-0.45f, 0.45f, 0.15f, 0.15f).oval(0.45f, 0.45f, 0.15f, 0.15f)
        .oval(0f, 0.25f, 0.13f, 0.13f)
        .build()
    private val LB_ANTENNAE: PathData = PathBuilder()
        .moveTo(-0.15f, -1.1f).lineTo(-0.38f, -1.5f)
        .moveTo(0.15f, -1.1f).lineTo(0.38f, -1.5f)
        .build()

    private val BEE_BODY: PathData = PathBuilder().oval(0f, 0f, 0.75f, 0.5f).build()
    private val BEE_STRIPES: PathData = PathBuilder().rect(-0.3f, -0.5f, -0.12f, 0.5f).rect(0.1f, -0.5f, 0.28f, 0.5f).build()
    private val BEE_WINGS: PathData = PathBuilder().oval(-0.2f, -0.6f, 0.3f, 0.42f).oval(0.2f, -0.64f, 0.3f, 0.42f).build()
    private val BEE_STINGER: PathData = PathBuilder().polygon(-0.74f, -0.08f, -1.05f, 0f, -0.74f, 0.08f).build()
    private val BEE_ANTENNAE: PathData = PathBuilder()
        .moveTo(0.62f, -0.35f).lineTo(0.8f, -0.7f)
        .moveTo(0.5f, -0.4f).lineTo(0.55f, -0.78f)
        .build()

    private val FISH_BODY: PathData = PathBuilder().oval(0f, 0f, 0.8f, 0.5f).build()
    private val FISH_TAIL: PathData = PathBuilder().polygon(-0.7f, 0f, -1.3f, -0.5f, -1.3f, 0.5f).build()
    private val FISH_FIN: PathData = PathBuilder().polygon(-0.1f, -0.45f, 0.2f, -0.85f, 0.4f, -0.42f).build()
    private val FISH_EYE: PathData = PathBuilder().oval(0.5f, -0.1f, 0.12f, 0.12f).build()
    private val FISH_PUPIL: PathData = PathBuilder().oval(0.53f, -0.1f, 0.06f, 0.06f).build()
    private val FISH_SMILE: PathData = PathBuilder().moveTo(0.55f, 0.15f).quadTo(0.7f, 0.28f, 0.78f, 0.12f).build()
    private val FISH_STRIPE: PathData = PathBuilder().moveTo(0.1f, -0.45f).quadTo(0.28f, 0f, 0.1f, 0.45f).build()

    private val ICE_CONE: PathData = PathBuilder().polygon(-0.55f, 0f, 0.55f, 0f, 0f, 1.7f).build()
    private val ICE_WAFFLE: PathData = PathBuilder()
        .moveTo(-0.4f, 0.2f).lineTo(0.2f, 0.9f).moveTo(0.4f, 0.2f).lineTo(-0.2f, 0.9f)
        .moveTo(-0.15f, 0.05f).lineTo(0.3f, 0.55f).moveTo(0.15f, 0.05f).lineTo(-0.3f, 0.55f)
        .build()
    private val ICE_SCOOP_LOW: PathData = PathBuilder()
        .oval(0f, -0.1f, 0.62f, 0.52f).oval(-0.4f, 0.14f, 0.2f, 0.22f).oval(0.1f, 0.2f, 0.18f, 0.2f).oval(0.42f, 0.12f, 0.17f, 0.2f)
        .build()
    private val ICE_SCOOP_HIGH: PathData = PathBuilder().oval(0f, -0.72f, 0.55f, 0.5f).build()
    private val ICE_CHERRY: PathData = PathBuilder().oval(0f, -1.25f, 0.17f, 0.17f).build()
    private val ICE_STALK: PathData = PathBuilder().moveTo(0f, -1.4f).quadTo(0.12f, -1.7f, 0.4f, -1.76f).build()
    private val ICE_SPRINKLES: PathData = PathBuilder()
        .moveTo(-0.25f, -1.0f).lineTo(-0.2f, -0.9f).moveTo(0.2f, -1.05f).lineTo(0.3f, -1.0f)
        .moveTo(0f, -0.88f).lineTo(0.08f, -0.82f).moveTo(-0.38f, -0.7f).lineTo(-0.3f, -0.66f)
        .moveTo(0.35f, -0.72f).lineTo(0.28f, -0.62f)
        .build()

    private val ZIGZAG: PathData = PathBuilder()
        .moveTo(0f, 0f).lineTo(0.2f, -0.2f).lineTo(0.4f, 0.2f).lineTo(0.6f, -0.2f).lineTo(0.8f, 0.2f).lineTo(1f, 0f)
        .build()

    // ---- Parts of landscapes ----------------------------------------------------------------------

    /** A bird in flight seen from afar: two arcs joined in the middle. */
    private val BIRD: PathData = PathBuilder().moveTo(-1f, 0.1f).quadTo(-0.5f, -0.6f, 0f, 0f).quadTo(0.5f, -0.6f, 1f, 0.1f).build()

    /** A palm frond to the right of its stem: it rises, then its tip droops. */
    private val FROND: PathData = PathBuilder().moveTo(0f, 0f).quadTo(0.5f, -0.34f, 1f, 0.22f).quadTo(0.5f, -0.07f, 0f, 0f).close().build()

    /** A pine in three tiers on a short trunk. */
    private val PINE: PathData = PathBuilder()
        .polygon(0f, -1f, 0.45f, -0.35f, -0.45f, -0.35f)
        .polygon(0f, -0.7f, 0.6f, 0.05f, -0.6f, 0.05f)
        .polygon(0f, -0.4f, 0.75f, 0.45f, -0.75f, 0.45f)
        .rect(-0.08f, 0.45f, 0.08f, 0.72f)
        .build()

    private val BLADE: PathData = PathBuilder().polygon(-0.5f, 0f, 0.5f, 0f, 0f, -1f).build()

    private val ROMANTIC_REDS = intArrayOf(0xB71C1C, 0xD32F2F, 0xE53935, 0xC2185B, 0xAD1457)
    private val ROMANTIC_PINKS = intArrayOf(0xFF4D79, 0xFF8FAF, 0xFFB3C7, 0xE5254F, 0xFFFFFF, 0xFFD6E0)

    private fun rgb(value: Int): Int = (0xFF shl 24) or value

    private class Builder(val w: Float, val h: Float, val amount: Int, val rnd: Random) {
        val ops = ArrayList<DrawOp>()
        val long = max(w, h)

        fun between(from: Float, to: Float): Float = from + (to - from) * rnd.nextFloat()
        fun x(): Float = rnd.nextFloat() * w
        fun y(): Float = rnd.nextFloat() * h
        fun pick(colors: IntArray): Int = colors[rnd.nextInt(colors.size)]

        /** How many particles: [base] at the middle of the slider, twice as many at the top. */
        fun count(base: Int): Int = (base * amount / 50f).roundToInt().coerceIn(1, MAX_PARTICLES)

        fun place(cx: Float, cy: Float, sx: Float, sy: Float, angle: Float): Affine {
            val c = cos(angle)
            val s = sin(angle)
            return Affine(c * sx, -s * sy, cx, s * sx, c * sy, cy)
        }

        fun add(
            path: PathData,
            cx: Float,
            cy: Float,
            sx: Float,
            sy: Float,
            angle: Float,
            fill: Int?,
            opacity: Float,
            stroke: Int? = null,
            strokeWidth: Float = 0f,
        ) {
            ops += PathOp(
                transform = place(cx, cy, sx, sy, angle),
                opacity = opacity.coerceIn(0f, 1f),
                path = path,
                fill = fill,
                stroke = stroke,
                strokeWidth = strokeWidth,
            )
        }

        /** A round dot with a soft rim: a few circles on top of each other, fainter the wider they are. */
        fun softDot(cx: Float, cy: Float, r: Float, color: Int, opacity: Float, layers: Int = 3) {
            for (i in 0 until layers) {
                val grow = 1f + (layers - 1 - i) * 0.9f
                val strength = 0.2f + 0.8f * i / (layers - 1).coerceAtLeast(1)
                add(CIRCLE, cx, cy, r * grow, r * grow, 0f, color, opacity * strength)
            }
        }

        fun tint(color: Int, opacity: Float) {
            add(SQUARE, 0f, 0f, w, h, 0f, color, opacity)
        }

        /** A straight line from ([x], [y]) at [angle] for [length], as a stroked path. */
        fun line(x: Float, y: Float, angle: Float, length: Float, width: Float, color: Int, opacity: Float) {
            if (length <= 0f) return
            add(LINE, x, y, length, length, angle, null, opacity, stroke = color, strokeWidth = width / length)
        }

        fun drawKetupat(cx: Float, cy: Float, r: Float, color: Int, tilt: Float) {
            add(KETUPAT_TASSEL, cx, cy, r, r, tilt, rgb(0xFFD54F), 0.92f)
            add(KETUPAT_BODY, cx, cy, r, r, tilt, color, 0.96f)
            add(KETUPAT_WEAVE, cx, cy, r, r, tilt, null, 0.8f, stroke = rgb(0x1B5E20), strokeWidth = 0.06f)
        }

        fun drawFanous(cx: Float, cy: Float, r: Float, color: Int) {
            softDot(cx, cy, r * 0.85f, rgb(0xFFCA6B), 0.38f, layers = 4)
            add(FANOUS_BODY, cx, cy, r, r, 0f, color, 0.94f, stroke = rgb(0xFFD54F), strokeWidth = 0.06f)
            add(FANOUS_BODY, cx, cy, r * 0.55f, r * 0.62f, 0f, rgb(0xFFE9A0), 0.85f)
            add(FANOUS_TOP, cx, cy, r, r, 0f, rgb(0xFFD54F), 0.95f)
        }

        fun drawCrescent(cx: Float, cy: Float, r: Float, color: Int, opacity: Float, angle: Float) {
            add(CIRCLE, cx, cy, r * 1.5f, r * 1.5f, 0f, color, opacity * 0.14f)
            add(CRESCENT, cx, cy, r, r, angle, color, opacity)
        }

        /** A smiling face in a circle of radius [r] at ([cx], [cy]); the disc is drawn by the caller. */
        fun smileFace(cx: Float, cy: Float, r: Float, tilt: Float) {
            val dark = rgb(0x5D3A00)
            add(SMILE_EYES, cx, cy, r, r, tilt, dark, 0.95f)
            add(SMILE_MOUTH, cx, cy, r, r, tilt, null, 0.95f, stroke = dark, strokeWidth = 0.1f)
        }

        // -- Kinds ---------------------------------------------------------------------------------

        fun snow(heavy: Boolean) {
            val white = rgb(0xFFFFFF)
            val n = count(if (heavy) 300 else 150)
            repeat(n) {
                val depth = rnd.nextFloat() // 0 far, 1 near
                val r = long * between(0.0016f, 0.0035f + 0.006f * depth * depth)
                val opacity = 0.45f + 0.5f * depth
                val cx = x()
                val cy = y()
                when {
                    heavy && rnd.nextFloat() < 0.6f ->
                        // Wind-blown flakes are short streaks.
                        add(CIRCLE, cx, cy, r * 0.8f, r * 3f, -0.9f, white, opacity)
                    !heavy && rnd.nextFloat() < 0.12f && r > long * 0.003f ->
                        add(
                            CRYSTAL, cx, cy, r * 2.2f, r * 2.2f, between(0f, 3f), null, opacity,
                            stroke = white, strokeWidth = 0.22f,
                        )
                    else -> softDot(cx, cy, r, white, opacity)
                }
            }
            if (heavy) tint(rgb(0xE8EEF5), 0.10f * amount / 100f)
        }

        fun rain(storm: Boolean) {
            tint(rgb(0x1F2F40), (if (storm) 0.26f else 0.14f) * amount / 100f)
            val n = count(if (storm) 320 else 150)
            val tilt = if (storm) 0.42f else 0.2f
            repeat(n) {
                val depth = rnd.nextFloat()
                val length = long * between(0.02f, if (storm) 0.07f else 0.05f) * (0.6f + 0.6f * depth)
                val thickness = long * between(0.0006f, 0.0013f) * (0.7f + 0.6f * depth)
                add(
                    CIRCLE, x(), y(), thickness, length / 2f, tilt, rgb(0xDCE8F5),
                    (if (storm) 0.3f else 0.25f) + 0.35f * depth,
                )
            }
        }

        fun fireflies() {
            val colors = intArrayOf(rgb(0xFFF59D), rgb(0xE6FF8A), rgb(0xFFE082))
            repeat(count(34)) {
                val r = long * between(0.0025f, 0.007f)
                softDot(x(), y(), r, pick(colors), between(0.55f, 0.95f), layers = 4)
            }
        }

        fun sparkle() {
            val colors = intArrayOf(rgb(0xFFFFFF), rgb(0xFFF4C2), rgb(0xFFE9A8), rgb(0xE8F0FF))
            repeat(count(46)) {
                val r = long * between(0.004f, 0.016f)
                val cx = x()
                val cy = y()
                val color = pick(colors)
                // A faint halo under the four-pointed star makes it glint.
                add(CIRCLE, cx, cy, r * 1.1f, r * 1.1f, 0f, color, 0.18f)
                add(STAR4, cx, cy, r, r, between(-0.3f, 0.3f), color, between(0.75f, 1f))
            }
            repeat(count(40)) {
                add(CIRCLE, x(), y(), long * 0.0012f, long * 0.0012f, 0f, rgb(0xFFFFFF), between(0.5f, 0.95f))
            }
        }

        fun bokeh() {
            val colors = intArrayOf(rgb(0xFFFFFF), rgb(0xFFE9B0), rgb(0xFFC9DE), rgb(0xBFE3FF))
            repeat(count(26)) {
                val r = long * between(0.014f, 0.06f)
                val color = pick(colors)
                val cx = x()
                val cy = y()
                add(
                    CIRCLE, cx, cy, r, r, 0f, color, between(0.10f, 0.24f),
                    stroke = color, strokeWidth = 0.05f,
                )
            }
        }

        fun hearts() {
            val colors = intArrayOf(rgb(0xFF4D79), rgb(0xFF8FAF), rgb(0xFFB3C7), rgb(0xE5254F), rgb(0xFFFFFF))
            repeat(count(30)) {
                val r = long * between(0.01f, 0.034f)
                add(HEART, x(), y(), r, r, between(-0.5f, 0.5f), pick(colors), between(0.55f, 0.95f))
            }
        }

        fun confetti() {
            val colors = intArrayOf(
                rgb(0xFF5252), rgb(0xFFD740), rgb(0x40C4FF), rgb(0x69F0AE), rgb(0xE040FB), rgb(0xFF9100),
            )
            repeat(count(100)) {
                val r = long * between(0.005f, 0.0125f)
                add(CONFETTI_PIECE, x(), y(), r, r, between(0f, 6.28f), pick(colors), between(0.8f, 1f))
            }
        }

        fun petals() {
            val colors = intArrayOf(rgb(0xFFC1D6), rgb(0xFFDCE8), rgb(0xFFADC9), rgb(0xFFEBF2))
            repeat(count(50)) {
                val r = long * between(0.01f, 0.024f)
                add(PETAL, x(), y(), r * 0.65f, r, between(0f, 6.28f), pick(colors), between(0.7f, 0.95f))
            }
        }

        fun leaves() {
            val colors = intArrayOf(rgb(0xE65100), rgb(0xFF8F00), rgb(0xBF360C), rgb(0xF9A825), rgb(0x8D6E63))
            repeat(count(40)) {
                val r = long * between(0.014f, 0.034f)
                add(LEAF, x(), y(), r * 0.55f, r, between(0f, 6.28f), pick(colors), between(0.75f, 0.97f))
            }
        }

        fun bubbles() {
            val white = rgb(0xFFFFFF)
            repeat(count(34)) {
                val r = long * between(0.01f, 0.05f)
                val cx = x()
                val cy = y()
                add(CIRCLE, cx, cy, r, r, 0f, white, 0.12f, stroke = white, strokeWidth = 0.06f)
                // The glint on the upper left of the bubble.
                add(CIRCLE, cx - r * 0.38f, cy - r * 0.4f, r * 0.2f, r * 0.12f, -0.7f, white, 0.75f)
            }
        }

        fun dust() {
            val colors = intArrayOf(rgb(0xFFE08A), rgb(0xFFF1B8), rgb(0xFFFFFF))
            repeat(count(110)) {
                val r = long * between(0.001f, 0.004f)
                val color = pick(colors)
                if (rnd.nextFloat() < 0.2f) {
                    softDot(x(), y(), r * 1.6f, color, between(0.4f, 0.8f))
                } else {
                    add(CIRCLE, x(), y(), r, r, 0f, color, between(0.35f, 0.9f))
                }
            }
        }

        fun stars() {
            val colors = intArrayOf(rgb(0xFFFFFF), rgb(0xFFF4C2), rgb(0xD8E6FF))
            repeat(count(70)) {
                val r = long * between(0.002f, 0.0075f)
                val cx = x()
                val cy = y()
                val color = pick(colors)
                if (rnd.nextFloat() < 0.2f) {
                    add(STAR4, cx, cy, r * 2.2f, r * 2.2f, 0f, color, between(0.7f, 1f))
                } else {
                    add(STAR5, cx, cy, r, r, between(-0.4f, 0.4f), color, between(0.55f, 1f))
                }
            }
        }

        fun meteor() {
            repeat(count(6)) {
                val head = between(0.15f, 0.9f) * w
                val headY = between(0.05f, 0.6f) * h
                val width = long * between(0.0018f, 0.0035f)
                val length = long * between(0.09f, 0.22f)
                // The star flies down and to the left; its tail trails up and to the right.
                val angle = between(2.2f, 2.7f)
                val steps = 6
                for (k in 0 until steps) {
                    val from = length * k / steps
                    val seg = length / steps
                    val fade = 1f - k.toFloat() / steps
                    val px = head - cos(angle) * from
                    val py = headY - sin(angle) * from
                    line(px, py, angle + PI.toFloat(), seg * 1.05f, width * (0.3f + 0.7f * fade), rgb(0xFFFFFF), 0.9f * fade * fade)
                }
                softDot(head, headY, width * 1.4f, rgb(0xFFFFFF), 0.95f, layers = 3)
            }
        }

        fun lightning() {
            tint(rgb(0x0A1020), 0.18f * amount / 100f)
            tint(rgb(0xFFFFFF), 0.04f)
            repeat(count(2).coerceAtMost(4)) {
                val b = PathBuilder()
                var px = between(0.15f, 0.85f) * w
                var py = 0f
                b.moveTo(px, py)
                val endY = between(0.45f, 0.8f) * h
                val steps = rnd.nextInt(9, 14)
                val branches = ArrayList<FloatArray>()
                for (i in 1..steps) {
                    val nx = px + between(-0.05f, 0.05f) * long
                    val ny = endY * i / steps
                    b.lineTo(nx, ny)
                    if (rnd.nextFloat() < 0.25f && i < steps - 2) {
                        branches += floatArrayOf(nx, ny, nx + between(-0.12f, 0.12f) * long, ny + between(0.04f, 0.12f) * long)
                    }
                    px = nx
                    py = ny
                }
                for (br in branches) b.moveTo(br[0], br[1]).lineTo(br[2], br[3])
                val path = b.build()
                for ((width, opacity, color) in listOf(
                    Triple(long * 0.022f, 0.16f, rgb(0xBFD8FF)),
                    Triple(long * 0.008f, 0.38f, rgb(0xD8E8FF)),
                    Triple(long * 0.0024f, 0.97f, rgb(0xFFFFFF)),
                )) {
                    ops += PathOp(place(0f, 0f, 1f, 1f, 0f), opacity, path, null, color, width)
                }
            }
        }

        fun rainbow() {
            val colors = intArrayOf(
                rgb(0xFF5252), rgb(0xFF9800), rgb(0xFFEB3B), rgb(0x66BB6A), rgb(0x42A5F5), rgb(0x5C6BC0), rgb(0xAB47BC),
            )
            val cy = h * between(0.9f, 1.0f)
            val outer = minOf(w * 0.55f, cy * 0.92f)
            val cx = w * between(0.4f, 0.6f)
            val band = outer * 0.05f
            val opacity = 0.2f + 0.35f * amount / 100f
            for ((i, color) in colors.withIndex()) {
                val radius = outer - i * band
                add(HALF_RING, cx, cy, radius, radius, 0f, null, opacity, stroke = color, strokeWidth = band * 1.05f / radius)
            }
        }

        fun rays() {
            val fromRight = rnd.nextBoolean()
            val ox = if (fromRight) w * between(0.8f, 1f) else w * between(0f, 0.2f)
            val oy = -h * 0.05f
            val reach = long * 1.8f
            val boost = 0.5f + amount / 100f
            repeat(count(7)) {
                var a = between(0.45f, 1.35f)
                if (fromRight) a = PI.toFloat() - a
                val half = between(0.018f, 0.05f)
                val path = PathBuilder().polygon(
                    ox, oy,
                    ox + reach * cos(a - half), oy + reach * sin(a - half),
                    ox + reach * cos(a + half), oy + reach * sin(a + half),
                ).build()
                ops += PathOp(place(0f, 0f, 1f, 1f, 0f), (between(0.05f, 0.14f) * boost).coerceAtMost(1f), path, rgb(0xFFF3C4))
            }
            softDot(ox, oy + long * 0.02f, long * 0.07f, rgb(0xFFE9A0), 0.55f, layers = 4)
        }

        fun flare() {
            val f = 0.4f + 0.6f * amount / 100f
            val px = w * between(0.6f, 0.9f)
            val py = h * between(0.08f, 0.3f)
            val vx = w / 2f - px
            val vy = h / 2f - py
            // A long stretched glint at the source, then glow, rings and discs along the line to the middle.
            add(CIRCLE, px, py, long * 0.5f, long * 0.004f, 0f, rgb(0xFFFFFF), 0.4f * f)
            softDot(px, py, long * 0.06f, rgb(0xFFF1B8), 0.75f * f, layers = 5)
            val colors = intArrayOf(rgb(0x7CFFB2), rgb(0x7CC4FF), rgb(0xFF9CD2), rgb(0xFFC27C))
            for (t in floatArrayOf(0.3f, 0.55f, 0.8f, 1.1f, 1.5f)) {
                val r = long * between(0.012f, 0.05f)
                val color = pick(colors)
                if (rnd.nextBoolean()) {
                    add(CIRCLE, px + vx * t, py + vy * t, r, r, 0f, null, 0.5f * f, stroke = color, strokeWidth = 0.14f)
                } else {
                    add(CIRCLE, px + vx * t, py + vy * t, r, r, 0f, color, 0.2f * f)
                }
            }
        }

        fun fireworks() {
            val colors = intArrayOf(rgb(0xFF5252), rgb(0xFFD740), rgb(0x40C4FF), rgb(0x69F0AE), rgb(0xE040FB), rgb(0xFFFFFF))
            repeat(count(4)) {
                val cx = between(0.15f, 0.85f) * w
                val cy = between(0.12f, 0.6f) * h
                val radius = long * between(0.08f, 0.18f)
                val color = pick(colors)
                val width = long * 0.0028f
                val spokes = 28
                for (i in 0 until spokes) {
                    val a = (2 * PI * i / spokes).toFloat() + between(-0.05f, 0.05f)
                    val inner = radius * between(0.25f, 0.45f)
                    val outer = radius * between(0.8f, 1f)
                    line(cx + cos(a) * inner, cy + sin(a) * inner, a, outer - inner, width, color, 0.9f)
                    add(CIRCLE, cx + cos(a) * outer, cy + sin(a) * outer, width * 1.1f, width * 1.1f, 0f, color, 1f)
                }
                softDot(cx, cy, radius * 0.12f, rgb(0xFFFFFF), 0.6f, layers = 3)
            }
        }

        fun balloons() {
            val colors = intArrayOf(rgb(0xFF5252), rgb(0xFFD740), rgb(0x40C4FF), rgb(0x69F0AE), rgb(0xE040FB), rgb(0xFF9100))
            repeat(count(14)) {
                val r = long * between(0.02f, 0.05f)
                val cx = x()
                val cy = y()
                val color = pick(colors)
                val tilt = between(-0.2f, 0.2f)
                // The string hangs below the knot; the body goes on top of it.
                add(STRING, cx, cy + r * 1.05f, r * 1.1f, r * 1.1f, tilt, null, 0.7f, stroke = rgb(0xFFFFFF), strokeWidth = long * 0.0014f / (r * 1.1f))
                add(KNOT, cx, cy + r * 1.05f, r * 0.1f, r * 0.1f, 0f, color, 0.95f)
                add(CIRCLE, cx, cy, r * 0.8f, r, tilt, color, 0.92f)
                add(CIRCLE, cx - r * 0.3f, cy - r * 0.4f, r * 0.14f, r * 0.24f, 0.5f, rgb(0xFFFFFF), 0.5f)
            }
        }

        fun butterflies() {
            val colors = intArrayOf(rgb(0xFF8A65), rgb(0xFFD54F), rgb(0x4FC3F7), rgb(0xBA68C8), rgb(0xF06292), rgb(0x81C784))
            repeat(count(14)) {
                val r = long * between(0.014f, 0.03f)
                val cx = x()
                val cy = y()
                val angle = between(-0.7f, 0.7f)
                val flap = between(0.6f, 1f)
                add(WINGS, cx, cy, r * flap, r, angle, pick(colors), 0.88f)
                add(BODY, cx, cy, r, r, angle, rgb(0x2B2118), 0.9f)
            }
        }

        fun feathers() {
            val colors = intArrayOf(rgb(0xFFFFFF), rgb(0xFFF3E0), rgb(0xFFE4EC), rgb(0xE3F2FD))
            repeat(count(26)) {
                val r = long * between(0.02f, 0.05f)
                val cx = x()
                val cy = y()
                val angle = between(0f, 6.28f)
                add(LEAF, cx, cy, r * 0.2f, r, angle, pick(colors), between(0.6f, 0.9f))
                // The shaft down the middle, along the same axis the feather is turned on.
                line(cx + sin(angle) * r, cy - cos(angle) * r, angle + (PI / 2).toFloat(), r * 2f, long * 0.0011f, rgb(0xFFFFFF), 0.55f)
            }
        }

        fun clouds() = cloudBank(rgb(0xFFFFFF), 0.05f)

        /** Soft clouds along the top of the picture, each made of overlapping discs in three layers. */
        fun cloudBank(color: Int, perLayer: Float) {
            val f = 0.5f + amount / 100f
            repeat(count(7)) {
                val width = long * between(0.25f, 0.5f)
                val cx = x()
                val cy = h * between(0.02f, 0.35f)
                val pieces = 6
                val radii = FloatArray(pieces) { k ->
                    val edge = kotlin.math.abs(k / (pieces - 1f) - 0.5f)
                    width * between(0.12f, 0.2f) * (1f - edge * 0.8f)
                }
                val lifts = FloatArray(pieces) { -radii[it] * between(0f, 0.4f) }
                for (layer in 0 until 3) {
                    val grow = 1f + (2 - layer) * 0.25f
                    for (k in 0 until pieces) {
                        val dx = (k / (pieces - 1f) - 0.5f) * width
                        add(CIRCLE, cx + dx, cy + lifts[k], radii[k] * grow, radii[k] * grow * 0.85f, 0f, color, (perLayer * (layer + 1) * f).coerceAtMost(1f))
                    }
                }
            }
        }

        fun crystals() {
            val white = rgb(0xFFFFFF)
            repeat(count(26)) {
                val r = long * between(0.012f, 0.035f)
                add(CRYSTAL_FANCY, x(), y(), r, r, between(0f, 1.05f), null, between(0.6f, 0.95f), stroke = white, strokeWidth = 0.09f)
            }
        }

        fun notes() {
            val colors = intArrayOf(rgb(0xFFFFFF), rgb(0xFFC1D6), rgb(0xBBDEFB), rgb(0xFFE082))
            repeat(count(30)) {
                val r = long * between(0.015f, 0.04f)
                add(NOTE, x(), y(), r, r, between(-0.6f, 0.6f), pick(colors), between(0.7f, 0.95f))
            }
        }

        fun lanterns() {
            val colors = intArrayOf(rgb(0xE53935), rgb(0xFB8C00), rgb(0xD81B60), rgb(0xF4511E))
            val gold = rgb(0xFFD54F)
            repeat(count(12)) {
                val r = long * between(0.02f, 0.05f)
                val cx = x()
                val cy = between(0.06f, 0.6f) * h
                val color = pick(colors)
                softDot(cx, cy, r * 0.85f, rgb(0xFFB74D), 0.38f, layers = 4)
                val hang = cy - r * 1.18f
                if (hang > long * 0.002f) {
                    add(HANG_LINE, cx, hang, hang, hang, 0f, null, 0.6f, stroke = rgb(0xFFFFFF), strokeWidth = long * 0.0012f / hang)
                }
                add(LANTERN_BODY, cx, cy, r * 0.8f, r, 0f, color, 0.93f)
                add(LANTERN_CAP, cx, cy, r * 0.8f, r, 0f, gold, 0.95f)
                add(TASSEL, cx, cy, r * 0.8f, r, 0f, gold, 0.9f)
            }
        }

        fun crescents() {
            val colors = intArrayOf(rgb(0xFFD54F), rgb(0xFFF1B8), rgb(0xFFFFFF), rgb(0xFFC107))
            repeat(count(18)) {
                val r = long * between(0.014f, 0.034f)
                drawCrescent(x(), y(), r, pick(colors), between(0.7f, 0.97f), between(-0.9f, 0.9f))
            }
            repeat(count(22)) {
                val r = long * between(0.004f, 0.012f)
                add(STAR5, x(), y(), r, r, between(-0.4f, 0.4f), pick(colors), between(0.6f, 1f))
            }
        }

        fun ketupat() {
            val colors = intArrayOf(rgb(0x43A047), rgb(0x7CB342), rgb(0x2E7D32), rgb(0xFBC02D))
            val n = count(9)
            repeat(n) { i ->
                val r = long * between(0.025f, 0.05f)
                val cx = (i + between(0.15f, 0.85f)) / n * w
                val cy = between(0.1f, 0.62f) * h
                val hang = cy - r
                if (hang > long * 0.002f) {
                    add(HANG_LINE, cx, cy - r, hang, hang, 0f, null, 0.65f, stroke = rgb(0xFFFFFF), strokeWidth = long * 0.0013f / hang)
                }
                drawKetupat(cx, cy, r, pick(colors), between(-0.12f, 0.12f))
            }
        }

        fun mosque() {
            val f = 0.5f + amount / 100f
            val u = minOf(w, h * 1.15f)
            val cx = w / 2f
            val ground = h
            // A warm glow behind the skyline, then the moon and stars over it.
            softDot(cx, h * 0.95f, u * 0.17f, rgb(0xFFB347), 0.3f * f, layers = 6)
            drawCrescent(w * between(0.62f, 0.85f), h * between(0.08f, 0.26f), u * 0.05f, rgb(0xFFE082), 0.95f, between(-0.4f, 0.4f))
            repeat(count(16)) {
                val r = long * between(0.002f, 0.006f)
                add(STAR5, x(), between(0.02f, 0.6f) * h, r, r, 0f, rgb(0xFFFFFF), between(0.55f, 1f))
            }
            val b = PathBuilder()
            val hall = ground - u * 0.22f
            b.rect(0f, ground - u * 0.05f, w, ground)
            b.rect(cx - u * 0.3f, hall, cx + u * 0.3f, ground)
            fun dome(x: Float, r: Float, ry: Float) {
                b.moveTo(x - r, hall)
                    .cubicTo(x - r, hall - ry * 0.5523f, x - r * 0.5523f, hall - ry, x, hall - ry)
                    .cubicTo(x + r * 0.5523f, hall - ry, x + r, hall - ry * 0.5523f, x + r, hall)
                    .close()
            }
            dome(cx, u * 0.15f, u * 0.17f)
            b.rect(cx - u * 0.006f, hall - u * 0.24f, cx + u * 0.006f, hall - u * 0.16f)
            dome(cx - u * 0.22f, u * 0.07f, u * 0.08f)
            dome(cx + u * 0.22f, u * 0.07f, u * 0.08f)
            for (side in floatArrayOf(-1f, 1f)) {
                val mx = cx + side * u * 0.42f
                val half = u * 0.015f
                val top = ground - u * 0.56f
                b.rect(mx - half, top, mx + half, ground)
                b.rect(mx - half * 1.8f, top + u * 0.1f, mx + half * 1.8f, top + u * 0.115f)
                b.polygon(mx - half * 1.3f, top, mx + half * 1.3f, top, mx, top - u * 0.08f)
            }
            ops += PathOp(place(0f, 0f, 1f, 1f, 0f), 0.95f, b.build(), rgb(0x0A0E18))
        }

        fun fanous() {
            val colors = intArrayOf(rgb(0x00897B), rgb(0xC62828), rgb(0x6A1B9A), rgb(0xEF6C00), rgb(0x1565C0))
            val n = count(8)
            repeat(n) { i ->
                val r = long * between(0.02f, 0.045f)
                val cx = (i + between(0.15f, 0.85f)) / n * w
                val cy = between(0.1f, 0.6f) * h
                val top = cy - r * 1.4f
                if (top > long * 0.002f) {
                    add(HANG_LINE, cx, top, top, top, 0f, null, 0.65f, stroke = rgb(0xFFFFFF), strokeWidth = long * 0.0012f / top)
                }
                drawFanous(cx, cy, r, pick(colors))
            }
        }

        fun eidGarland() {
            val gold = rgb(0xFFD54F)
            val n = count(9).coerceAtLeast(3)
            val y0 = h * 0.02f
            val sag = h * 0.06f
            val rope = PathBuilder().moveTo(0f, y0).quadTo(w / 2f, y0 + 2f * sag, w, y0).build()
            ops += PathOp(place(0f, 0f, 1f, 1f, 0f), 0.92f, rope, null, gold, long * 0.003f)
            val greens = intArrayOf(rgb(0x43A047), rgb(0x7CB342), rgb(0x2E7D32))
            val fanousColors = intArrayOf(rgb(0x00897B), rgb(0xC62828), rgb(0x6A1B9A))
            for (i in 0 until n) {
                val t = (i + 0.5f) / n
                val px = w * t
                val py = y0 + 4f * sag * t * (1f - t)
                val r = long * between(0.02f, 0.032f)
                val hang = long * between(0.012f, 0.03f)
                line(px, py, (PI / 2).toFloat(), hang, long * 0.0014f, gold, 0.85f)
                val cy = py + hang + r
                when (i % 4) {
                    0 -> drawKetupat(px, cy, r, pick(greens), 0f)
                    1 -> drawCrescent(px, cy, r * 1.05f, gold, 0.95f, between(-0.3f, 0.3f))
                    2 -> add(STAR5, px, cy, r, r, between(-0.3f, 0.3f), rgb(0xFFF1B8), 0.97f)
                    else -> drawFanous(px, cy, r * 0.9f, pick(fanousColors))
                }
            }
        }

        fun heartFrame() {
            val colors = intArrayOf(rgb(0xFF4D79), rgb(0xFF8FAF), rgb(0xFFB3C7), rgb(0xE5254F), rgb(0xFFFFFF))
            val inset = long * 0.035f
            val iw = (w - 2 * inset).coerceAtLeast(1f)
            val ih = (h - 2 * inset).coerceAtLeast(1f)
            val perimeter = 2 * (iw + ih)
            val n = count(34)
            for (i in 0 until n) {
                val s = ((i + between(-0.25f, 0.25f)) / n).mod(1f) * perimeter
                val (px, py) = when {
                    s < iw -> inset + s to inset
                    s < iw + ih -> (inset + iw) to (inset + s - iw)
                    s < 2 * iw + ih -> (inset + iw - (s - iw - ih)) to (inset + ih)
                    else -> inset to (inset + ih - (s - 2 * iw - ih))
                }
                val r = long * between(0.012f, 0.028f)
                add(HEART, px, py, r, r, between(-0.4f, 0.4f), pick(colors), between(0.8f, 0.97f))
                if (i % 3 == 0) add(STAR4, px + r * 1.7f, py, r * 0.55f, r * 0.55f, 0f, rgb(0xFFFFFF), 0.85f)
            }
        }

        fun loveSparkle() {
            val colors = intArrayOf(rgb(0xFF4D79), rgb(0xFF8FAF), rgb(0xFFFFFF), rgb(0xFFD54F), rgb(0xFFB3C7))
            repeat(count(22)) {
                val r = long * between(0.01f, 0.03f)
                val cx = x()
                val cy = y()
                val color = pick(colors)
                add(CIRCLE, cx, cy, r * 1.5f, r * 1.5f, 0f, color, 0.14f)
                add(HEART, cx, cy, r, r, between(-0.4f, 0.4f), color, between(0.7f, 0.96f))
                add(STAR4, cx - r * 0.35f, cy - r * 0.4f, r * 0.7f, r * 0.7f, 0f, rgb(0xFFFFFF), 0.95f)
            }
            repeat(count(20)) {
                val r = long * between(0.003f, 0.008f)
                add(STAR4, x(), y(), r, r, 0f, rgb(0xFFFFFF), between(0.6f, 1f))
            }
        }

        fun heartRain() {
            repeat(count(120)) {
                val depth = rnd.nextFloat()
                val r = long * between(0.005f, 0.006f + 0.008f * depth)
                add(HEART, x(), y(), r, r, between(-0.5f, 0.5f), rgb(ROMANTIC_PINKS[rnd.nextInt(ROMANTIC_PINKS.size)]), 0.5f + 0.45f * depth)
            }
        }

        fun heartBalloons() {
            val colors = intArrayOf(rgb(0xE5254F), rgb(0xFF4D79), rgb(0xFF8FAF), rgb(0xFFFFFF), rgb(0xFFD54F))
            repeat(count(12)) {
                val r = long * between(0.025f, 0.055f)
                val cx = x()
                val cy = y()
                val color = pick(colors)
                val tilt = between(-0.25f, 0.25f)
                add(STRING, cx, cy + r * 0.95f, r * 1.2f, r * 1.2f, tilt, null, 0.7f, stroke = rgb(0xFFFFFF), strokeWidth = long * 0.0014f / (r * 1.2f))
                add(HEART, cx, cy, r, r, tilt, color, 0.93f)
                add(CIRCLE, cx - r * 0.42f, cy - r * 0.45f, r * 0.14f, r * 0.26f, 0.6f, rgb(0xFFFFFF), 0.55f)
            }
        }

        fun heartBokeh() {
            val colors = intArrayOf(rgb(0xFF8FAF), rgb(0xFFB3C7), rgb(0xFFFFFF), rgb(0xFFD54F), rgb(0xFF4D79))
            repeat(count(20)) {
                val r = long * between(0.02f, 0.07f)
                val color = pick(colors)
                val opacity = between(0.12f, 0.28f)
                add(HEART, x(), y(), r, r, between(-0.4f, 0.4f), color, opacity, stroke = color, strokeWidth = 0.05f)
            }
        }

        fun rosePetals() {
            repeat(count(48)) {
                val r = long * between(0.013f, 0.03f)
                val cx = x()
                val cy = y()
                val angle = between(0f, 6.28f)
                add(PETAL, cx, cy, r * 0.8f, r, angle, rgb(ROMANTIC_REDS[rnd.nextInt(ROMANTIC_REDS.size)]), between(0.8f, 0.97f))
                // A lighter shine on the curl of the petal.
                add(PETAL, cx - sin(angle) * r * 0.1f, cy + cos(angle) * r * 0.1f, r * 0.4f, r * 0.6f, angle, rgb(0xFFFFFF), 0.18f)
            }
        }

        fun roses() {
            val dark = rgb(0x7F0F1F)
            repeat(count(10)) {
                val r = long * between(0.02f, 0.045f)
                val cx = x()
                val cy = y()
                val color = rgb(ROMANTIC_REDS[rnd.nextInt(ROMANTIC_REDS.size)])
                val tilt = between(-0.6f, 0.6f)
                add(LEAF, cx - r * 0.9f, cy + r * 0.7f, r * 0.35f, r * 0.75f, tilt + 1.0f, rgb(0x2E7D32), 0.95f)
                add(LEAF, cx + r * 0.9f, cy + r * 0.7f, r * 0.35f, r * 0.75f, tilt - 1.0f, rgb(0x388E3C), 0.95f)
                add(CIRCLE, cx, cy, r, r, 0f, color, 0.97f, stroke = dark, strokeWidth = 0.05f)
                add(CIRCLE, cx, cy, r * 0.74f, r * 0.74f, 0f, rgb(0xFFFFFF), 0.12f, stroke = dark, strokeWidth = 0.05f)
                add(ROSE_SPIRAL, cx, cy, r * 1.6f, r * 1.6f, tilt, null, 0.85f, stroke = dark, strokeWidth = 0.05f)
            }
        }

        fun cupid() {
            val colors = intArrayOf(rgb(0xE5254F), rgb(0xFF4D79), rgb(0xFF8FAF))
            val shaft = rgb(0xFFD54F)
            repeat(count(5)) {
                val r = long * between(0.03f, 0.06f)
                val cx = x()
                val cy = y()
                add(CIRCLE, cx, cy, r * 1.5f, r * 1.5f, 0f, rgb(0xFF8FAF), 0.15f)
                add(HEART, cx, cy, r, r, 0f, pick(colors), 0.96f)
                add(CIRCLE, cx - r * 0.4f, cy - r * 0.45f, r * 0.14f, r * 0.26f, 0.6f, rgb(0xFFFFFF), 0.55f)
                // An arrow through the heart, from the lower left to the upper right.
                val a = between(-0.75f, -0.45f)
                val half = r * 1.6f
                val width = long * 0.0024f
                val tx = cx - cos(a) * half
                val ty = cy - sin(a) * half
                val hx = cx + cos(a) * half
                val hy = cy + sin(a) * half
                line(tx, ty, a, half * 2f, width, shaft, 0.97f)
                add(KNOT, hx, hy, r * 0.22f, r * 0.22f, a + (PI / 2).toFloat(), shaft, 0.97f)
                line(tx, ty, a + 0.5f, r * 0.55f, width, shaft, 0.97f)
                line(tx, ty, a - 0.5f, r * 0.55f, width, shaft, 0.97f)
                line(tx + cos(a) * r * 0.3f, ty + sin(a) * r * 0.3f, a + 0.5f, r * 0.5f, width, shaft, 0.97f)
                line(tx + cos(a) * r * 0.3f, ty + sin(a) * r * 0.3f, a - 0.5f, r * 0.5f, width, shaft, 0.97f)
            }
        }

        fun pinkGlow() {
            val f = 0.5f + amount / 100f
            val r = long * 0.04f
            val spots = listOf(0f to 0f, w to 0f, 0f to h, w to h, w / 2f to 0f, w / 2f to h)
            for ((i, spot) in spots.withIndex()) {
                val color = if (i % 2 == 0) rgb(0xFF6FA5) else rgb(0xFFA06F)
                softDot(spot.first, spot.second, r, color, 0.3f * f, layers = 6)
            }
            repeat(count(18)) {
                val s = long * between(0.003f, 0.01f)
                add(STAR4, x(), y(), s, s, 0f, rgb(0xFFFFFF), between(0.6f, 1f))
            }
        }

        fun popper() {
            val colors = intArrayOf(
                rgb(0xFF5252), rgb(0xFFD740), rgb(0x40C4FF), rgb(0x69F0AE), rgb(0xE040FB), rgb(0xFF9100), rgb(0xFFFFFF),
            )
            val reach = long * 0.85f
            for (corner in 0 until 2) {
                repeat(count(60)) {
                    // Everything flies from the lower corner up and across the picture, thinning out as it goes.
                    val a = between(0.17f, 1.4f)
                    val t = rnd.nextFloat()
                    val dist = reach * (0.08f + 0.92f * t)
                    val px = if (corner == 0) dist * cos(a) else w - dist * cos(a)
                    val py = h - dist * sin(a)
                    val size = long * between(0.005f, 0.012f) * (1f - 0.4f * t)
                    val color = pick(colors)
                    when (rnd.nextInt(3)) {
                        0 -> add(CONFETTI_PIECE, px, py, size, size, between(0f, 6.28f), color, 0.95f)
                        1 -> add(CIRCLE, px, py, size * 0.6f, size * 0.6f, 0f, color, 0.95f)
                        else -> {
                            val len = size * 7f
                            add(WAVE, px, py, len, len, between(0f, 6.28f), null, 0.92f, stroke = color, strokeWidth = long * 0.0028f / len)
                        }
                    }
                }
            }
        }

        fun streamers() {
            val colors = intArrayOf(rgb(0xFF5252), rgb(0xFFD740), rgb(0x40C4FF), rgb(0x69F0AE), rgb(0xE040FB), rgb(0xFF9100))
            repeat(count(34)) {
                val len = long * between(0.05f, 0.13f)
                add(WAVE, x(), y(), len, len, between(0f, 6.28f), null, between(0.8f, 0.97f), stroke = pick(colors), strokeWidth = long * between(0.003f, 0.005f) / len)
            }
        }

        fun smileys() {
            repeat(count(14)) {
                val r = long * between(0.018f, 0.042f)
                val cx = x()
                val cy = y()
                val tilt = between(-0.5f, 0.5f)
                add(CIRCLE, cx, cy, r, r, 0f, rgb(0xFFD740), 0.97f, stroke = rgb(0xFFA000), strokeWidth = 0.07f)
                add(CIRCLE, cx - r * 0.6f, cy + r * 0.3f, r * 0.17f, r * 0.17f, 0f, rgb(0xFF8A65), 0.5f)
                add(CIRCLE, cx + r * 0.6f, cy + r * 0.3f, r * 0.17f, r * 0.17f, 0f, rgb(0xFF8A65), 0.5f)
                smileFace(cx, cy, r, tilt)
            }
        }

        fun sun() {
            val f = 0.5f + amount / 100f
            val fromRight = rnd.nextBoolean()
            val cx = if (fromRight) w * between(0.8f, 0.92f) else w * between(0.08f, 0.2f)
            val cy = h * between(0.08f, 0.16f)
            val r = long * (0.045f + 0.03f * amount / 100f)
            softDot(cx, cy, r * 0.9f, rgb(0xFFE57F), 0.3f * f, layers = 4)
            add(SUN_RAYS, cx, cy, r * 1.6f, r * 1.6f, between(0f, 0.5f), rgb(0xFFC107), 0.95f)
            add(CIRCLE, cx, cy, r, r, 0f, rgb(0xFFD54F), 1f, stroke = rgb(0xFFA000), strokeWidth = 0.06f)
            add(CIRCLE, cx - r * 0.62f, cy + r * 0.28f, r * 0.17f, r * 0.17f, 0f, rgb(0xFF8A65), 0.55f)
            add(CIRCLE, cx + r * 0.62f, cy + r * 0.28f, r * 0.17f, r * 0.17f, 0f, rgb(0xFF8A65), 0.55f)
            smileFace(cx, cy, r, 0f)
        }

        fun flowers() {
            val petals = intArrayOf(rgb(0xFF8FAF), rgb(0xFFFFFF), rgb(0xFFB74D), rgb(0xBA68C8), rgb(0x81D4FA), rgb(0xFFF176))
            repeat(count(30)) {
                val r = long * between(0.012f, 0.03f)
                val cx = x()
                val cy = y()
                val angle = between(0f, 6.28f)
                add(FLOWER_PETALS, cx, cy, r, r, angle, pick(petals), between(0.88f, 0.98f))
                add(CIRCLE, cx, cy, r * 0.3f, r * 0.3f, 0f, rgb(0xFFC107), 1f)
            }
        }

        fun candy() {
            val colors = intArrayOf(rgb(0xFF5252), rgb(0xFF80AB), rgb(0x40C4FF), rgb(0xFFD740), rgb(0xB388FF), rgb(0x69F0AE))
            repeat(count(22)) {
                val r = long * between(0.014f, 0.03f)
                val cx = x()
                val cy = y()
                val tilt = between(-0.9f, 0.9f)
                val color = pick(colors)
                if (rnd.nextFloat() < 0.4f) {
                    // A lollipop: the stick, the disc and the swirl on it.
                    add(CANDY_STICK, cx, cy, r, r, tilt, rgb(0xFFFFFF), 0.95f)
                    add(CIRCLE, cx, cy, r, r, 0f, color, 0.97f)
                    add(ROSE_SPIRAL, cx, cy, r * 1.85f, r * 1.85f, tilt, null, 0.85f, stroke = rgb(0xFFFFFF), strokeWidth = 0.08f)
                } else {
                    // A wrapped sweet: the sweet with a twist of paper at each end.
                    add(CANDY_WRAP, cx, cy, r, r, tilt, color, 0.9f)
                    add(CIRCLE, cx, cy, r * 0.7f, r * 0.5f, tilt, color, 0.97f)
                    add(CIRCLE, cx - r * 0.2f, cy - r * 0.15f, r * 0.2f, r * 0.1f, tilt, rgb(0xFFFFFF), 0.55f)
                }
            }
        }

        fun coins() {
            repeat(count(40)) {
                val r = long * between(0.012f, 0.03f)
                val cx = x()
                val cy = y()
                // Each coin has turned a different amount, so it shows as a disc or a thin edge.
                val turn = between(0.3f, 1f)
                val tilt = between(-0.6f, 0.6f)
                add(CIRCLE, cx, cy, r * turn, r, tilt, rgb(0xFFC107), 0.97f, stroke = rgb(0xFFA000), strokeWidth = 0.08f)
                add(CIRCLE, cx, cy, r * turn * 0.68f, r * 0.68f, tilt, null, 0.8f, stroke = rgb(0xFFA000), strokeWidth = 0.07f)
                add(CIRCLE, cx - r * turn * 0.35f, cy - r * 0.4f, r * turn * 0.14f, r * 0.2f, tilt, rgb(0xFFF8E1), 0.7f)
            }
        }

        fun partyHats() {
            val colors = intArrayOf(rgb(0xE040FB), rgb(0x40C4FF), rgb(0xFF5252), rgb(0xFFD740), rgb(0x69F0AE))
            repeat(count(10)) {
                val r = long * between(0.025f, 0.05f)
                val cx = x()
                val cy = y()
                val tilt = between(-0.6f, 0.6f)
                val color = pick(colors)
                add(HAT_CONE, cx, cy, r, r, tilt, color, 0.96f)
                add(HAT_STRIPES, cx, cy, r, r, tilt, null, 0.8f, stroke = rgb(0xFFFFFF), strokeWidth = 0.1f)
                add(HAT_BAND, cx, cy, r, r, tilt, rgb(0xFFD740), 0.97f)
                add(CIRCLE, cx + sin(tilt) * r * 1.05f, cy - cos(tilt) * r * 1.05f, r * 0.16f, r * 0.16f, 0f, rgb(0xFFFFFF), 1f)
            }
        }

        fun smileStars() {
            repeat(count(14)) {
                val r = long * between(0.02f, 0.045f)
                val cx = x()
                val cy = y()
                val tilt = between(-0.4f, 0.4f)
                add(STAR5, cx, cy, r, r, tilt, rgb(0xFFD740), 0.97f, stroke = rgb(0xFFA000), strokeWidth = 0.07f)
                smileFace(cx, cy + r * 0.08f, r * 0.42f, tilt)
            }
        }

        fun tears() {
            val light = rgb(0xBFE3FF)
            repeat(count(30)) {
                val r = long * between(0.008f, 0.022f)
                val cx = x()
                val cy = y()
                if (rnd.nextFloat() < 0.5f) {
                    // The wet track the drop leaves above it.
                    line(cx, cy - r, -(PI / 2).toFloat(), r * between(4f, 9f), long * 0.0014f, light, 0.25f)
                }
                add(DROP, cx, cy, r * 0.75f, r, 0f, light, between(0.55f, 0.85f), stroke = rgb(0xFFFFFF), strokeWidth = 0.06f)
                add(CIRCLE, cx - r * 0.22f, cy + r * 0.1f, r * 0.12f, r * 0.24f, 0.3f, rgb(0xFFFFFF), 0.75f)
            }
        }

        fun windowRain() {
            val f = 0.5f + amount / 100f
            tint(rgb(0x2A3A50), 0.16f * f)
            repeat(count(70)) {
                val r = long * between(0.003f, 0.012f)
                val cx = x()
                val cy = y()
                if (r > long * 0.006f && rnd.nextFloat() < 0.5f) {
                    line(cx, cy - r, -(PI / 2).toFloat(), r * between(6f, 14f), long * 0.0012f, rgb(0xDCE8F5), 0.2f)
                }
                add(DROP, cx, cy, r * 0.8f, r, 0f, rgb(0xFFFFFF), between(0.12f, 0.24f), stroke = rgb(0x9FB4C8), strokeWidth = 0.12f)
                add(CIRCLE, cx - r * 0.22f, cy - r * 0.1f, r * 0.14f, r * 0.26f, 0.3f, rgb(0xFFFFFF), 0.65f)
            }
        }

        fun blueMood() {
            val f = 0.5f + amount / 100f
            tint(rgb(0x1E2A44), 0.22f * f)
            val corners = listOf(0f to 0f, w to 0f, 0f to h, w to h)
            for ((cx, cy) in corners) softDot(cx, cy, long * 0.05f, rgb(0x0A1020), 0.32f * f, layers = 6)
            repeat(count(30)) {
                val r = long * between(0.001f, 0.003f)
                add(CIRCLE, x(), y(), r, r, 0f, rgb(0xBFD3F2), between(0.25f, 0.6f))
            }
        }

        fun darkClouds() {
            tint(rgb(0x1A2230), 0.12f * amount / 100f)
            cloudBank(rgb(0x3A4556), 0.08f)
            repeat(count(40)) {
                val length = long * between(0.02f, 0.045f)
                add(CIRCLE, x(), y(), long * 0.0008f, length / 2f, 0.2f, rgb(0xDCE8F5), 0.3f)
            }
        }

        fun wiltedPetals() {
            val colors = intArrayOf(rgb(0x8D6E63), rgb(0x6D4C41), rgb(0x9E9E9E), rgb(0x6A5A7A), rgb(0x5D4037))
            repeat(count(40)) {
                val r = long * between(0.012f, 0.026f)
                add(PETAL, x(), y(), r * between(0.4f, 0.75f), r, between(0f, 6.28f), pick(colors), between(0.7f, 0.9f))
            }
        }

        fun brokenHeart() {
            val colors = intArrayOf(rgb(0x8E2A3A), rgb(0x5C6B8A), rgb(0x5A3A6A), rgb(0x6B3A4A))
            val gap = rgb(0x0A0E18)
            repeat(count(6)) {
                val r = long * between(0.03f, 0.06f)
                val cx = x()
                val cy = y()
                val tilt = between(-0.3f, 0.3f)
                val color = pick(colors)
                add(HEART, cx, cy, r, r, tilt, color, 0.95f)
                add(CRACK, cx, cy, r, r, tilt, null, 0.95f, stroke = gap, strokeWidth = 0.09f)
                // Two small shards that have come away at the crack.
                add(KNOT, cx + r * 0.2f, cy + r * 1.15f, r * 0.09f, r * 0.09f, tilt + 0.6f, color, 0.9f)
                add(KNOT, cx - r * 0.15f, cy + r * 1.3f, r * 0.07f, r * 0.07f, tilt - 0.4f, color, 0.9f)
                // A single tear under the heart.
                add(DROP, cx + r * 0.5f, cy + r * 1.1f, r * 0.12f, r * 0.17f, 0f, rgb(0xBFE3FF), 0.8f)
            }
        }

        fun umbrellas() {
            val colors = intArrayOf(rgb(0x455A64), rgb(0x5C6BC0), rgb(0x6D4C7D), rgb(0x37474F), rgb(0x7A8CA5))
            repeat(count(14)) {
                val r = long * between(0.025f, 0.055f)
                val cx = x()
                val cy = y()
                val tilt = between(-0.6f, 0.6f)
                val color = pick(colors)
                add(UMBRELLA_HANDLE, cx, cy, r, r, tilt, null, 0.95f, stroke = rgb(0x263238), strokeWidth = 0.07f)
                add(UMBRELLA_TOP, cx, cy, r, r, tilt, color, 0.96f)
                add(UMBRELLA_RIBS, cx, cy, r, r, tilt, null, 0.45f, stroke = rgb(0x0A0E18), strokeWidth = 0.03f)
            }
        }

        fun dimBokeh() {
            val f = 0.5f + amount / 100f
            tint(rgb(0x0F1A30), 0.15f * f)
            val colors = intArrayOf(rgb(0x6A8CCF), rgb(0x8E7CC3), rgb(0x9FB4C8), rgb(0x5C7C9C))
            repeat(count(22)) {
                val r = long * between(0.012f, 0.05f)
                val color = pick(colors)
                add(CIRCLE, x(), y(), r, r, 0f, color, between(0.1f, 0.22f), stroke = color, strokeWidth = 0.05f)
            }
        }

        fun darkFog() {
            tint(rgb(0x101828), 0.12f * (0.5f + amount / 100f))
            fog(rgb(0x8A97A8), 1.5f)
        }

        // -- Landscapes: everything is placed from the bottom or the top edge ------------------------

        private val twoPi = (2 * PI).toFloat()

        /** How big a landscape is: 0.6 at the bottom of the slider, 1.4 at the top. */
        val size: Float get() = 0.6f + 0.8f * amount / 100f

        /** One value in 0..1 for every point of a ridge line: smooth hills, or peaky mountains. */
        fun ridgeValue(t: Float, p1: Float, p2: Float, p3: Float, peaky: Boolean): Float {
            val smooth = 0.5f + 0.5f * (0.6f * sin(twoPi * 1.3f * t + p1) + 0.4f * sin(twoPi * 2.7f * t + p2))
            if (!peaky) return smooth
            // Peaks where the sine crosses zero: its absolute value makes them sharp.
            val peak = 1f - kotlin.math.abs(sin(PI.toFloat() * (2.4f * t + p3)))
            return (0.65f * peak + 0.35f * smooth).coerceIn(0f, 1f)
        }

        /** The points (x, y pairs) of a ridge line across the picture whose valleys lie on [baseY] and peaks [amp] above it. */
        fun ridge(baseY: Float, amp: Float, peaky: Boolean): FloatArray {
            val p1 = between(0f, twoPi)
            val p2 = between(0f, twoPi)
            val p3 = between(0f, 1f)
            val n = 64
            val xy = FloatArray((n + 1) * 2)
            for (i in 0..n) {
                val t = i.toFloat() / n
                xy[i * 2] = w * t
                xy[i * 2 + 1] = baseY - amp * ridgeValue(t, p1, p2, p3, peaky)
            }
            return xy
        }

        fun fillRidge(xy: FloatArray, color: Int, opacity: Float) {
            val b = PathBuilder().moveTo(0f, h + 2f)
            for (i in 0 until xy.size / 2) b.lineTo(xy[i * 2], xy[i * 2 + 1])
            b.lineTo(w, h + 2f).close()
            ops += PathOp(place(0f, 0f, 1f, 1f, 0f), opacity, b.build(), color)
        }

        fun strokeRidge(xy: FloatArray, color: Int, opacity: Float, width: Float) {
            val b = PathBuilder().moveTo(xy[0], xy[1])
            for (i in 1 until xy.size / 2) b.lineTo(xy[i * 2], xy[i * 2 + 1])
            ops += PathOp(place(0f, 0f, 1f, 1f, 0f), opacity, b.build(), null, color, width)
        }

        /** A palm: a curved trunk and a crown of fronds. [base] is where the trunk meets the ground. */
        fun drawPalm(bx: Float, by: Float, height: Float, lean: Float, color: Int) {
            val tx = bx + lean
            val ty = by - height
            val trunk = PathBuilder().moveTo(bx, by).quadTo(bx + lean * 0.05f, by - height * 0.6f, tx, ty).build()
            ops += PathOp(place(0f, 0f, 1f, 1f, 0f), 0.97f, trunk, null, color, long * 0.011f)
            val length = height * 0.42f
            repeat(4) { i ->
                val b = -1.5f + i * 0.55f + between(-0.1f, 0.1f)
                add(FROND, tx, ty, length * between(0.85f, 1.1f), length * between(0.85f, 1.1f), b, color, 0.97f)
                add(FROND, tx, ty, length * between(0.85f, 1.1f), -length * between(0.85f, 1.1f), PI.toFloat() - b, color, 0.97f)
            }
            repeat(3) { add(CIRCLE, tx + between(-1f, 1f) * length * 0.07f, ty + length * 0.07f, length * 0.06f, length * 0.06f, 0f, color, 1f) }
        }

        fun mountains() {
            val far = ridge(h * 0.93f, h * 0.34f * size, peaky = true)
            fillRidge(far, rgb(0x9FB4D8), 0.88f)
            // Snow on the highest points of the far range.
            val capW = w * 0.018f
            for (i in 1 until far.size / 2 - 1) {
                val y = far[i * 2 + 1]
                if (y < h * 0.93f - h * 0.34f * size * 0.78f && y < far[i * 2 - 1] && y <= far[i * 2 + 3]) {
                    val x = far[i * 2]
                    val capH = h * 0.34f * size * 0.1f
                    ops += PathOp(
                        place(0f, 0f, 1f, 1f, 0f), 0.95f,
                        PathBuilder().polygon(x - capW, y + capH, x, y, x + capW, y + capH).build(), rgb(0xFFFFFF),
                    )
                }
            }
            fillRidge(ridge(h * 0.97f, h * 0.26f * size, peaky = true), rgb(0x6D86B8), 0.93f)
            fillRidge(ridge(h * 1.01f, h * 0.17f * size, peaky = false), rgb(0x2F4568), 0.97f)
        }

        fun sunset() {
            val f = 0.5f + amount / 100f
            // The sky warms toward the horizon: bands of orange, stronger the lower they lie.
            val bands = 18
            for (i in 0 until bands) {
                val top = h * (1f - 0.7f * (i + 1) / bands)
                add(SQUARE, 0f, top, w, h - top, 0f, rgb(0xFF7043), 0.02f * f)
            }
            tint(rgb(0xFF8A65), 0.04f * f)
            val sx = w * between(0.3f, 0.7f)
            val sy = h * between(0.62f, 0.74f)
            val r = long * 0.055f
            softDot(sx, sy, r * 0.8f, rgb(0xFFB347), 0.38f * f, layers = 6)
            add(CIRCLE, sx, sy, r, r, 0f, rgb(0xFFE082), 1f)
            add(CIRCLE, sx, sy, r * 0.8f, r * 0.8f, 0f, rgb(0xFFF3C0), 0.8f)
            repeat(5) {
                val s = long * between(0.012f, 0.022f)
                add(BIRD, w * between(0.1f, 0.9f), h * between(0.12f, 0.42f), s, s, between(-0.3f, 0.3f), null, 0.85f, stroke = rgb(0x2A1A3A), strokeWidth = 0.12f)
            }
            fillRidge(ridge(h * 1.01f, h * 0.12f * size, peaky = false), rgb(0x2A1A3A), 0.95f)
        }

        fun fullMoon() {
            val f = 0.5f + amount / 100f
            tint(rgb(0x0A1630), 0.2f * f)
            repeat(count(40)) {
                val r = long * between(0.001f, 0.003f)
                add(CIRCLE, x(), y(), r, r, 0f, rgb(0xFFFFFF), between(0.4f, 1f))
            }
            val cx = w * between(0.2f, 0.8f)
            val cy = h * between(0.14f, 0.3f)
            val r = long * (0.055f + 0.04f * amount / 100f)
            softDot(cx, cy, r * 0.7f, rgb(0xFFF3C4), 0.3f, layers = 8)
            add(CIRCLE, cx, cy, r, r, 0f, rgb(0xFFF6D0), 1f)
            for ((dx, dy, cr) in listOf(Triple(-0.3f, -0.25f, 0.2f), Triple(0.3f, 0.1f, 0.25f), Triple(-0.15f, 0.4f, 0.14f), Triple(0.15f, -0.45f, 0.11f), Triple(-0.5f, 0.1f, 0.1f))) {
                add(CIRCLE, cx + dx * r, cy + dy * r, cr * r, cr * r, 0f, rgb(0xE6D69A), 0.55f)
            }
        }

        fun beach() {
            val top = h * (1f - 0.3f * size)
            val sea = intArrayOf(rgb(0x4FC3F7), rgb(0x29B6F6), rgb(0x0288D1))
            for (i in 0 until 3) {
                val edge = top + (h - top) * i * 0.27f
                val phase = between(0f, twoPi)
                val amp = h * 0.012f
                val b = PathBuilder().moveTo(0f, h + 2f)
                val pts = FloatArray(2 * 41)
                for (k in 0..40) {
                    val t = k / 40f
                    pts[2 * k] = w * t
                    pts[2 * k + 1] = edge + amp * sin(twoPi * 2.5f * t + phase)
                    b.lineTo(pts[2 * k], pts[2 * k + 1])
                }
                b.lineTo(w, h + 2f).close()
                ops += PathOp(place(0f, 0f, 1f, 1f, 0f), 0.42f, b.build(), sea[i])
                if (i == 0) strokeRidge(pts, rgb(0xFFFFFF), 0.85f, long * 0.004f)
            }
            fillRidge(ridge(h * 1.02f, h * 0.07f * size, peaky = false), rgb(0xF1DFB0), 0.97f)
            drawPalm(w * between(0.8f, 0.92f), h * 1.01f, h * 0.5f * size, -w * between(0.04f, 0.1f), rgb(0x263238))
        }

        fun palms() {
            val color = rgb(0x14202A)
            val n = count(3).coerceIn(2, 5)
            repeat(n) { i ->
                val left = i % 2 == 0
                val bx = if (left) w * between(0.02f, 0.2f) else w * between(0.8f, 0.98f)
                val lean = (if (left) 1f else -1f) * w * between(0.03f, 0.12f)
                drawPalm(bx, h * 1.01f, h * between(0.35f, 0.6f) * size, lean, color)
            }
        }

        fun pineForest() {
            val rows = listOf(
                Triple(0.07f, rgb(0x2E5E4A), 0.9f),
                Triple(0.09f, rgb(0x1E4A36), 0.94f),
                Triple(0.12f, rgb(0x10301F), 0.97f),
            )
            for ((row, spec) in rows.withIndex()) {
                val (baseSize, color, opacity) = spec
                val n = count(7)
                for (i in 0 until n) {
                    val r = long * baseSize * between(0.8f, 1.25f) * size
                    val cx = (i + between(0f, 1f)) / n * w
                    val cy = h - r * 0.55f - h * 0.035f * (rows.size - 1 - row)
                    add(PINE, cx, cy, r, r, 0f, color, opacity)
                }
                // A band of mist between the rows of trees.
                if (row < rows.size - 1) add(CIRCLE, w / 2f, h - h * 0.05f * (rows.size - row), w * 0.6f, h * 0.035f, 0f, rgb(0xFFFFFF), 0.16f)
            }
        }

        fun riceField() {
            fillRidge(ridge(h * 0.6f, h * 0.2f * size, peaky = true), rgb(0x9FB8D6), 0.75f)
            val greens = intArrayOf(rgb(0x9CCC65), rgb(0x7CB342), rgb(0x558B2F), rgb(0x8BC34A), rgb(0xD4C84A))
            for (i in 0 until 5) {
                val xy = ridge(h * (0.7f + i * 0.075f), h * 0.035f * size, peaky = false)
                fillRidge(xy, greens[(i + rnd.nextInt(2)) % greens.size], 0.96f)
                strokeRidge(xy, rgb(0xDCEDC8), 0.6f, long * 0.0025f)
            }
            drawPalm(w * between(0.08f, 0.2f), h * 0.86f, h * 0.22f * size, w * 0.03f, rgb(0x1B5E20))
            drawPalm(w * between(0.78f, 0.9f), h * 0.88f, h * 0.18f * size, -w * 0.025f, rgb(0x1B5E20))
        }

        fun cityNight() {
            tint(rgb(0x0A1020), 0.14f * (0.5f + amount / 100f))
            repeat(count(30)) {
                val r = long * between(0.001f, 0.0028f)
                add(CIRCLE, x(), between(0f, 0.5f) * h, r, r, 0f, rgb(0xFFFFFF), between(0.4f, 1f))
            }
            for (layer in 0 until 2) {
                val color = if (layer == 0) rgb(0x1E2A44) else rgb(0x0F1626)
                val maxH = h * (if (layer == 0) 0.26f else 0.34f) * size
                var x = -w * 0.02f
                while (x < w) {
                    val bw = w * between(0.045f, 0.09f)
                    val bh = maxH * between(0.3f, 1f)
                    ops += PathOp(place(0f, 0f, 1f, 1f, 0f), if (layer == 0) 0.85f else 0.97f, PathBuilder().rect(x, h - bh, x + bw, h + 2f).build(), color)
                    // The lit windows of the building, all in one path.
                    val cell = bw * 0.24f
                    val windows = PathBuilder()
                    var any = false
                    var wy = h - bh + cell
                    while (wy < h - cell) {
                        var wx = x + cell * 0.6f
                        while (wx < x + bw - cell) {
                            if (rnd.nextFloat() < 0.55f) {
                                windows.rect(wx, wy, wx + cell * 0.5f, wy + cell * 0.6f)
                                any = true
                            }
                            wx += cell
                        }
                        wy += cell * 1.5f
                    }
                    if (any) ops += PathOp(place(0f, 0f, 1f, 1f, 0f), 0.9f, windows.build(), rgb(0xFFD54F))
                    x += bw * between(0.95f, 1.1f)
                }
            }
        }

        fun aurora() {
            val f = 0.5f + amount / 100f
            tint(rgb(0x050C20), 0.18f * f)
            repeat(count(40)) {
                val r = long * between(0.001f, 0.0026f)
                add(CIRCLE, x(), between(0f, 0.6f) * h, r, r, 0f, rgb(0xFFFFFF), between(0.4f, 1f))
            }
            val colors = intArrayOf(rgb(0x69F0AE), rgb(0x26C6DA), rgb(0xB388FF), rgb(0x76FF03))
            for (i in 0 until 4) {
                val color = colors[i]
                val top = h * (0.08f + 0.07f * i)
                val thick = h * 0.11f * size
                val phase = between(0f, twoPi)
                val phase2 = between(0f, twoPi)
                val n = 50
                // Each ribbon is drawn three times, wider and fainter, so its edges are soft.
                for (layer in 0 until 3) {
                    val grow = (2 - layer) * 0.5f
                    val b = PathBuilder()
                    for (k in 0..n) {
                        val t = k.toFloat() / n
                        val y = top + h * 0.05f * sin(twoPi * 1.2f * t + phase) - thick * grow * 0.3f
                        if (k == 0) b.moveTo(w * t, y) else b.lineTo(w * t, y)
                    }
                    for (k in n downTo 0) {
                        val t = k.toFloat() / n
                        val y = top + h * 0.05f * sin(twoPi * 1.2f * t + phase) + thick * (0.6f + 0.4f * sin(twoPi * 2f * t + phase2) + grow * 0.3f)
                        b.lineTo(w * t, y)
                    }
                    b.close()
                    ops += PathOp(place(0f, 0f, 1f, 1f, 0f), (0.05f + 0.03f * layer) * f, b.build(), color)
                }
            }
        }

        fun flowerField() {
            val petals = intArrayOf(rgb(0xFF8FAF), rgb(0xFFFFFF), rgb(0xFFB74D), rgb(0xBA68C8), rgb(0x81D4FA), rgb(0xFFF176), rgb(0xEF5350))
            val greens = intArrayOf(rgb(0x2E7D32), rgb(0x388E3C), rgb(0x1B5E20), rgb(0x43A047))
            // Grass first, then the flowers standing in it.
            repeat(count(80)) {
                val bx = x()
                val bh = h * between(0.03f, 0.1f) * size
                add(BLADE, bx, h + 1f, long * between(0.003f, 0.006f), bh, between(-0.25f, 0.25f), pick(greens), 0.96f)
            }
            repeat(count(22)) {
                val fx = x()
                val stem = h * between(0.05f, 0.17f) * size
                val r = long * between(0.01f, 0.022f) * (0.7f + 0.3f * stem / (h * 0.17f))
                ops += PathOp(
                    place(0f, 0f, 1f, 1f, 0f), 0.95f,
                    PathBuilder().moveTo(fx, h + 1f).quadTo(fx + between(-0.02f, 0.02f) * w, h - stem * 0.5f, fx, h - stem).build(),
                    null, rgb(0x2E7D32), long * 0.0035f,
                )
                add(FLOWER_PETALS, fx, h - stem, r, r, between(0f, 6.28f), pick(petals), 0.97f)
                add(CIRCLE, fx, h - stem, r * 0.3f, r * 0.3f, 0f, rgb(0xFFC107), 1f)
            }
        }

        fun bears() {
            val furs = intArrayOf(rgb(0x8D6E63), rgb(0xBCAAA4), rgb(0xD7A86E), rgb(0xFFFFFF), rgb(0x6D4C41))
            val dark = rgb(0x3E2723)
            repeat(count(14)) {
                val r = long * between(0.02f, 0.045f)
                val cx = x()
                val cy = y()
                val fur = pick(furs)
                for (side in floatArrayOf(-1f, 1f)) {
                    add(CIRCLE, cx + side * r * 0.72f, cy - r * 0.72f, r * 0.38f, r * 0.38f, 0f, fur, 0.97f)
                    add(CIRCLE, cx + side * r * 0.72f, cy - r * 0.72f, r * 0.2f, r * 0.2f, 0f, rgb(0xFFCCBC), 0.9f)
                }
                add(CIRCLE, cx, cy, r, r, 0f, fur, 0.97f)
                add(CIRCLE, cx, cy + r * 0.32f, r * 0.46f, r * 0.36f, 0f, rgb(0xFFF3E0), 0.97f)
                for (side in floatArrayOf(-1f, 1f)) {
                    add(CIRCLE, cx + side * r * 0.64f, cy + r * 0.2f, r * 0.13f, r * 0.13f, 0f, rgb(0xFF8A80), 0.45f)
                    add(CIRCLE, cx + side * r * 0.38f, cy - r * 0.12f, r * 0.09f, r * 0.09f, 0f, dark, 1f)
                }
                add(CIRCLE, cx, cy + r * 0.2f, r * 0.15f, r * 0.1f, 0f, dark, 1f)
                add(SMILE_MOUTH, cx, cy + r * 0.2f, r * 0.3f, r * 0.3f, 0f, null, 0.95f, stroke = dark, strokeWidth = 0.12f)
            }
        }

        fun cats() {
            val furs = intArrayOf(rgb(0xFFA726), rgb(0xB0BEC5), rgb(0xFFFFFF), rgb(0x616161), rgb(0xFFE0B2))
            val dark = rgb(0x3E2723)
            repeat(count(14)) {
                val r = long * between(0.02f, 0.045f)
                val cx = x()
                val cy = y()
                val fur = pick(furs)
                add(CAT_EARS, cx, cy, r, r, 0f, fur, 0.97f)
                add(CAT_EARS_INNER, cx, cy, r, r, 0f, rgb(0xF8BBD0), 0.95f)
                add(CIRCLE, cx, cy, r, r, 0f, fur, 0.97f)
                for (side in floatArrayOf(-1f, 1f)) {
                    add(CIRCLE, cx + side * r * 0.62f, cy + r * 0.22f, r * 0.13f, r * 0.13f, 0f, rgb(0xFF8A80), 0.45f)
                    add(CIRCLE, cx + side * r * 0.38f, cy - r * 0.05f, r * 0.1f, r * 0.15f, 0f, dark, 1f)
                    add(CIRCLE, cx + side * r * 0.35f, cy - r * 0.1f, r * 0.035f, r * 0.035f, 0f, rgb(0xFFFFFF), 1f)
                }
                add(KNOT, cx, cy + r * 0.15f, r * 0.07f, r * 0.06f, PI.toFloat(), rgb(0xEC407A), 1f)
                add(CAT_MOUTH, cx, cy, r, r, 0f, null, 0.9f, stroke = dark, strokeWidth = 0.05f)
                add(CAT_WHISKERS, cx, cy, r, r, 0f, null, 0.55f, stroke = dark, strokeWidth = 0.03f)
            }
        }

        fun ducks() {
            val dark = rgb(0x3E2723)
            repeat(count(14)) {
                val r = long * between(0.02f, 0.04f)
                val cx = x()
                val cy = y()
                val d = if (rnd.nextBoolean()) 1f else -1f
                val yellow = rgb(0xFFD740)
                add(CIRCLE, cx, cy + r * 0.95f, r * 1.2f, r * 0.2f, 0f, null, 0.35f, stroke = rgb(0xFFFFFF), strokeWidth = 0.08f)
                add(KNOT, cx - d * r * 1.05f, cy + r * 0.15f, r * 0.28f, r * 0.28f, -d * (PI / 2).toFloat(), yellow, 0.97f)
                add(CIRCLE, cx, cy + r * 0.35f, r, r * 0.65f, 0f, yellow, 0.97f)
                add(CIRCLE, cx - d * r * 0.1f, cy + r * 0.4f, r * 0.45f, r * 0.3f, d * 0.3f, rgb(0xFFC107), 0.95f)
                add(CIRCLE, cx + d * r * 0.5f, cy - r * 0.45f, r * 0.5f, r * 0.5f, 0f, yellow, 0.97f)
                add(CIRCLE, cx + d * r * 1.0f, cy - r * 0.38f, r * 0.27f, r * 0.13f, 0f, rgb(0xFF9800), 1f)
                add(CIRCLE, cx + d * r * 0.62f, cy - r * 0.58f, r * 0.07f, r * 0.07f, 0f, dark, 1f)
                add(CIRCLE, cx + d * r * 0.72f, cy - r * 0.3f, r * 0.1f, r * 0.1f, 0f, rgb(0xFF8A65), 0.5f)
            }
        }

        fun ladybugs() {
            val reds = intArrayOf(rgb(0xE53935), rgb(0xFF6F00), rgb(0xD32F2F))
            val black = rgb(0x212121)
            repeat(count(20)) {
                val r = long * between(0.011f, 0.024f)
                val cx = x()
                val cy = y()
                val a = between(0f, 6.28f)
                add(LB_ANTENNAE, cx, cy, r, r, a, null, 0.9f, stroke = black, strokeWidth = 0.06f)
                add(LB_HEAD, cx, cy, r, r, a, black, 0.97f)
                add(LB_BODY, cx, cy, r, r, a, pick(reds), 0.97f)
                add(LB_LINE, cx, cy, r, r, a, null, 0.95f, stroke = black, strokeWidth = 0.07f)
                add(LB_SPOTS, cx, cy, r, r, a, black, 0.95f)
            }
        }

        fun bees() {
            val black = rgb(0x212121)
            repeat(count(16)) {
                val r = long * between(0.016f, 0.032f)
                val cx = x()
                val cy = y()
                val d = if (rnd.nextBoolean()) 1f else -1f
                val a = between(-0.5f, 0.5f)
                add(BEE_WINGS, cx, cy, r * d, r, a, rgb(0xFFFFFF), 0.7f, stroke = rgb(0xB3E5FC), strokeWidth = 0.05f)
                add(BEE_STINGER, cx, cy, r * d, r, a, black, 0.95f)
                add(BEE_BODY, cx, cy, r * d, r, a, rgb(0xFFD740), 0.97f)
                add(BEE_STRIPES, cx, cy, r * d, r, a, black, 0.95f)
                add(BEE_ANTENNAE, cx, cy, r * d, r, a, null, 0.9f, stroke = black, strokeWidth = 0.04f)
                add(CIRCLE, cx + d * r * 0.52f, cy + sin(a) * 0f - r * 0.12f, r * 0.09f, r * 0.09f, 0f, black, 1f)
            }
        }

        fun fish() {
            val colors = intArrayOf(rgb(0xFF9800), rgb(0x42A5F5), rgb(0xFFD740), rgb(0xF06292), rgb(0x26C6DA), rgb(0x66BB6A))
            val dark = rgb(0x212121)
            repeat(count(16)) {
                val r = long * between(0.016f, 0.036f)
                val cx = x()
                val cy = y()
                val d = if (rnd.nextBoolean()) 1f else -1f
                val a = between(-0.4f, 0.4f)
                val color = pick(colors)
                add(FISH_TAIL, cx, cy, r * d, r, a, color, 0.95f)
                add(FISH_FIN, cx, cy, r * d, r, a, color, 0.95f)
                add(FISH_BODY, cx, cy, r * d, r, a, color, 0.97f)
                add(FISH_STRIPE, cx, cy, r * d, r, a, null, 0.6f, stroke = rgb(0xFFFFFF), strokeWidth = 0.08f)
                add(FISH_EYE, cx, cy, r * d, r, a, rgb(0xFFFFFF), 1f)
                add(FISH_PUPIL, cx, cy, r * d, r, a, dark, 1f)
                add(FISH_SMILE, cx, cy, r * d, r, a, null, 0.9f, stroke = dark, strokeWidth = 0.04f)
                // A few bubbles rise from its mouth.
                for (k in 1..3) {
                    val br = r * 0.07f * (1f + 0.3f * k)
                    add(CIRCLE, cx + d * r * (0.95f + 0.1f * k), cy - r * 0.25f * k, br, br, 0f, null, 0.7f, stroke = rgb(0xFFFFFF), strokeWidth = 0.25f)
                }
            }
        }

        fun iceCream() {
            val scoops = intArrayOf(rgb(0xFF8FAF), rgb(0x80CBC4), rgb(0xFFF1B8), rgb(0x8D6E63), rgb(0xB39DDB))
            val sprinkleColors = intArrayOf(rgb(0xFF5252), rgb(0x40C4FF), rgb(0xFFD740))
            repeat(count(14)) {
                val r = long * between(0.014f, 0.03f)
                val cx = x()
                val cy = y()
                val a = between(-0.35f, 0.35f)
                add(ICE_CONE, cx, cy, r, r, a, rgb(0xE0A96D), 0.97f)
                add(ICE_WAFFLE, cx, cy, r, r, a, null, 0.7f, stroke = rgb(0xB57D3F), strokeWidth = 0.05f)
                add(ICE_SCOOP_LOW, cx, cy, r, r, a, pick(scoops), 0.97f)
                add(ICE_SCOOP_HIGH, cx, cy, r, r, a, pick(scoops), 0.97f)
                add(ICE_SPRINKLES, cx, cy, r, r, a, null, 0.95f, stroke = pick(sprinkleColors), strokeWidth = 0.07f)
                add(ICE_STALK, cx, cy, r, r, a, null, 0.95f, stroke = rgb(0x5D4037), strokeWidth = 0.05f)
                add(ICE_CHERRY, cx, cy, r, r, a, rgb(0xD50000), 1f)
            }
        }

        fun planets() {
            val colors = intArrayOf(rgb(0xFF8A65), rgb(0x4FC3F7), rgb(0xBA68C8), rgb(0xFFD54F), rgb(0x81C784), rgb(0xF48FB1))
            repeat(count(40)) {
                val r = long * between(0.0012f, 0.003f)
                add(CIRCLE, x(), y(), r, r, 0f, rgb(0xFFFFFF), between(0.5f, 1f))
            }
            repeat(count(8)) {
                val r = long * between(0.015f, 0.04f)
                val cx = x()
                val cy = y()
                val color = pick(colors)
                val ringed = rnd.nextFloat() < 0.45f
                val tilt = between(-0.5f, 0.5f)
                if (ringed) add(CIRCLE, cx, cy, r * 1.8f, r * 0.45f, tilt, null, 0.85f, stroke = rgb(0xFFF1B8), strokeWidth = 0.22f)
                add(CIRCLE, cx, cy, r, r, 0f, color, 0.97f)
                add(CIRCLE, cx - r * 0.3f, cy - r * 0.25f, r * 0.2f, r * 0.2f, 0f, rgb(0xFFFFFF), 0.22f)
                add(CIRCLE, cx + r * 0.35f, cy + r * 0.3f, r * 0.15f, r * 0.15f, 0f, rgb(0x000000), 0.15f)
                if (ringed) add(HALF_RING, cx, cy, r * 1.8f, -r * 0.45f, tilt, null, 0.85f, stroke = rgb(0xFFF1B8), strokeWidth = 0.22f)
            }
        }

        fun doodles() {
            val colors = intArrayOf(rgb(0xFF5252), rgb(0xFFD740), rgb(0x40C4FF), rgb(0x69F0AE), rgb(0xE040FB), rgb(0xFF9100))
            repeat(count(30)) {
                val size = long * between(0.025f, 0.06f)
                val cx = x()
                val cy = y()
                val a = between(0f, 6.28f)
                val color = pick(colors)
                val width = long * between(0.003f, 0.005f)
                when (rnd.nextInt(6)) {
                    0 -> add(ROSE_SPIRAL, cx, cy, size * 1.4f, size * 1.4f, a, null, 0.92f, stroke = color, strokeWidth = width / (size * 1.4f))
                    1 -> add(ZIGZAG, cx, cy, size * 2f, size * 2f, a, null, 0.92f, stroke = color, strokeWidth = width / (size * 2f))
                    2 -> add(WAVE, cx, cy, size * 2f, size * 2f, a, null, 0.92f, stroke = color, strokeWidth = width / (size * 2f))
                    3 -> add(STAR5, cx, cy, size * 0.7f, size * 0.7f, a, null, 0.92f, stroke = color, strokeWidth = width / (size * 0.7f))
                    4 -> add(HEART, cx, cy, size * 0.6f, size * 0.6f, a * 0.1f, null, 0.92f, stroke = color, strokeWidth = width / (size * 0.6f))
                    else -> add(CIRCLE, cx, cy, size * 0.55f, size * 0.55f, 0f, null, 0.92f, stroke = color, strokeWidth = width / (size * 0.55f))
                }
            }
        }

        fun fog(color: Int = rgb(0xEFF3F7), strength: Float = 1f) {
            val perLayer = (0.04f + 0.07f * amount / 100f) * strength
            repeat(14) {
                val r = long * between(0.12f, 0.3f)
                val cx = x()
                // Mist lies low: most of it in the lower half of the picture.
                val cy = h * (0.4f + 0.6f * rnd.nextFloat())
                for (i in 0 until 5) {
                    val shrink = 1f - 0.17f * i
                    add(CIRCLE, cx, cy, r * shrink, r * shrink * 0.55f, 0f, color, (perLayer * 0.55f).coerceAtMost(1f))
                }
            }
        }
    }
}
