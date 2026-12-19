package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.FaceRegion
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetouchCodecTest {

    private val stroke = RetouchOp.create(
        RetouchTool.SMOOTH,
        listOf(RetouchPoint(0.1f, 0.2f), RetouchPoint(0.1234f, 0.2468f), RetouchPoint(0.5f, 0.75f)),
        radius = 0.031f,
        strength = 65,
    )
    private val clone = RetouchOp.create(
        RetouchTool.CLONE, listOf(RetouchPoint(0.4f, 0.4f)), 0.05f, 100, offsetX = -0.1234f, offsetY = 0.2f,
    )
    private val faces = RetouchOp.create(
        RetouchTool.FACE, emptyList(), 0.05f, 55,
        faces = listOf(FaceRegion(0.3f, 0.4f, 0.12f, 0.16f), FaceRegion(0.7f, 0.45f, 0.1f, 0.14f)),
    )
    private val rich = EditState(
        orientation = Orientation(1, false),
        retouch = Retouch(listOf(stroke, clone, faces)),
    )

    private fun parts(state: EditState = rich): MutableList<String> =
        EditStateCodec.encode(state).split(';').toMutableList()

    private fun broken(retouchText: String): EditState? {
        val p = parts()
        p[15] = retouchText
        return EditStateCodec.decode(p.joinToString(";"))
    }

    @Test
    fun retouchingSurvivesSavingAndLoading() {
        assertEquals(rich, EditStateCodec.decode(EditStateCodec.encode(rich)))
    }

    @Test
    fun everyToolRoundTrips() {
        val ops = RetouchTool.entries.map { tool ->
            when {
                tool == RetouchTool.FACE -> faces
                tool.usesSource -> RetouchOp.create(tool, listOf(RetouchPoint(0.3f, 0.3f)), 0.04f, 80, 0.15f, -0.05f)
                else -> RetouchOp.create(tool, listOf(RetouchPoint(0.3f, 0.3f)), 0.04f, 80)
            }
        }
        val state = EditState(retouch = Retouch(ops))
        assertEquals(state, EditStateCodec.decode(EditStateCodec.encode(state)))
    }

    @Test
    fun noRetouchingIsSavedAsADash() {
        assertEquals("-", parts(EditState.Original)[15])
        assertEquals(19, parts().size)
        assertEquals(EditState.Original, EditStateCodec.decode(EditStateCodec.encode(EditState.Original)))
    }

    @Test
    fun theFullLimitRoundTrips() {
        val ops = List(Retouch.MAX_OPS) {
            RetouchOp.create(RetouchTool.SMOOTH, List(RetouchOp.MAX_POINTS.coerceAtMost(30)) { i -> RetouchPoint(i / 40f, 0.5f) }, 0.02f, 50)
        }
        val r = Retouch.fromOps(ops)
        assertNotNull(r)
        val state = EditState(retouch = r!!)
        assertEquals(state, EditStateCodec.decode(EditStateCodec.encode(state)))
    }

    @Test
    fun aSessionCarriesItsRetouching() {
        val session = EditSession("content://x/9", "foto.jpg", rich, 3L)
        val decoded = EditSessionCodec.decode("content://x/9", EditSessionCodec.encode(session))
        assertEquals(rich.retouch, decoded?.state?.retouch)
    }

    @Test
    fun saveTextIsStable() {
        val text = EditStateCodec.encode(EditState(retouch = Retouch(listOf(stroke))))
        assertTrue(text.endsWith(";smooth,0.031,65,0.0,0.0,0.1:0.2+0.1234:0.2468+0.5:0.75,-;-;-;-"))
    }

    // ---- damaged data ---------------------------------------------------------------------

    @Test
    fun anUnknownToolMakesTheSaveUnreadable() {
        assertNull(broken("magic,0.03,50,0.0,0.0,0.1:0.2,-"))
    }

    @Test
    fun aMissingFieldMakesTheSaveUnreadable() {
        assertNull(broken("smooth,0.03,50,0.0,0.0,0.1:0.2"))
        assertNull(broken("smooth,0.03"))
    }

    @Test
    fun aNumberThatIsNotANumberMakesTheSaveUnreadable() {
        assertNull(broken("smooth,abc,50,0.0,0.0,0.1:0.2,-"))
        assertNull(broken("smooth,0.03,fifty,0.0,0.0,0.1:0.2,-"))
        assertNull(broken("smooth,0.03,50,0.0,0.0,0.1:x,-"))
        assertNull(broken("smooth,0.03,50,0.0,0.0,0.1,-"))
    }

    @Test
    fun valuesOutOfRangeMakeTheSaveUnreadable() {
        assertNull(broken("smooth,0.9,50,0.0,0.0,0.1:0.2,-"))
        assertNull(broken("smooth,0.03,500,0.0,0.0,0.1:0.2,-"))
        assertNull(broken("smooth,0.03,50,0.0,0.0,1.5:0.2,-"))
        assertNull(broken("smooth,0.03,50,0.0,0.0,NaN:0.2,-"))
    }

    @Test
    fun aCopyingToolWithoutAnOffsetMakesTheSaveUnreadable() {
        assertNull(broken("clone,0.03,50,0.0,0.0,0.1:0.2,-"))
        assertNotNull(broken("clone,0.03,50,0.1,0.0,0.1:0.2,-"))
    }

    @Test
    fun aFaceWithoutFacesMakesTheSaveUnreadable() {
        assertNull(broken("face,0.03,50,0.0,0.0,-,-"))
        assertNotNull(broken("face,0.03,50,0.0,0.0,-,0.3:0.4:0.1:0.2"))
        assertNull(broken("face,0.03,50,0.0,0.0,-,0.3:0.4:0.1"))
    }

    @Test
    fun tooManyStepsMakeTheSaveUnreadable() {
        val one = "smooth,0.03,50,0.0,0.0,0.1:0.2,-"
        assertNotNull(broken(List(Retouch.MAX_OPS) { one }.joinToString("/")))
        assertNull(broken(List(Retouch.MAX_OPS + 1) { one }.joinToString("/")))
    }

    @Test
    fun anEmptyStepMakesTheSaveUnreadable() {
        assertNull(broken(""))
        assertNull(broken("/"))
    }

    // ---- earlier versions -----------------------------------------------------------------

    @Test
    fun aVersionFourSaveOpensWithoutRetouching() {
        val v7 = parts(EditState(orientation = Orientation(2, true)))
        v7[0] = "v4"
        val decoded = EditStateCodec.decode(v7.dropLast(4).joinToString(";"))
        assertEquals(Orientation(2, true), decoded?.orientation)
        assertEquals(Retouch.None, decoded?.retouch)
    }

    @Test
    fun aVersionFiveSaveOpensWithoutLayers() {
        val v7 = parts(rich)
        v7[0] = "v5"
        val decoded = EditStateCodec.decode(v7.dropLast(3).joinToString(";"))
        assertEquals(rich.retouch, decoded?.retouch)
        assertEquals(com.fatih.photoeditor.domain.model.Layers.None, decoded?.layers)
    }

    @Test
    fun aVersionSixSaveOpensWithoutDesign() {
        val v7 = parts(rich)
        v7[0] = "v6"
        val decoded = EditStateCodec.decode(v7.dropLast(2).joinToString(";"))
        assertEquals(rich.retouch, decoded?.retouch)
        assertEquals(com.fatih.photoeditor.domain.model.Design.None, decoded?.design)
    }

    @Test
    fun aVersionSevenSaveMissingItsDesignPartIsUnreadable() {
        val v7 = parts(EditState.Original)
        assertNull(EditStateCodec.decode(v7.dropLast(2).joinToString(";")))
    }
}
