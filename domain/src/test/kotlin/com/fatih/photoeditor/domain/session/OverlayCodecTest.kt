package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Overlay
import com.fatih.photoeditor.domain.model.OverlayKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OverlayCodecTest {

    @Test
    fun everyKindRoundTrips() {
        for (kind in OverlayKind.entries) {
            val state = EditState(overlay = Overlay(kind, 73, -12345))
            assertEquals(state, EditStateCodec.decode(EditStateCodec.encode(state)))
        }
    }

    @Test
    fun noOverlayIsWrittenAsADash() {
        assertEquals("-", EditStateCodec.encode(EditState.Original).split(';').last())
    }

    @Test
    fun aDamagedOverlayIsRefused() {
        val parts = EditStateCodec.encode(EditState.Original).split(';').toMutableList()
        for (text in listOf("snow", "snow,50", "nope,50,1", "snow,0,1", "snow,101,1", "snow,x,1", "snow,50,x", "snow,50,1,2")) {
            parts[18] = text
            assertNull("for: $text", EditStateCodec.decode(parts.joinToString(";")))
        }
        parts[18] = "snow,50,1"
        assertNotNull(EditStateCodec.decode(parts.joinToString(";")))
    }

    @Test
    fun anOverlayCountsAsAnEdit() {
        assertEquals(false, EditState(overlay = Overlay(OverlayKind.SNOW)).isOriginal)
        assertEquals(true, EditState.Original.isOriginal)
    }
}
