package com.fatih.photoeditor.domain.geometry

import com.fatih.photoeditor.domain.model.CropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CropMathTest {

    private fun assertInside(rect: CropRect, message: String) {
        assertTrue("$message $rect", rect.isValid)
    }

    @Test
    fun freeDragStopsAtImageEdgesAndMinimumSize() {
        val start = CropRect(0.2f, 0.2f, 0.8f, 0.8f)
        val outward = CropMath.drag(start, CropHandle.TOP_LEFT, -5f, -5f, null)
        assertEquals(0f, outward.left, 1e-6f)
        assertEquals(0f, outward.top, 1e-6f)
        val inward = CropMath.drag(start, CropHandle.TOP_LEFT, 5f, 5f, null)
        assertEquals(CropMath.MIN_SIZE, inward.width, 1e-6f)
        assertEquals(CropMath.MIN_SIZE, inward.height, 1e-6f)
    }

    @Test
    fun moveKeepsSize() {
        val start = CropRect(0.2f, 0.2f, 0.6f, 0.5f)
        val moved = CropMath.drag(start, CropHandle.MOVE, 3f, -3f, null)
        assertEquals(start.width, moved.width, 1e-6f)
        assertEquals(start.height, moved.height, 1e-6f)
        assertEquals(1f, moved.right, 1e-6f)
        assertEquals(0f, moved.top, 1e-6f)
    }

    @Test
    fun largestCenteredTouchesTwoSides() {
        val wide = CropMath.largestCentered(2f)
        assertEquals(1f, wide.width, 1e-6f)
        assertEquals(0.25f, wide.top, 1e-6f)
        val tall = CropMath.largestCentered(0.5f)
        assertEquals(1f, tall.height, 1e-6f)
        assertEquals(0.25f, tall.left, 1e-6f)
    }

    @Test
    fun randomDragsNeverLeaveTheImageOrBreakTheRatio() {
        val random = Random(42)
        val ratios = listOf(null, 1f, 0.5625f, 1.7778f, 0.75f, 1.3333f, 0.42f, 2.37f)
        repeat(4000) {
            val ratio = ratios[random.nextInt(ratios.size)]
            var rect = if (ratio == null) CropRect.Full else CropMath.largestCentered(ratio)
            repeat(12) {
                val handle = CropHandle.entries[random.nextInt(CropHandle.entries.size)]
                val dx = random.nextFloat() * 2f - 1f
                val dy = random.nextFloat() * 2f - 1f
                rect = CropMath.drag(rect, handle, dx, dy, ratio)
                assertInside(rect, "handle=$handle dx=$dx dy=$dy ratio=$ratio")
                if (ratio != null) {
                    assertEquals("ratio after $handle", ratio, rect.width / rect.height, ratio * 0.01f)
                }
            }
        }
    }

    @Test
    fun hitTestFindsCornersEdgesAndInterior() {
        val rect = CropRect(0.2f, 0.2f, 0.8f, 0.8f)
        fun hit(x: Float, y: Float) = CropMath.hitTest(rect, x, y, 0.08f, 0.08f)
        assertEquals(CropHandle.TOP_LEFT, hit(0.22f, 0.18f))
        assertEquals(CropHandle.BOTTOM_RIGHT, hit(0.82f, 0.79f))
        assertEquals(CropHandle.TOP, hit(0.5f, 0.21f))
        assertEquals(CropHandle.RIGHT, hit(0.84f, 0.5f))
        assertEquals(CropHandle.MOVE, hit(0.5f, 0.5f))
        assertNull(hit(0.02f, 0.5f))
    }

    @Test
    fun hitTestPrefersTheNearestCornerOfASmallFrame() {
        val small = CropRect(0.45f, 0.45f, 0.55f, 0.55f)
        assertEquals(CropHandle.BOTTOM_RIGHT, CropMath.hitTest(small, 0.56f, 0.56f, 0.12f, 0.12f))
    }
}
