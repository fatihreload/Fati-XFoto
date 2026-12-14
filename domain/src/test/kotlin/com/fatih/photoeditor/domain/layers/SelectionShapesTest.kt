package com.fatih.photoeditor.domain.layers

import com.fatih.photoeditor.domain.model.MaskPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class SelectionShapesTest {

    private fun p(x: Float, y: Float) = MaskPoint(x, y)

    @Test
    fun aRectangleHasFourCornersWhicheverWayItIsDragged() {
        val a = SelectionShapes.rectangle(0.2f, 0.3f, 0.6f, 0.9f)
        val b = SelectionShapes.rectangle(0.6f, 0.9f, 0.2f, 0.3f)
        assertEquals(a, b)
        assertEquals(listOf(p(0.2f, 0.3f), p(0.6f, 0.3f), p(0.6f, 0.9f), p(0.2f, 0.9f)), a)
    }

    @Test
    fun anEllipseTouchesTheMiddleOfEachSideOfItsBox() {
        val e = SelectionShapes.ellipse(0.1f, 0.2f, 0.7f, 0.6f)
        assertEquals(SelectionShapes.ELLIPSE_CORNERS, e.size)
        assertEquals(0.1f, e.minOf { it.x }, 1e-4f)
        assertEquals(0.7f, e.maxOf { it.x }, 1e-4f)
        assertEquals(0.2f, e.minOf { it.y }, 1e-3f)
        assertEquals(0.6f, e.maxOf { it.y }, 1e-3f)
        assertTrue(e.all { it.isValid })
    }

    @Test
    fun aBoxThatIsTooSmallIsNotASelection() {
        assertFalse(SelectionShapes.isUsable(SelectionShapes.rectangle(0.5f, 0.5f, 0.501f, 0.7f)))
        assertFalse(SelectionShapes.isUsable(listOf(p(0.1f, 0.1f), p(0.2f, 0.2f))))
        assertTrue(SelectionShapes.isUsable(SelectionShapes.rectangle(0.1f, 0.1f, 0.3f, 0.2f)))
    }

    @Test
    fun aStraightLineKeepsOnlyItsEnds() {
        val line = List(200) { p(it / 199f, 0.5f) }
        val s = PointSimplifier.simplify(line, 100f, 100f, 0.002f, 160)
        assertEquals(listOf(line.first(), line.last()), s)
    }

    @Test
    fun aCornerIsKept() {
        val path = List(50) { p(it / 100f, 0.2f) } + List(50) { p(0.49f, 0.2f + it / 100f) }
        val s = PointSimplifier.simplify(path, 100f, 100f, 0.005f, 160)
        assertEquals(3, s.size)
        assertEquals(p(0.49f, 0.2f), s[1])
    }

    @Test
    fun theLineNeverMovesMoreThanTheToleranceAllows() {
        val curve = List(400) { p(it / 399f, 0.5f + 0.3f * sin(it / 40f)) }
        val tolerance = 0.004f
        val s = PointSimplifier.simplify(curve, 100f, 100f, tolerance, 160)
        assertTrue(s.size in 3..160)
        // Every original point is within the tolerance of the simplified line.
        for (q in curve) {
            var best = Float.MAX_VALUE
            for (i in 0 until s.size - 1) best = minOf(best, distance(q, s[i], s[i + 1]))
            assertTrue("moved $best", best <= tolerance + 1e-4f)
        }
    }

    private fun distance(q: MaskPoint, a: MaskPoint, b: MaskPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((q.x - a.x) * dx + (q.y - a.y) * dy) / len2).coerceIn(0f, 1f)
        val ex = q.x - (a.x + dx * t)
        val ey = q.y - (a.y + dy * t)
        return kotlin.math.sqrt(ex * ex + ey * ey)
    }

    @Test
    fun theLimitOnPointsAlwaysHolds() {
        val wiggly = List(3000) { p(0.5f + 0.4f * cos(it * 0.9f), 0.5f + 0.4f * sin(it * 1.3f)) }
        for (max in intArrayOf(2, 8, 64, 128, 160)) {
            val s = PointSimplifier.simplify(wiggly, 100f, 100f, 0f, max)
            assertTrue("$max gave ${s.size}", s.size <= max)
            assertTrue(s.size >= 2)
        }
    }

    @Test
    fun aLoopStaysALoopAndAvoidsTheClosingDuplicate() {
        val circle = List(300) { p(0.5f + 0.3f * cos(it * 2f * Math.PI.toFloat() / 300f), 0.5f + 0.3f * sin(it * 2f * Math.PI.toFloat() / 300f)) }
        val closedByHand = circle + circle.first()
        val s = PointSimplifier.simplify(closedByHand, 100f, 100f, 0.003f, 128, closed = true)
        assertTrue(s.size in 8..128)
        assertTrue(s.first() != s.last())
        // The loop is still round: every corner is on the circle.
        for (q in s) assertEquals(0.3f, kotlin.math.hypot(q.x - 0.5f, q.y - 0.5f), 1e-3f)
    }

    @Test
    fun theProportionsOfThePictureCountWhenMeasuring() {
        // On a picture four times as wide as tall, a bump of 0.01 in y is a quarter as big as 0.01 in x.
        val bump = listOf(p(0f, 0.5f), p(0.5f, 0.51f), p(1f, 0.5f))
        val wide = PointSimplifier.simplify(bump, 400f, 100f, 0.002f, 10)
        val tall = PointSimplifier.simplify(bump, 100f, 400f, 0.002f, 10)
        // Measured in the long side: wide: 0.01 * 100 / 400 = 0.0025 > 0.002 kept; the other way 0.01 stays 0.01.
        assertEquals(3, wide.size)
        assertEquals(3, tall.size)
        val flat = PointSimplifier.simplify(bump, 400f, 100f, 0.01f, 10)
        assertEquals(2, flat.size)
    }

    @Test
    fun emptyAndTinyInputsAreFine() {
        assertTrue(PointSimplifier.simplify(emptyList(), 10f, 10f, 0.01f, 10).isEmpty())
        assertEquals(1, PointSimplifier.simplify(listOf(p(0.3f, 0.3f), p(0.3f, 0.3f)), 10f, 10f, 0.01f, 10).size)
        val two = listOf(p(0.1f, 0.1f), p(0.9f, 0.9f))
        assertEquals(two, PointSimplifier.simplify(two, 10f, 10f, 0.01f, 10))
        // Points that are not numbers are dropped.
        val withNan = listOf(p(0.1f, 0.1f), p(Float.NaN, 0.2f), p(0.9f, 0.9f))
        assertEquals(two, PointSimplifier.simplify(withNan, 10f, 10f, 0.01f, 10))
        assertTrue(abs(1f) == 1f)
    }
}
