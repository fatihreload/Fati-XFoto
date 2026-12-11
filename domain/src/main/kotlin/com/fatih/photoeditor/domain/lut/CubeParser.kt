package com.fatih.photoeditor.domain.lut

/** The file is not a usable `.cube` table; [message] says why (shown to the user). */
class LutFormatException(message: String) : Exception(message)

class ParsedLut(val title: String?, val lut: Lut3D)

/**
 * Reads Adobe/Resolve `.cube` files: `LUT_3D_SIZE` tables and `LUT_1D_SIZE` tables
 * (a 1D table is turned into an equivalent 3D grid). Comments, `TITLE`, `DOMAIN_MIN`,
 * `DOMAIN_MAX` and the `*_INPUT_RANGE` lines are understood; anything unknown is ignored.
 */
object CubeParser {

    const val MAX_1D_SIZE = 4096
    private const val GRID_FOR_1D = 33

    fun parse(text: String): ParsedLut {
        var title: String? = null
        var size3 = 0
        var size1 = 0
        var domainMin = floatArrayOf(0f, 0f, 0f)
        var domainMax = floatArrayOf(1f, 1f, 1f)
        var values = FloatArray(0)
        var filled = 0
        var lineNumber = 0

        for (raw in text.lineSequence()) {
            lineNumber++
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith('#')) continue
            val first = line[0]
            if (first.isLetter()) {
                val parts = line.split(WHITESPACE).filter { it.isNotEmpty() }
                when (parts[0].uppercase()) {
                    "TITLE" -> title = line.substring(parts[0].length).trim().trim('"').ifEmpty { null }
                    "LUT_3D_SIZE" -> size3 = sizeOf(parts, lineNumber)
                    "LUT_1D_SIZE" -> size1 = sizeOf(parts, lineNumber)
                    "DOMAIN_MIN" -> domainMin = triple(parts, lineNumber)
                    "DOMAIN_MAX" -> domainMax = triple(parts, lineNumber)
                    "LUT_1D_INPUT_RANGE", "LUT_3D_INPUT_RANGE" -> {
                        if (parts.size != 3) fail("Baris $lineNumber: rentang input tidak valid")
                        val lo = number(parts[1], lineNumber)
                        val hi = number(parts[2], lineNumber)
                        domainMin = floatArrayOf(lo, lo, lo)
                        domainMax = floatArrayOf(hi, hi, hi)
                    }
                }
                if (size3 > 0 && size1 > 0) fail("File berisi tabel 1D dan 3D sekaligus; format ini belum didukung")
                if (size3 != 0 || size1 != 0) {
                    val expected = if (size3 > 0) size3 * size3 * size3 * 3 else size1 * 3
                    if (values.size != expected) values = FloatArray(expected)
                }
                continue
            }
            val expected = values.size
            if (expected == 0) fail("Baris $lineNumber: data muncul sebelum LUT_3D_SIZE")
            val parts = line.split(WHITESPACE).filter { it.isNotEmpty() }
            if (parts.size != 3) fail("Baris $lineNumber: harus berisi tiga angka")
            if (filled + 3 > expected) fail("Data lebih banyak dari ukuran yang dinyatakan")
            for (part in parts) values[filled++] = number(part, lineNumber)
        }

        if (size3 == 0 && size1 == 0) fail("LUT_3D_SIZE atau LUT_1D_SIZE tidak ditemukan")
        if (filled != values.size) {
            fail("Data kurang: ditemukan ${filled / 3} baris, seharusnya ${values.size / 3}")
        }
        for (c in 0..2) if (!(domainMax[c] > domainMin[c])) fail("DOMAIN_MIN/DOMAIN_MAX tidak valid")

        val lut = if (size3 > 0) {
            Lut3D(size3, values, domainMin, domainMax)
        } else {
            expandOneDimensional(size1, values, domainMin, domainMax)
        }
        return ParsedLut(title, lut)
    }

    private fun sizeOf(parts: List<String>, line: Int): Int {
        val size = parts.getOrNull(1)?.toIntOrNull()
        val is3d = parts[0].uppercase() == "LUT_3D_SIZE"
        val max = if (is3d) Lut3D.MAX_SIZE else MAX_1D_SIZE
        if (parts.size != 2 || size == null || size < 2 || size > max) {
            fail("Baris $line: ukuran tabel harus 2 sampai $max")
        }
        return size
    }

    private fun triple(parts: List<String>, line: Int): FloatArray {
        if (parts.size != 4) fail("Baris $line: harus berisi tiga angka")
        return FloatArray(3) { number(parts[it + 1], line) }
    }

    private fun number(text: String, line: Int): Float {
        val value = text.toFloatOrNull()
        if (value == null || value.isNaN() || value.isInfinite()) fail("Baris $line: '$text' bukan angka")
        return value
    }

    /** A 1D table maps each channel on its own, which a 3D grid can hold exactly at its nodes. */
    private fun expandOneDimensional(size: Int, values: FloatArray, min: FloatArray, max: FloatArray): Lut3D {
        fun channel(c: Int, t: Float): Float {
            val position = t * (size - 1)
            val i = minOf(position.toInt(), size - 2)
            val f = position - i
            return values[i * 3 + c] + (values[(i + 1) * 3 + c] - values[i * 3 + c]) * f
        }
        val lut = Lut3D.build(GRID_FOR_1D) { r, g, b, out ->
            out[0] = channel(0, r)
            out[1] = channel(1, g)
            out[2] = channel(2, b)
        }
        return Lut3D(lut.size, lut.data, min, max)
    }

    private fun fail(message: String): Nothing = throw LutFormatException(message)

    private val WHITESPACE = Regex("\\s+")
}
