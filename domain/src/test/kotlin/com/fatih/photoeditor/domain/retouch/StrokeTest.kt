package com.fatih.photoeditor.domain.retouch

import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

class StrokeTest {

    // ---- chunker --------------------------------------------------------------------------

    private fun extent(piece: List<RetouchPoint>, w: Int, h: Int): Float {
        val long = max(w, h).toFloat()
        val xs = piece.map { it.x * w / long }
        val ys = piece.map { it.y * h / long }
        return max(xs.max() - xs.min(), ys.max() - ys.min())
    }

    @Test
    fun aSinglePointIsOnePiece() {
        val pieces = StrokeChunker.chunks(listOf(RetouchPoint(0.5f, 0.5f)), 400, 300, 0.05f)
        assertEquals(1, pieces.size)
        assertEquals(1, pieces[0].size)
    }

    @Test
    fun noPointsGiveNoPieces() {
        assertTrue(StrokeChunker.chunks(emptyList(), 400, 300, 0.05f).isEmpty())
    }

    @Test
    fun aShortStrokeStaysWhole() {
        val points = listOf(RetouchPoint(0.5f, 0.5f), RetouchPoint(0.52f, 0.51f), RetouchPoint(0.54f, 0.5f))
        assertEquals(listOf(points), StrokeChunker.chunks(points, 400, 300, 0.02f))
    }

    @Test
    fun aLongStrokeIsCutIntoSmallPiecesThatKeepTheStrokeInOnePiece() {
        val points = listOf(RetouchPoint(0.05f, 0.1f), RetouchPoint(0.95f, 0.9f))
        val pieces = StrokeChunker.chunks(points, 1200, 800, 0.03f)
        assertTrue(pieces.size > 3)
        val limit = StrokeChunker.extent(0.03f)
        for (piece in pieces) assertTrue("extent ${extent(piece, 1200, 800)} over $limit", extent(piece, 1200, 800) <= limit + 1e-4f)
        // neighbours share a point, the ends are the stroke's ends
        for (i in 1 until pieces.size) assertEquals(pieces[i - 1].last(), pieces[i].first())
        assertEquals(points.first(), pieces.first().first())
        assertEquals(points.last(), pieces.last().last())
    }

    @Test
    fun noPieceCoversMoreThanTheLimitEvenForALongJumpOnASquarePhoto() {
        val pieces = StrokeChunker.chunks(listOf(RetouchPoint(0f, 0f), RetouchPoint(1f, 0f)), 500, 500, 0.15f)
        val limit = StrokeChunker.extent(0.15f)
        assertTrue(pieces.size > 5)
        for (piece in pieces) assertTrue(extent(piece, 500, 500) <= limit + 1e-4f)
    }

    @Test
    fun theCutsDoNotDependOnThePixelSize() {
        val points = listOf(RetouchPoint(0.1f, 0.2f), RetouchPoint(0.6f, 0.4f), RetouchPoint(0.9f, 0.9f))
        assertEquals(
            StrokeChunker.chunks(points, 400, 300, 0.03f),
            StrokeChunker.chunks(points, 4000, 3000, 0.03f),
        )
    }

    @Test
    fun theLimitShrinksForBiggerBrushesButNeverBelowAFloor() {
        assertTrue(StrokeChunker.extent(0.01f) > StrokeChunker.extent(0.1f))
        assertTrue(StrokeChunker.extent(0.15f) >= 0.03f)
    }

    // ---- simplifier -----------------------------------------------------------------------

    @Test
    fun aStraightLineKeepsOnlyItsEnds() {
        val line = List(500) { RetouchPoint(0.1f + 0.8f * it / 499f, 0.5f) }
        val out = StrokeSimplifier.simplify(line, 0.03f, 400, 300)
        assertEquals(listOf(line.first(), line.last()), out)
    }

    @Test
    fun aSinglePointAndEmptyInputPassThrough() {
        assertEquals(emptyList<RetouchPoint>(), StrokeSimplifier.simplify(emptyList(), 0.03f, 400, 300))
        val p = RetouchPoint(0.5f, 0.5f)
        assertEquals(listOf(p), StrokeSimplifier.simplify(listOf(p), 0.03f, 400, 300))
        assertEquals(listOf(p), StrokeSimplifier.simplify(listOf(p, p, p), 0.03f, 400, 300))
    }

    @Test
    fun aWigglyStrokeIsReducedToTheLimitAndStaysCloseToTheOriginal() {
        val random = Random(3)
        var x = 0.5f
        var y = 0.5f
        val path = List(3000) {
            x = (x + (random.nextFloat() - 0.5f) * 0.02f).coerceIn(0.05f, 0.95f)
            y = (y + (random.nextFloat() - 0.5f) * 0.02f).coerceIn(0.05f, 0.95f)
            RetouchPoint(x, y)
        }
        val out = StrokeSimplifier.simplify(path, 0.02f, 400, 300)
        assertTrue("${out.size} points", out.size in 2..RetouchOp.MAX_POINTS)
        assertEquals(path.first(), out.first())
        assertEquals(path.last(), out.last())
        RetouchOp.create(com.fatih.photoeditor.domain.model.RetouchTool.SMOOTH, out, 0.02f, 50) // valid
    }

    @Test
    fun aCircleKeepsItsShape() {
        val circle = List(1000) {
            val a = 2 * PI * it / 999
            RetouchPoint((0.5 + 0.3 * cos(a)).toFloat(), (0.5 + 0.3 * sin(a)).toFloat())
        }
        val radius = 0.02f
        val out = StrokeSimplifier.simplify(circle, radius, 300, 300)
        assertTrue(out.size in 8..RetouchOp.MAX_POINTS)
        // every original point is within a fraction of the brush from the simplified line
        for (p in circle) {
            var best = Float.MAX_VALUE
            for (i in 0 until out.size - 1) best = minOf(best, distance(p, out[i], out[i + 1]))
            assertTrue("deviation $best", best <= radius * 0.35f)
        }
    }

    @Test
    fun pointsThatDidNotMoveAreDropped() {
        val a = RetouchPoint(0.2f, 0.2f)
        val b = RetouchPoint(0.6f, 0.6f)
        val out = StrokeSimplifier.simplify(List(50) { a } + List(50) { b }, 0.03f, 300, 300)
        assertEquals(listOf(a, b), out)
    }

    @Test
    fun invalidPointsAreIgnored() {
        val out = StrokeSimplifier.simplify(
            listOf(RetouchPoint(0.2f, 0.2f), RetouchPoint(Float.NaN, 0.5f), RetouchPoint(2f, 0.5f), RetouchPoint(0.6f, 0.6f)),
            0.03f, 300, 300,
        )
        assertEquals(listOf(RetouchPoint(0.2f, 0.2f), RetouchPoint(0.6f, 0.6f)), out)
    }

    private fun distance(p: RetouchPoint, a: RetouchPoint, b: RetouchPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        val t = if (len2 > 0f) (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f) else 0f
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }
}
