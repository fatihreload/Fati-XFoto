package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.Orientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditSessionCodecTest {

    @Test
    fun roundTripKeepsEverything() {
        val session = EditSession(
            uri = "content://media/1",
            displayName = "liburan\nbaris dua;.jpg",
            state = EditState(
                Orientation(3, true),
                CropRect(0.1f, 0.2f, 0.7f, 0.9f),
                Adjustments(exposure = -20, contrast = 35, tint = 100, temperature = -100),
            ),
            updatedAtMillis = 1_800_000_000_000,
        )
        assertEquals(session, EditSessionCodec.decode(session.uri, EditSessionCodec.encode(session)))
    }

    @Test
    fun brokenDataIsRejectedInsteadOfCrashing() {
        val bad = listOf(
            "",
            "v1",
            "v2;0;0;0;0;1;1",
            "v1;7;0;0;0;1;1",
            "v1;0;2;0;0;1;1",
            "v1;0;0;a;0;1;1",
            "v1;0;0;0.9;0;0.1;1",
            "v1;0;0;-1;0;1;1",
            "v1;0;0;NaN;0;1;1",
            "v2;0;0;0;0;1;1",
            "v2;0;0;0;0;1;1;0,0,0",
            "v2;0;0;0;0;1;1;0,0,0,0,0,0,0,0,0,0,101",
            "v2;0;0;0;0;1;1;0,0,0,0,0,0,0,0,0,0,x",
            "v2;0;0;0;0;1;1;0,0,0,0,0,0,0,0,0,0,0,0",
            "v3;0;0;0;0;1;1;0,0,0,0,0,0,0,0,0,0,0",
        )
        for (text in bad) assertNull(text, EditStateCodec.decode(text))
        assertNull(EditSessionCodec.decode("u", "notanumber\nv1;0;0;0;0;1;1\nname"))
        assertNull(EditSessionCodec.decode("u", "1"))
    }

    @Test
    fun editsSavedByStageOneStillOpen() {
        val legacy = "v1;1;1;0.1;0.2;0.7;0.9"
        val state = EditStateCodec.decode(legacy)
        assertEquals(
            EditState(Orientation(1, true), CropRect(0.1f, 0.2f, 0.7f, 0.9f), Adjustments.None),
            state,
        )
        val session = EditSessionCodec.decode("u", "5\n$legacy\nfoto.jpg")
        assertEquals(Adjustments.None, session?.state?.adjustments)
    }

    @Test
    fun savedTextIsVersionEight() {
        val text = EditStateCodec.encode(EditState(adjustments = Adjustments(exposure = 7)))
        val zeros24 = List(24) { 0 }.joinToString(",")
        val curve = "0:0,1000:1000"
        assertEquals(
            "v8;0;0;0.0;0.0;1.0;1.0;7,0,0,0,0,0,0,0,0,0,0;$zeros24;$curve|$curve|$curve|$curve;" +
                "0,0,0,0,0,0,0,0,0,0,0,0;0,0,0,0,0,0,0,0,0,1;-;0,0,0,0,0,0,50,50,0,30,0,0,0,0,0,210;-;-;-;-;-",
            text,
        )
    }

    @Test
    fun versionSevenTextStillReads() {
        val zeros24 = List(24) { 0 }.joinToString(",")
        val curve = "0:0,1000:1000"
        val v7 = "v7;0;0;0.0;0.0;1.0;1.0;7,0,0,0,0,0,0,0,0,0,0;$zeros24;$curve|$curve|$curve|$curve;" +
            "0,0,0,0,0,0,0,0,0,0,0,0;0,0,0,0,0,0,0,0,0,1;-;0,0,0,0,0,0,50,50,0,30,0,0,0,0,0,210;-;-;-;-"
        val state = EditStateCodec.decode(v7)
        assertEquals(7, state?.adjustments?.exposure)
        assertEquals(com.fatih.photoeditor.domain.model.Overlay.None, state?.overlay)
    }

    @Test
    fun versionSixTextStillReads() {
        val zeros24 = List(24) { 0 }.joinToString(",")
        val curve = "0:0,1000:1000"
        val v6 = "v6;0;0;0.0;0.0;1.0;1.0;7,0,0,0,0,0,0,0,0,0,0;$zeros24;$curve|$curve|$curve|$curve;" +
            "0,0,0,0,0,0,0,0,0,0,0,0;0,0,0,0,0,0,0,0,0,1;-;0,0,0,0,0,0,50,50,0,30;-;-;-"
        val state = EditStateCodec.decode(v6)
        assertEquals(7, state?.adjustments?.exposure)
        assertEquals(com.fatih.photoeditor.domain.model.Design.None, state?.design)
    }

    @Test
    fun versionFiveTextStillReads() {
        val zeros24 = List(24) { 0 }.joinToString(",")
        val curve = "0:0,1000:1000"
        val v5 = "v5;0;0;0.0;0.0;1.0;1.0;7,0,0,0,0,0,0,0,0,0,0;$zeros24;$curve|$curve|$curve|$curve;" +
            "0,0,0,0,0,0,0,0,0,0,0,0;0,0,0,0,0,0,0,0,0,1;-;0,0,0,0,0,0,50,50,0,30;bw,80;" +
            "smooth,0.031,65,0.0,0.0,0.1:0.2,-"
        val state = EditStateCodec.decode(v5)
        assertEquals(7, state?.adjustments?.exposure)
        assertEquals("bw", state?.filter?.id)
        assertEquals(1, state?.retouch?.ops?.size)
        assertEquals(com.fatih.photoeditor.domain.model.Layers.None, state?.layers)
    }

    @Test
    fun versionFourTextStillReads() {
        val zeros24 = List(24) { 0 }.joinToString(",")
        val curve = "0:0,1000:1000"
        val v4 = "v4;0;0;0.0;0.0;1.0;1.0;7,0,0,0,0,0,0,0,0,0,0;$zeros24;$curve|$curve|$curve|$curve;" +
            "0,0,0,0,0,0,0,0,0,0,0,0;0,0,0,0,0,0,0,0,0,1;-;0,0,0,0,0,0,50,50,0,30;bw,80"
        val state = EditStateCodec.decode(v4)
        assertEquals(7, state?.adjustments?.exposure)
        assertEquals("bw", state?.filter?.id)
        assertEquals(com.fatih.photoeditor.domain.model.Retouch.None, state?.retouch)
    }

    @Test
    fun versionThreeTextStillReads() {
        val zeros24 = List(24) { 0 }.joinToString(",")
        val curve = "0:0,1000:1000"
        val v3 = "v3;0;0;0.0;0.0;1.0;1.0;7,0,0,0,0,0,0,0,0,0,0;$zeros24;$curve|$curve|$curve|$curve;" +
            "0,0,0,0,0,0,0,0,0,0,0,0;0,0,0,0,0,0,0,0,0,1;builtin:faded,60"
        val state = EditStateCodec.decode(v3)
        assertEquals(7, state?.adjustments?.exposure)
        assertEquals(LutSelection("builtin:faded", 60), state?.grading?.lut)
        assertEquals(Effects.None, state?.effects)
        assertNull(state?.filter)
    }

    @Test
    fun versionTwoTextStillReads() {
        val v2 = "v2;0;0;0.0;0.0;1.0;1.0;7,0,0,0,0,0,0,0,0,0,0"
        assertEquals(EditState(adjustments = Adjustments(exposure = 7)), EditStateCodec.decode(v2))
    }
}
