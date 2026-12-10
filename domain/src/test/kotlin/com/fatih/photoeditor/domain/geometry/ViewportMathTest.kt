package com.fatih.photoeditor.domain.geometry

import org.junit.Assert.assertEquals
import org.junit.Test

class ViewportMathTest {

    private val content = 400f to 300f
    private val view = 1000f to 1000f

    private fun transform(v: Viewport, x: Float, y: Float, dx: Float, dy: Float, zoom: Float) =
        ViewportMath.transform(v, x, y, dx, dy, zoom, content.first, content.second, view.first, view.second)

    private fun rect(v: Viewport) =
        ViewportMath.displayRect(v, content.first, content.second, view.first, view.second)

    @Test
    fun fitCentresTheContent() {
        val r = rect(Viewport())
        assertEquals(0f, r.left, 0.001f)
        assertEquals(125f, r.top, 0.001f)
        assertEquals(1000f, r.width, 0.001f)
        assertEquals(750f, r.height, 0.001f)
    }

    @Test
    fun zoomKeepsTheTouchedPointStill() {
        val before = rect(Viewport())
        val u = (700f - before.left) / before.width
        val w = (600f - before.top) / before.height
        val after = rect(transform(Viewport(), 700f, 600f, 0f, 0f, 3f))
        assertEquals(700f, after.left + u * after.width, 0.01f)
        assertEquals(600f, after.top + w * after.height, 0.01f)
    }

    @Test
    fun zoomIsLimitedAndPanCannotLeaveGaps() {
        val v = transform(Viewport(), 500f, 500f, 99999f, 99999f, 100f)
        assertEquals(ViewportMath.MAX_ZOOM, v.zoom, 0.001f)
        val r = rect(v)
        assertEquals(0f, r.left, 0.01f)
        assertEquals(0f, r.top, 0.01f)
    }

    @Test
    fun cannotPanWhenFitted() {
        val v = transform(Viewport(), 500f, 500f, 300f, -200f, 0.2f)
        assertEquals(Viewport(), v)
    }

    @Test
    fun emptySizesDoNotCrash() {
        assertEquals(0f, ViewportMath.displayRect(Viewport(), 0f, 0f, 0f, 0f).width, 0f)
    }
}
