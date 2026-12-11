package com.fatih.photoeditor.domain.adjust

import com.fatih.photoeditor.domain.model.Curve
import com.fatih.photoeditor.domain.model.CurvePoint
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CurveMathTest {

    @Test
    fun theIdentityCurveGivesTheIdentityTable() {
        assertArrayEquals(IntArray(256) { it }, CurveMath.table(Curve.Identity))
    }

    @Test
    fun theCurvePassesThroughItsPoints() {
        val curve = Curve(listOf(CurvePoint(0, 0), CurvePoint(502, 700), CurvePoint(1000, 1000)))
        val table = CurveMath.table(curve)
        // Level 128 is x = 0.502.
        assertEquals(179.0, table[128].toDouble(), 1.0)
        assertEquals(0, table[0])
        assertEquals(255, table[255])
    }

    @Test
    fun liftedBlacksAndDimmedWhitesMoveTheEnds() {
        val table = CurveMath.table(Curve(listOf(CurvePoint(0, 200), CurvePoint(1000, 800))))
        assertEquals(51, table[0])
        assertEquals(204, table[255])
    }

    @Test
    fun aRisingCurveNeverDipsOrOvershoots() {
        val random = Random(7)
        repeat(500) {
            var curve = Curve.Identity
            repeat(random.nextInt(1, 8)) { curve = curve.insert(random.nextInt(0, 1001), random.nextInt(0, 1001)) }
            // Make the data itself rise, so a monotone curve is the right answer.
            val ys = curve.points.map { it.y }.sorted()
            val rising = Curve(curve.points.mapIndexed { i, p -> CurvePoint(p.x, ys[i]) })
            val table = CurveMath.table(rising)
            for (i in 1..255) {
                assertTrue("$rising at $i", table[i] >= table[i - 1])
            }
            assertTrue(table.all { it in 0..255 })
            assertTrue(table.all { it in table.first()..table.last() })
        }
    }

    @Test
    fun aFlatSegmentStaysFlat() {
        val curve = Curve(listOf(CurvePoint(0, 0), CurvePoint(300, 500), CurvePoint(600, 500), CurvePoint(1000, 1000)))
        val table = CurveMath.table(curve)
        for (level in 80..150) assertEquals(128.0, table[level].toDouble(), 2.0)
    }

    @Test
    fun anInvertedCurveInvertsTheTable() {
        val table = CurveMath.table(Curve(listOf(CurvePoint(0, 1000), CurvePoint(1000, 0))))
        assertEquals(255, table[0])
        assertEquals(0, table[255])
        for (i in 1..255) assertTrue(table[i] <= table[i - 1])
    }

    @Test
    fun chainingAppliesTheFirstTableThenTheSecond() {
        val first = IntArray(256) { 255 - it }
        val second = IntArray(256) { it / 2 }
        val both = CurveMath.chain(first, second)
        assertEquals(second[first[10]], both[10])
        assertEquals(127, both[0])
    }

    @Test
    fun valueAtReadsTheCurve() {
        assertEquals(500.0, CurveMath.valueAt(Curve.Identity, 500).toDouble(), 3.0)
        val lifted = Curve(listOf(CurvePoint(0, 200), CurvePoint(1000, 1000)))
        assertEquals(200.0, CurveMath.valueAt(lifted, 0).toDouble(), 3.0)
        assertEquals(1000, CurveMath.valueAt(lifted, 5000))
    }

    @Test
    fun touchingAPointTakesThatPoint() {
        val curve = Curve.Identity.insert(500, 700)
        val grab = CurveMath.grab(curve, 520, 690)
        assertNotNull(grab)
        assertSame(curve, grab!!.curve)
        assertEquals(1, grab.index)
    }

    @Test
    fun touchingTheLineMakesANewPointOnIt() {
        val grab = CurveMath.grab(Curve.Identity, 500, 480)!!
        assertEquals(3, grab.curve.points.size)
        assertEquals(1, grab.index)
        assertEquals(500, grab.curve.points[1].x)
        assertEquals(500.0, grab.curve.points[1].y.toDouble(), 4.0)
    }

    @Test
    fun touchingEmptySpaceTakesNothing() {
        assertNull(CurveMath.grab(Curve.Identity, 200, 800))
        assertNull(CurveMath.grab(Curve.Identity, 900, 100))
    }

    @Test
    fun aFullCurveDoesNotGrowWhenTheLineIsTouched() {
        var full = Curve.Identity
        for (x in listOf(90, 180, 270, 360, 450, 540, 630, 720, 810, 900)) full = full.insert(x, x)
        assertNull(CurveMath.grab(full, 495, 495, pointRadius = 5))
    }
}
