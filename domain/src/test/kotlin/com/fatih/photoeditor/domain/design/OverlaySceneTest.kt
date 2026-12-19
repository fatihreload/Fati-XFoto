package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.model.Overlay
import com.fatih.photoeditor.domain.model.OverlayKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlaySceneTest {

    @Test
    fun noOverlayDrawsNothing() {
        assertTrue(OverlayScene.build(Overlay.None, 800, 600).isEmpty())
        assertTrue(OverlayScene.build(Overlay(OverlayKind.SNOW), 0, 600).isEmpty())
    }

    @Test
    fun everyKindDrawsSomethingVisible() {
        for (kind in OverlayKind.entries) {
            val ops = OverlayScene.build(Overlay(kind, 50, 7), 800, 600)
            assertTrue("$kind", ops.isNotEmpty())
            for (op in ops) {
                assertTrue("$kind opacity", op.opacity in 0f..1f)
                assertTrue("$kind transform", op.transform.transX.isFinite() && op.transform.transY.isFinite())
            }
        }
    }

    @Test
    fun theSameSeedGivesTheSameSceneAndANewSeedShufflesIt() {
        val a = OverlayScene.build(Overlay(OverlayKind.SNOW, 50, 3), 800, 600)
        val b = OverlayScene.build(Overlay(OverlayKind.SNOW, 50, 3), 800, 600)
        val c = OverlayScene.build(Overlay(OverlayKind.SNOW, 50, 4), 800, 600)
        assertEquals(a, b)
        assertNotEquals(a, c)
    }

    @Test
    fun moreAmountMeansMoreParticles() {
        for (kind in listOf(OverlayKind.SNOW, OverlayKind.RAIN, OverlayKind.HEARTS, OverlayKind.CONFETTI)) {
            val few = OverlayScene.build(Overlay(kind, 10, 1), 800, 600).size
            val many = OverlayScene.build(Overlay(kind, 100, 1), 800, 600).size
            assertTrue("$kind $few < $many", few < many)
        }
    }

    @Test
    fun aSmallPreviewAndTheFullExportShowTheSameScene() {
        val small = OverlayScene.build(Overlay(OverlayKind.SNOW, 50, 5), 400, 300)
        val big = OverlayScene.build(Overlay(OverlayKind.SNOW, 50, 5), 4000, 3000)
        assertEquals(small.size, big.size)
        for (i in small.indices step 7) {
            assertEquals(small[i].transform.transX / 400f, big[i].transform.transX / 4000f, 0.0001f)
            assertEquals(small[i].transform.transY / 300f, big[i].transform.transY / 3000f, 0.0001f)
            assertEquals(small[i].opacity, big[i].opacity, 0f)
        }
    }

    @Test
    fun particleCountStaysBounded() {
        for (kind in OverlayKind.entries) {
            assertTrue("$kind", OverlayScene.build(Overlay(kind, 100, 1), 800, 600).size < 5000)
        }
    }
}
