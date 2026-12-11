package com.fatih.photoeditor.domain.lut

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BuiltInLutsTest {

    @Test
    fun everyIdBuildsATableAndIdsAreUnique() {
        assertEquals(BuiltInLuts.ids.size, BuiltInLuts.ids.toSet().size)
        assertTrue(BuiltInLuts.ids.size >= 6)
        for (id in BuiltInLuts.ids) {
            assertTrue(BuiltInLuts.isBuiltIn(id))
            val lut = BuiltInLuts.lut(id)
            assertNotNull(id, lut)
            assertEquals(BuiltInLuts.GRID, lut!!.size)
        }
        assertNull(BuiltInLuts.lut("builtin:does-not-exist"))
        assertNull(BuiltInLuts.lut("something-else"))
    }

    @Test
    fun everyLookStaysInRangeAndReallyChangesTheColours() {
        for (id in BuiltInLuts.ids) {
            val lut = BuiltInLuts.lut(id)!!
            assertTrue("$id out of range", lut.data.all { it in 0f..1f })
            val identity = Lut3D.identity(BuiltInLuts.GRID)
            var biggest = 0f
            for (i in lut.data.indices) biggest = maxOf(biggest, abs(lut.data[i] - identity.data[i]))
            assertTrue("$id looks like the identity", biggest > 0.05f)
        }
    }

    @Test
    fun theMonoLookIsGreyEverywhere() {
        val lut = BuiltInLuts.lut("builtin:mono")!!
        val out = FloatArray(3)
        for ((r, g, b) in listOf(Triple(1f, 0f, 0f), Triple(0.2f, 0.7f, 0.4f), Triple(0f, 0f, 1f))) {
            lut.sample(r, g, b, out)
            assertEquals(out[0], out[1], 1e-5f)
            assertEquals(out[1], out[2], 1e-5f)
        }
    }

    @Test
    fun lookupIsStableBetweenCalls() {
        val a = BuiltInLuts.lut("builtin:cinematic")!!
        val b = BuiltInLuts.lut("builtin:cinematic")!!
        assertTrue(a.data.contentEquals(b.data))
    }
}
