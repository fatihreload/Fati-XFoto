package com.fatih.photoeditor.domain.design

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class StickerCategory(val label: String) {
    BASIC("Dasar"), NATURE("Alam"), FUN("Seru"), LABEL("Label"),
}

/**
 * One coloured piece of a sticker. A part that is [tintable] takes the colour the person picks (made
 * [shade] times as bright, so a darker fold stays darker); the other parts keep their own colour.
 */
class StickerPart(val path: PathData, val color: Int, val tintable: Boolean = false, val shade: Float = 1f) {
    fun colorFor(tint: Int?): Int {
        if (tint == null || !tintable) return color
        fun channel(shift: Int) = (((tint shr shift) and 0xFF) * shade).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}

/** Art drawn inside a 100 x 100 box, with y pointing down. */
class Sticker(val id: String, val name: String, val category: StickerCategory, val parts: List<StickerPart>) {
    /** Whether a picked colour changes anything; the rainbow, for one, keeps its own colours. */
    val isTintable: Boolean get() = parts.any { it.tintable }
}

/**
 * The stickers that ship with the app. They are drawn from outlines, not pictures, so they stay sharp at
 * any size and add nothing to the app's size. Colours are written as 0xRRGGBB.
 */
object StickerCatalog {
    const val BOX = 100f

    val all: List<Sticker> by lazy { build() }

    fun find(id: String): Sticker? = all.firstOrNull { it.id == id }

    fun inCategory(category: StickerCategory): List<Sticker> = all.filter { it.category == category }

    private fun rgb(value: Int): Int = (0xFF shl 24) or value

    private fun path(text: String, evenOdd: Boolean = false): PathData =
        PathParser.parse(text, evenOdd) ?: error("Bad sticker path: $text")

    private fun part(text: String, color: Int, tint: Boolean = false, shade: Float = 1f, evenOdd: Boolean = false) =
        StickerPart(path(text, evenOdd), rgb(color), tint, shade)

    private fun part(data: PathData, color: Int, tint: Boolean = false, shade: Float = 1f) =
        StickerPart(data, rgb(color), tint, shade)

    /** A star or burst: [points] tips, alternating between the outer and inner radius. */
    private fun star(cx: Float, cy: Float, outer: Float, inner: Float, points: Int): PathData {
        val coords = FloatArray(points * 4)
        for (i in 0 until points * 2) {
            val radius = if (i % 2 == 0) outer else inner
            val angle = -PI / 2 + i * PI / points
            coords[i * 2] = (cx + radius * cos(angle)).toFloat()
            coords[i * 2 + 1] = (cy + radius * sin(angle)).toFloat()
        }
        return PathBuilder().polygon(*coords).build()
    }

    /** A thin bar through ([cx], [cy]) at [degrees], [length] long and [thickness] wide. */
    private fun bar(cx: Float, cy: Float, length: Float, thickness: Float, degrees: Double, into: PathBuilder) {
        val a = Math.toRadians(degrees)
        val dx = (cos(a) * length / 2).toFloat()
        val dy = (sin(a) * length / 2).toFloat()
        val nx = (-sin(a) * thickness / 2).toFloat()
        val ny = (cos(a) * thickness / 2).toFloat()
        into.polygon(
            cx - dx + nx, cy - dy + ny, cx + dx + nx, cy + dy + ny,
            cx + dx - nx, cy + dy - ny, cx - dx - nx, cy - dy - ny,
        )
    }

    /** The upper half of a ring: outer radius [outer], inner radius [inner]. */
    private fun halfRing(cx: Float, cy: Float, outer: Float, inner: Float): PathData {
        val k = PathBuilder.KAPPA
        return PathBuilder()
            .moveTo(cx - outer, cy)
            .cubicTo(cx - outer, cy - k * outer, cx - k * outer, cy - outer, cx, cy - outer)
            .cubicTo(cx + k * outer, cy - outer, cx + outer, cy - k * outer, cx + outer, cy)
            .lineTo(cx + inner, cy)
            .cubicTo(cx + inner, cy - k * inner, cx + k * inner, cy - inner, cx, cy - inner)
            .cubicTo(cx - k * inner, cy - inner, cx - inner, cy - k * inner, cx - inner, cy)
            .close().build()
    }

    private fun build(): List<Sticker> = listOf(
        // ---- Dasar -------------------------------------------------------------------------
        Sticker("star", "Bintang", StickerCategory.BASIC, listOf(
            part(star(50f, 54f, 47f, 20f, 5), 0xFFC21A, tint = true),
        )),
        Sticker("heart", "Hati", StickerCategory.BASIC, listOf(
            part(
                "M 50 90 C 40 80 6 58 6 33 C 6 17 18 8 31 8 C 40 8 47 13 50 20 " +
                    "C 53 13 60 8 69 8 C 82 8 94 17 94 33 C 94 58 60 80 50 90 Z",
                0xE63946, tint = true,
            ),
            part("M 20 32 C 20 24 26 19 32 19 C 34 19 34 22 32 23 C 27 25 25 28 25 33 C 25 35 20 36 20 32 Z", 0xFFFFFF),
        )),
        Sticker("sparkle", "Kilau", StickerCategory.BASIC, listOf(
            part("M 46 18 Q 50 50 82 54 Q 50 58 46 90 Q 42 58 10 54 Q 42 50 46 18 Z", 0xFFE066, tint = true),
            part("M 80 6 Q 82 18 94 20 Q 82 22 80 34 Q 78 22 66 20 Q 78 18 80 6 Z", 0xFFE066, tint = true),
            part("M 18 8 Q 19 16 27 17 Q 19 18 18 26 Q 17 18 9 17 Q 17 16 18 8 Z", 0xFFE066, tint = true),
        )),
        Sticker("burst", "Ledakan", StickerCategory.BASIC, listOf(
            part(star(50f, 50f, 49f, 29f, 12), 0xFFD60A, tint = true),
            part(star(50f, 50f, 33f, 21f, 12), 0xFF3B30, tint = true, shade = 0.9f),
        )),
        Sticker("arrow", "Panah", StickerCategory.BASIC, listOf(
            part("M 6 38 H 56 V 16 L 94 50 L 56 84 V 62 H 6 Z", 0xF2F2F2, tint = true),
        )),
        Sticker("check", "Centang", StickerCategory.BASIC, listOf(
            part("O 50 50 46", 0x2EC27E, tint = true),
            part("M 24 52 L 33 43 L 44 54 L 68 28 L 77 37 L 44 72 Z", 0xFFFFFF),
        )),
        Sticker("cross", "Silang", StickerCategory.BASIC, listOf(
            part("O 50 50 46", 0xE63946, tint = true),
            part(
                "M 30 24 L 50 44 L 70 24 L 76 30 L 56 50 L 76 70 L 70 76 L 50 56 L 30 76 L 24 70 L 44 50 L 24 30 Z",
                0xFFFFFF,
            ),
        )),
        // ---- Alam --------------------------------------------------------------------------
        Sticker("sun", "Matahari", StickerCategory.NATURE, listOf(
            // The rays: a ten-pointed star behind the disc.
            part(star(50f, 50f, 48f, 32f, 10), 0xFFB703, tint = true, shade = 0.9f),
            part("O 50 50 25", 0xFFD23F, tint = true),
        )),
        Sticker("moon", "Bulan", StickerCategory.NATURE, listOf(
            part(
                "M 60 6 C 30 10 8 32 8 58 C 8 80 28 96 52 96 C 70 96 84 88 92 76 " +
                    "C 66 80 44 62 44 40 C 44 26 50 14 60 6 Z",
                0xF4D35E, tint = true,
            ),
        )),
        Sticker("cloud", "Awan", StickerCategory.NATURE, listOf(
            part(
                PathBuilder().oval(34f, 58f, 20f, 20f).oval(56f, 46f, 24f, 24f).oval(76f, 60f, 17f, 17f)
                    .roundRect(16f, 56f, 90f, 80f, 12f).build(),
                0xEAF4FF, tint = true,
            ),
        )),
        Sticker("bolt", "Petir", StickerCategory.NATURE, listOf(
            part("M 58 4 L 18 56 H 44 L 36 96 L 82 40 H 54 Z", 0xFFD60A, tint = true),
        )),
        Sticker("drop", "Tetes air", StickerCategory.NATURE, listOf(
            part("M 50 5 C 50 5 17 45 17 64 C 17 82 32 95 50 95 C 68 95 83 82 83 64 C 83 45 50 5 50 5 Z", 0x3A86FF, tint = true),
            part("M 33 62 C 33 70 37 78 44 82 C 38 76 37 68 38 60 C 38 56 33 56 33 62 Z", 0xFFFFFF),
        )),
        Sticker("snow", "Salju", StickerCategory.NATURE, listOf(
            part(
                PathBuilder().also { b ->
                    for (k in 0 until 3) bar(50f, 50f, 92f, 7f, k * 60.0, b)
                    for (k in 0 until 6) {
                        val a = Math.toRadians(k * 60.0)
                        val cx = (50 + cos(a) * 30).toFloat()
                        val cy = (50 + sin(a) * 30).toFloat()
                        bar(cx, cy, 20f, 5f, k * 60.0 + 60, b)
                        bar(cx, cy, 20f, 5f, k * 60.0 - 60, b)
                    }
                }.build(),
                0xBDE0FE, tint = true,
            ),
        )),
        Sticker("rainbow", "Pelangi", StickerCategory.NATURE, listOf(
            part(halfRing(50f, 78f, 46f, 38f), 0xE63946, tint = false),
            part(halfRing(50f, 78f, 38f, 30f), 0xFF9F1C),
            part(halfRing(50f, 78f, 30f, 22f), 0xFFD23F),
            part(halfRing(50f, 78f, 22f, 14f), 0x2EC27E),
            part(halfRing(50f, 78f, 14f, 6f), 0x3A86FF),
        )),
        Sticker("flower", "Bunga", StickerCategory.NATURE, listOf(
            part(
                PathBuilder().also { b ->
                    for (k in 0 until 6) {
                        val a = Math.toRadians(k * 60.0 - 90)
                        b.oval((50 + cos(a) * 27).toFloat(), (50 + sin(a) * 27).toFloat(), 19f, 19f)
                    }
                }.build(),
                0xFF6FA5, tint = true,
            ),
            part("O 50 50 15", 0xFFD23F),
        )),
        Sticker("leaf", "Daun", StickerCategory.NATURE, listOf(
            part("M 12 88 C 8 40 40 10 90 10 C 92 58 62 92 12 88 Z", 0x52B788, tint = true),
            part("M 14 86 L 70 30 L 73 33 L 17 89 Z", 0x2D6A4F, tint = true, shade = 0.55f),
        )),
        Sticker("fire", "Api", StickerCategory.NATURE, listOf(
            part(
                "M 50 4 C 56 26 80 36 80 62 C 80 82 66 96 50 96 C 34 96 20 82 20 62 " +
                    "C 20 50 28 40 36 33 C 36 46 42 52 47 52 C 42 34 44 18 50 4 Z",
                0xFF6B1A, tint = true,
            ),
            part("M 50 56 C 57 66 68 70 68 82 C 68 90 60 94 50 94 C 40 94 32 90 32 82 C 32 70 45 66 50 56 Z", 0xFFD23F),
        )),
        // ---- Seru --------------------------------------------------------------------------
        Sticker("crown", "Mahkota", StickerCategory.FUN, listOf(
            part("M 10 80 L 6 28 L 30 52 L 50 16 L 70 52 L 94 28 L 90 80 Z", 0xFFC21A, tint = true),
            part("R 10 76 80 12 4", 0xE09F00, tint = true, shade = 0.85f),
            part("O 50 62 6", 0xE63946),
            part("O 24 62 4", 0x3A86FF),
            part("O 76 62 4", 0x3A86FF),
        )),
        Sticker("smile", "Senyum", StickerCategory.FUN, listOf(
            part("O 50 50 46", 0xFFD23F, tint = true),
            part("E 35 40 6 9", 0x2B2118),
            part("E 65 40 6 9", 0x2B2118),
            part("M 26 58 C 34 80 66 80 74 58 C 62 70 38 70 26 58 Z", 0x2B2118),
        )),
        Sticker("gem", "Permata", StickerCategory.FUN, listOf(
            part("M 26 14 H 74 L 94 40 L 50 92 L 6 40 Z", 0x4CC9F0, tint = true),
            part("M 26 14 L 38 40 L 6 40 Z", 0xFFFFFF, tint = true, shade = 1f),
            part("M 38 40 L 50 14 L 62 40 Z", 0xB8F0FF, tint = true, shade = 1f),
            part("M 38 40 H 62 L 50 92 Z", 0x2A9DC4, tint = true, shade = 0.65f),
        )),
        Sticker("balloon", "Balon", StickerCategory.FUN, listOf(
            part("M 50 96 L 44 86 H 56 Z", 0xB5222F, tint = true, shade = 0.75f),
            part("M 49.5 84 Q 42 91 50 94 Q 57 97 51 100 L 53 100 Q 61 96 53 93 Q 47 91 50.5 84 Z", 0xBBBBBB),
            part("M 50 6 C 78 6 90 28 88 46 C 86 66 66 80 50 84 C 34 80 14 66 12 46 C 10 28 22 6 50 6 Z", 0xE63946, tint = true),
            part("M 28 30 C 30 20 38 15 44 14 C 38 20 34 26 33 36 C 33 40 27 40 28 30 Z", 0xFFFFFF),
        )),
        Sticker("music", "Not musik", StickerCategory.FUN, listOf(
            part("O 32 76 14", 0x9B5DE5, tint = true),
            part("O 74 68 14", 0x9B5DE5, tint = true),
            part("M 42 74 V 22 L 84 12 V 66 H 78 V 30 L 48 38 V 74 Z", 0x9B5DE5, tint = true),
        )),
        Sticker("pin", "Lokasi", StickerCategory.FUN, listOf(
            part(
                "M 50 96 C 50 96 16 58 16 38 C 16 18 31 6 50 6 C 69 6 84 18 84 38 C 84 58 50 96 50 96 Z",
                0xE63946, tint = true,
            ),
            part("O 50 38 14", 0xFFFFFF),
        )),
        // ---- Label -------------------------------------------------------------------------
        Sticker("bubble", "Balon kata", StickerCategory.LABEL, listOf(
            part("R 6 10 88 60 16", 0xFFFFFF, tint = true),
            part("M 26 66 L 20 92 L 52 66 Z", 0xFFFFFF, tint = true),
        )),
        Sticker("ribbon", "Pita", StickerCategory.LABEL, listOf(
            part("M 4 36 H 26 V 80 H 4 L 14 58 Z", 0xB5222F, tint = true, shade = 0.72f),
            part("M 96 36 H 74 V 80 H 96 L 86 58 Z", 0xB5222F, tint = true, shade = 0.72f),
            part("R 18 22 64 44 3", 0xE63946, tint = true),
        )),
        Sticker("tag", "Label harga", StickerCategory.LABEL, listOf(
            part(
                "M 8 50 L 36 16 H 90 Q 95 16 95 21 V 79 Q 95 84 90 84 H 36 Z O 30 50 6",
                0xFF9F1C, tint = true, evenOdd = true,
            ),
        )),
    )
}
