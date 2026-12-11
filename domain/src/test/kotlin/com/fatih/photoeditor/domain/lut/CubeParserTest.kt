package com.fatih.photoeditor.domain.lut

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CubeParserTest {

    private fun sample(lut: Lut3D, r: Float, g: Float, b: Float): FloatArray {
        val out = FloatArray(3)
        lut.sample(r, g, b, out)
        return out
    }

    private fun assertColour(expected: FloatArray, actual: FloatArray, delta: Float = 1e-4f) {
        for (c in 0..2) assertEquals("channel $c", expected[c], actual[c], delta)
    }

    private fun failure(text: String): String {
        try {
            CubeParser.parse(text)
        } catch (e: LutFormatException) {
            return e.message ?: ""
        }
        fail("should have been rejected")
        return ""
    }

    /** Red changes fastest, then green, then blue. This table outputs (g, b, r) of its input. */
    private val rotating = """
        # a table that rotates the channels
        TITLE "Rotate"
        LUT_3D_SIZE 2
        0 0 0
        0 0 1
        1 0 0
        1 0 1
        0 1 0
        0 1 1
        1 1 0
        1 1 1
    """.trimIndent()

    @Test
    fun dataIsReadWithRedChangingFastest() {
        val parsed = CubeParser.parse(rotating)
        assertEquals("Rotate", parsed.title)
        assertEquals(2, parsed.lut.size)
        // Output is (g, b, r) of the input, so a pure red input comes out as pure blue.
        assertColour(floatArrayOf(0f, 0f, 1f), sample(parsed.lut, 1f, 0f, 0f))
        assertColour(floatArrayOf(1f, 0f, 0f), sample(parsed.lut, 0f, 1f, 0f))
        assertColour(floatArrayOf(0f, 1f, 0f), sample(parsed.lut, 0f, 0f, 1f))
        // Trilinear in between.
        assertColour(floatArrayOf(0.6f, 0.9f, 0.3f), sample(parsed.lut, 0.3f, 0.6f, 0.9f))
    }

    @Test
    fun anIdentityTableLeavesColoursAlone() {
        val size = 5
        val text = buildString {
            appendLine("LUT_3D_SIZE $size")
            for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
                appendLine("${r / 4f} ${g / 4f} ${b / 4f}")
            }
        }
        val lut = CubeParser.parse(text).lut
        assertNull(CubeParser.parse(text).title)
        assertColour(floatArrayOf(0.12f, 0.77f, 0.41f), sample(lut, 0.12f, 0.77f, 0.41f))
    }

    @Test
    fun windowsLineEndingsAndOddSpacingAreFine() {
        val text = rotating.replace("\n", "\r\n").replace("0 0 1", "  0\t0   1  ")
        assertEquals(2, CubeParser.parse(text).lut.size)
    }

    @Test
    fun theInputDomainIsHonoured() {
        val text = "LUT_3D_SIZE 2\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 2 2 2\n" +
            "0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1"
        val lut = CubeParser.parse(text).lut
        // An input of 1.0 is half way through a 0..2 domain.
        assertColour(floatArrayOf(0.5f, 0.5f, 0.5f), sample(lut, 1f, 1f, 1f))
        // Beyond the domain the edge colour is held.
        assertColour(floatArrayOf(1f, 1f, 1f), sample(lut, 5f, 5f, 5f))
    }

    @Test
    fun aOneDimensionalTableBecomesAnEquivalentGrid() {
        val invert = CubeParser.parse("LUT_1D_SIZE 2\n1 1 1\n0 0 0").lut
        assertColour(floatArrayOf(0.75f, 0.5f, 0.0f), sample(invert, 0.25f, 0.5f, 1f), 1e-3f)
        val mixed = CubeParser.parse("LUT_1D_SIZE 3\n0 0 0\n0.9 0.5 0.1\n1 1 1").lut
        assertColour(floatArrayOf(0.9f, 0.5f, 0.1f), sample(mixed, 0.5f, 0.5f, 0.5f), 1e-3f)
    }

    @Test
    fun unknownKeywordsAreIgnored() {
        val text = "LUT_3D_INPUT_RANGE 0.0 1.0\nSOMETHING_NEW 1 2 3\n" + rotating
        assertEquals(2, CubeParser.parse(text).lut.size)
    }

    @Test
    fun brokenFilesAreRejectedWithAReadableReason() {
        assertTrue(failure("").contains("LUT_3D_SIZE"))
        assertTrue(failure("TITLE \"x\"\n0 0 0").contains("sebelum"))
        assertTrue(failure("LUT_3D_SIZE 2\n0 0 0\n1 1 1").contains("kurang"))
        assertTrue(failure(rotating + "\n0 0 0").contains("lebih"))
        assertTrue(failure("LUT_3D_SIZE 2\n0 0\n").contains("tiga"))
        assertTrue(failure("LUT_3D_SIZE 2\na b c\n").isNotEmpty())
        assertTrue(failure(rotating.replace("1 1 1", "1 1 abc")).contains("abc"))
        assertTrue(failure(rotating.replace("1 1 1", "1 1 NaN")).isNotEmpty())
        assertTrue(failure("LUT_3D_SIZE 1\n0 0 0").contains("2 sampai"))
        assertTrue(failure("LUT_3D_SIZE 66\n").contains("65"))
        assertTrue(failure("LUT_3D_SIZE x\n").isNotEmpty())
        assertTrue(failure("LUT_1D_SIZE 2\nLUT_3D_SIZE 2\n").contains("1D dan 3D"))
        assertTrue(failure(rotating.replace("LUT_3D_SIZE 2", "LUT_3D_SIZE 2\nDOMAIN_MAX 0 0 0")).contains("DOMAIN"))
    }

    @Test
    fun theLargestSupportedGridIsAccepted() {
        val size = 65
        val text = buildString {
            appendLine("LUT_3D_SIZE $size")
            repeat(size * size * size) { appendLine("0.5 0.5 0.5") }
        }
        assertEquals(size, CubeParser.parse(text).lut.size)
    }
}
