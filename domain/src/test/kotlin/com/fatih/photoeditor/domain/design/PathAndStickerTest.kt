package com.fatih.photoeditor.domain.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PathAndStickerTest {

    @Test
    fun thePathLanguageReadsEveryCommand() {
        val path = PathParser.parse("M 0 0 L 10 0 H 20 V 5 Q 1 2 3 4 C 1 2 3 4 5 6 Z")!!
        assertEquals(
            listOf(PathData.MOVE, PathData.LINE, PathData.LINE, PathData.LINE, PathData.QUAD, PathData.CUBIC, PathData.CLOSE),
            path.verbs.toList(),
        )
        // H and V keep the other coordinate.
        assertEquals(listOf(0f, 0f, 10f, 0f, 20f, 0f, 20f, 5f), path.coords.take(8))
        assertEquals(2 + 2 + 2 + 2 + 4 + 6, path.coords.size)
    }

    @Test
    fun shapesInThePathLanguageAreClosedOutlines() {
        for (text in listOf("O 5 5 3", "E 5 5 3 2", "R 0 0 10 10 2")) {
            val path = PathParser.parse(text)!!
            assertEquals(PathData.CLOSE, path.verbs.last())
            val b = path.bounds()!!
            assertTrue(b[0] >= -0.01f && b[2] <= 10.01f)
        }
        val circle = PathParser.parse("O 50 50 10")!!.bounds()!!
        assertEquals(40f, circle[0], 0.01f)
        assertEquals(60f, circle[2], 0.01f)
    }

    @Test
    fun badPathTextIsRefusedNotGuessed() {
        for (text in listOf("", "   ", "L 1 1", "M 1", "M 1 x", "M 0 0 X 1 1", "M 0 0 LL 1 1", "H 5", "M 0 0 Q 1 2 3", "O 5 5 0", "E 5 5 0 1", "R 0 0 0 5 1", "M NaN 0")) {
            assertNull("for: '$text'", PathParser.parse(text))
        }
    }

    @Test
    fun aTransformedPathMovesAndScalesEveryPoint() {
        val path = PathParser.parse("M 1 2 L 3 4")!!.transformed(2f, 10f, 100f, 1000f)
        assertEquals(listOf(102f, 1020f, 106f, 1040f), path.coords.toList())
    }

    @Test
    fun theBuilderKeepsEvenOddAndGrows() {
        val b = PathBuilder()
        repeat(100) { b.rect(it.toFloat(), 0f, it + 1f, 1f) }
        val path = b.build(evenOdd = true)
        assertTrue(path.evenOdd)
        assertEquals(500, path.verbs.size)
        assertEquals(800, path.coords.size)
        assertTrue(PathBuilder().build().isEmpty)
        assertNull(PathBuilder().build().bounds())
    }

    @Test
    fun aRoundRectWithNoRoomForCornersIsAPlainRectangle() {
        assertEquals(5, PathBuilder().roundRect(0f, 0f, 10f, 10f, 0f).build().verbs.size)
        // The radius is limited to half the shorter side.
        val pill = PathBuilder().roundRect(0f, 0f, 100f, 10f, 500f).build().bounds()!!
        assertEquals(0f, pill[0], 0f)
        assertEquals(100f, pill[2], 0f)
    }

    // ---- the sticker catalog -------------------------------------------------------------

    @Test
    fun theCatalogHasUniqueIdsAndEveryCategoryHasStickers() {
        val all = StickerCatalog.all
        assertTrue("the expanded sticker library should contain at least 45 stickers", all.size >= 45)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        for (category in StickerCategory.entries) assertTrue("$category", StickerCatalog.inCategory(category).isNotEmpty())
        assertTrue(all.all { it.id.matches(Regex("[a-z0-9_]{1,24}")) && it.name.isNotBlank() && it.parts.isNotEmpty() })
        assertNotNull(StickerCatalog.find("star"))
        for (id in listOf("pizza", "coffee", "gift", "confetti", "plane", "camera", "chat", "play", "rose", "envelopeheart")) {
            assertNotNull("missing sticker: $id", StickerCatalog.find(id))
        }
        assertNull(StickerCatalog.find("nope"))
    }

    @Test
    fun everyStickerStaysInsideItsBox() {
        for (sticker in StickerCatalog.all) {
            for (part in sticker.parts) {
                val b = part.path.bounds()!!
                assertTrue("${sticker.id}: ${b.toList()}", b[0] >= -0.5f && b[1] >= -0.5f && b[2] <= 100.5f && b[3] <= 100.5f)
                assertEquals(0xFF, part.color ushr 24)
            }
        }
    }

    @Test
    fun aTintChangesTheColourOfStickersThatAllowIt() {
        val fixed = StickerCatalog.all.filterNot { it.isTintable }.map { it.id }
        assertEquals("only the rainbow keeps its own colours", listOf("rainbow"), fixed)
        val star = StickerCatalog.find("star")!!.parts.single()
        assertFalse(star.colorFor(null) == star.colorFor(0xFF123456.toInt()))
        assertEquals(0xFF123456.toInt(), star.colorFor(0xFF123456.toInt()))
    }
}
