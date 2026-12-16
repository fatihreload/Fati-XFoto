package com.fatih.photoeditor.domain.design

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class StickerCategory(val label: String) {
    BASIC("Dasar"), NATURE("Alam"), FUN("Seru"), LABEL("Label"),
    FOOD("Makanan"), CELEBRATION("Perayaan"), TRAVEL("Perjalanan"), SOCIAL("Media Sosial"), LOVE("Romantis"),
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
        // ---- Makanan -----------------------------------------------------------------------
        Sticker("pizza", "Pizza", StickerCategory.FOOD, listOf(
            part("M 12 12 L 88 88 L 8 82 Z", 0xF4A261, tint = true),
            part("M 12 12 L 88 88 L 8 82 Z", 0xE9C46A, tint = true, shade = 0.8f),
            part("O 34 42 5", 0xE63946, tint = true), part("O 56 64 5", 0xE63946, tint = true), part("O 22 72 4", 0xE63946, tint = true),
        )),
        Sticker("coffee", "Kopi", StickerCategory.FOOD, listOf(
            part("R 16 28 62 58 9", 0xB5653B, tint = true),
            part("M 78 40 C 98 34 98 68 78 66", 0xB5653B, tint = true),
            part("M 24 20 Q 18 10 28 4 M 48 20 Q 42 10 52 4 M 68 20 Q 62 10 72 4", 0xFFFFFF, tint = true),
            part("R 22 34 50 8 4", 0xF4D6B0, tint = true),
        )),
        Sticker("cake", "Kue", StickerCategory.FOOD, listOf(
            part("R 10 42 80 48 8", 0xF4A6B8, tint = true),
            part("M 10 42 Q 30 54 50 42 Q 70 30 90 42 L 90 54 Q 70 42 50 54 Q 30 66 10 54 Z", 0xFFFFFF, tint = true),
            part("R 18 62 64 24 4", 0xE9A23B, tint = true),
            part("R 46 16 8 24 3", 0xF4D35E, tint = true), part("O 50 12 5", 0xFF6B35, tint = true),
        )),
        Sticker("icecream", "Es krim", StickerCategory.FOOD, listOf(
            part("M 22 52 L 78 52 L 52 96 Z", 0xD9A066, tint = true),
            part("O 50 38 29", 0xFF8FAB, tint = true), part("O 34 28 17", 0xBDE0FE, tint = true),
            part("O 65 28 17", 0xFFD6A5, tint = true),
        )),
        // ---- Perayaan ----------------------------------------------------------------------
        Sticker("gift", "Hadiah", StickerCategory.CELEBRATION, listOf(
            part("R 12 38 76 56 5", 0xE63946, tint = true),
            part("R 8 28 84 16 4", 0xFFB703, tint = true),
            part("R 44 28 12 66 3", 0xFFB703, tint = true),
            part("M 50 28 C 10 28 20 0 40 8 Q 52 14 50 28 M 50 28 C 90 28 80 0 60 8 Q 48 14 50 28", 0xFFB703, tint = true),
        )),
        Sticker("confetti", "Konfeti", StickerCategory.CELEBRATION, listOf(
            part("R 12 12 10 26 3 M 68 8 L 82 18 L 76 26 L 62 16 Z M 20 70 L 32 64 L 38 76 L 26 82 Z M 72 64 L 88 72 L 82 86 L 66 78 Z M 42 38 L 56 32 L 62 46 L 48 52 Z", 0xFF6B6B, tint = true),
            part("O 48 12 5 O 16 48 6 O 86 42 5 O 52 88 6", 0xFFB703, tint = true),
        )),
        Sticker("partyhat", "Topi pesta", StickerCategory.CELEBRATION, listOf(
            part("M 50 6 L 12 88 Q 50 72 88 88 Z", 0x9B5DE5, tint = true),
            part("M 12 88 Q 50 72 88 88", 0xFFD166, tint = true),
            part("O 50 8 8", 0xFF6B6B, tint = true),
            part("M 38 46 L 62 46 L 56 58 L 44 58 Z", 0xFFFFFF, tint = true),
        )),
        Sticker("medal", "Medali", StickerCategory.CELEBRATION, listOf(
            part("M 24 6 H 44 L 50 52 L 32 42 Z M 56 6 H 76 L 68 42 L 50 52 Z", 0x3A86FF, tint = true),
            part("O 50 64 29", 0xFFB703, tint = true),
            part(star(50f, 64f, 19f, 8f, 5), 0xFFFFFF, tint = true),
        )),
        // ---- Perjalanan --------------------------------------------------------------------
        Sticker("plane", "Pesawat", StickerCategory.TRAVEL, listOf(
            part("M 6 54 L 42 44 L 48 8 Q 50 0 56 8 L 60 42 L 94 54 Q 98 58 92 62 L 60 60 L 56 88 L 68 96 L 64 100 L 50 94 L 36 100 L 32 96 L 44 88 L 40 60 L 8 62 Q 2 60 6 54 Z", 0x3A86FF, tint = true),
        )),
        Sticker("suitcase", "Koper", StickerCategory.TRAVEL, listOf(
            part("R 12 30 76 62 8", 0xD97736, tint = true),
            part("R 34 14 32 18 5", 0xD97736, tint = true),
            part("R 44 38 12 44 3", 0xF4D6B0, tint = true),
            part("R 18 88 12 6 2 R 70 88 12 6 2", 0x6B4226, tint = true),
        )),
        Sticker("camera", "Kamera", StickerCategory.TRAVEL, listOf(
            part("R 8 28 84 58 9", 0x455A64, tint = true),
            part("R 28 16 30 16 4", 0x455A64, tint = true),
            part("O 52 56 23", 0xBDE0FE, tint = true),
            part("O 52 56 13", 0x3A86FF, tint = true),
            part("O 78 40 5", 0xFFD166, tint = true),
        )),
        Sticker("compass", "Kompas", StickerCategory.TRAVEL, listOf(
            part("O 50 50 45", 0xF4F1DE, tint = true),
            part("M 50 10 L 64 52 L 50 44 L 36 52 Z", 0xE63946, tint = true),
            part("M 50 90 L 36 48 L 50 56 L 64 48 Z", 0x3A86FF, tint = true),
            part("O 50 50 5", 0x333333, tint = true),
        )),
        // ---- Media sosial ------------------------------------------------------------------
        Sticker("chat", "Pesan", StickerCategory.SOCIAL, listOf(
            part("R 8 14 84 62 16", 0x3A86FF, tint = true),
            part("M 26 72 L 18 94 L 48 72 Z", 0x3A86FF, tint = true),
            part("O 32 45 5 O 50 45 5 O 68 45 5", 0xFFFFFF, tint = true),
        )),
        Sticker("play", "Putar", StickerCategory.SOCIAL, listOf(
            part("O 50 50 46", 0xE63946, tint = true),
            part("M 40 25 L 76 50 L 40 75 Z", 0xFFFFFF, tint = true),
        )),
        Sticker("headphones", "Headphone", StickerCategory.SOCIAL, listOf(
            part("M 12 54 C 12 4 88 4 88 54 L 78 54 C 78 20 22 20 22 54 Z", 0x455A64, tint = true),
            part("R 8 48 20 34 7 R 72 48 20 34 7", 0x3A86FF, tint = true),
        )),
        Sticker("wifi", "Wi-Fi", StickerCategory.SOCIAL, listOf(
            part("M 8 36 Q 50 -2 92 36 L 82 48 Q 50 18 18 48 Z M 26 58 Q 50 36 74 58 L 64 70 Q 50 58 36 70 Z", 0x3A86FF, tint = true),
            part("O 50 84 8", 0x3A86FF, tint = true),
        )),
        // ---- Romantis -----------------------------------------------------------------------
        Sticker("rose", "Mawar", StickerCategory.LOVE, listOf(
            part("M 50 40 Q 8 12 34 4 Q 52 0 50 24 Q 68 0 82 18 Q 92 38 58 48 Q 88 52 72 72 Q 54 88 50 58 Q 38 88 18 72 Q 4 54 42 46 Q 12 42 20 22 Q 30 8 50 40 Z", 0xE63946, tint = true),
            part("M 50 54 L 48 96 L 54 96 L 54 54 Z", 0x2D6A4F, tint = true),
            part("M 50 76 Q 24 60 22 82 Q 38 94 50 80 Z", 0x52B788, tint = true),
        )),
        Sticker("envelopeheart", "Surat cinta", StickerCategory.LOVE, listOf(
            part("R 8 22 84 58 8", 0xF4A6B8, tint = true),
            part("M 8 28 L 50 60 L 92 28 L 92 80 L 8 80 Z", 0xFFFFFF, tint = true),
            part("M 50 54 C 40 44 28 34 28 26 C 28 12 44 10 50 22 C 56 10 72 12 72 26 C 72 34 60 44 50 54 Z", 0xE63946, tint = true),
        )),
        Sticker("ring", "Cincin", StickerCategory.LOVE, listOf(
            part("O 50 62 30", 0xFFD166, tint = true),
            part("O 50 62 18", 0xFFFFFF, tint = true),
            part("M 50 8 L 66 28 L 50 44 L 34 28 Z", 0x3A86FF, tint = true),
        )),
        Sticker("doubleheart", "Dua hati", StickerCategory.LOVE, listOf(
            part("M 34 84 C 26 76 6 62 6 42 C 6 28 16 20 28 20 C 36 20 42 24 46 32 C 50 24 56 20 64 20 C 76 20 86 28 86 42 C 86 62 66 76 58 84 Z", 0xE63946, tint = true),
            part("M 72 32 C 66 26 66 16 76 12 C 84 10 90 16 90 24 C 90 34 80 42 76 46 C 72 42 68 38 72 32 Z", 0xFF8FAB, tint = true),
        )),
    )
}
