package com.fatih.photoeditor.domain.session

import com.fatih.photoeditor.domain.design.DesignFixtures
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.TextElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignCodecTest {

    private fun designPart(state: EditState) = EditStateCodec.encode(state).split(';')[17]

    @Test
    fun noDesignIsSavedAsADash() {
        assertEquals("-", designPart(EditState.Original))
        assertEquals(EditState.Original, EditStateCodec.decode(EditStateCodec.encode(EditState.Original)))
    }

    @Test
    fun aRichDesignComesBackExactly() {
        val state = EditState(design = DesignFixtures.rich())
        val back = EditStateCodec.decode(EditStateCodec.encode(state))
        assertEquals(state, back)
    }

    @Test
    fun textWithSeparatorsNewlinesAndNonLatinLettersSurvives() {
        val tricky = "a;b~c^d,e%f\nbaris \"dua\" 'tiga' é 日本語 😀"
        val design = Design.None.added(TextElement("E0", com.fatih.photoeditor.domain.model.Placement(), tricky))
        assertEquals(1, design.elements.size)
        val text = EditStateCodec.encode(EditState(design = design))
        assertEquals("one line, one part per field", 19, text.split(';').size)
        assertTrue('\n' !in text)
        val back = EditStateCodec.decode(text)!!.design.find("E1") as TextElement
        assertEquals(tricky, back.text)
    }

    @Test
    fun theSavedTextOfASmallDesignIsStable() {
        val design = Design.None.added(DesignFixtures.text("Halo", com.fatih.photoeditor.domain.model.Placement(0.5f, 0.25f, 0.1f, 10f, 80)))
        assertEquals(
            "2~-~-~-~T^E1^0.5,0.25,0.1,10.0,80^sans,0,0,c^FFFFFF^-^-^-^Halo",
            designPart(EditState(design = design)),
        )
    }

    @Test
    fun aDamagedDesignMakesTheWholeSaveUnreadable() {
        val good = EditStateCodec.encode(EditState(design = DesignFixtures.rich()))
        val parts = good.split(';').toMutableList()
        val design = parts[17]
        val damaged = listOf(
            "",
            "x",
            "2",
            design.replaceFirst("T^E1", "Q^E1"),
            design.replaceFirst("^sans", "^nofont").replaceFirst("^cursive", "^nofont"),
            design.replaceFirst("FFFFFF", "GGGGGG"),
            design.replace("%", "%ZZ"),
            design.substringBeforeLast("^"),
            // The next id is lower than an id already used.
            design.replaceFirst("5~", "1~"),
            "99999999999~-~-~-",
            "5~-~-~-~D^E1^pen^FF0000^0.02^100^0.1,0.1,0.2",
            "5~-~-~-~D^E1^pen^FF0000^0.02^100^0.1,NaN",
            "5~film,000000,FFFFFF,9~-~-",
            "5~-~000000,0.02~-",
        )
        for (text in damaged) {
            parts[17] = text
            assertNull("for: $text", EditStateCodec.decode(parts.joinToString(";")))
        }
        parts[17] = design
        assertNotNull(EditStateCodec.decode(parts.joinToString(";")))
    }

    @Test
    fun aDesignAgainstTheLimitsIsRefused() {
        val tooMany = (1..Design.MAX_OBJECTS + 1).joinToString("~") { "T^E$it^0.5,0.5,0.1,0.0,100^sans,0,0,c^FFFFFF^-^-^-^x" }
        val parts = EditStateCodec.encode(EditState.Original).split(';').toMutableList()
        parts[0] = "v8"
        parts[17] = "${Design.MAX_OBJECTS + 5}~-~-~-~$tooMany"
        assertNull(EditStateCodec.decode(parts.joinToString(";")))
    }

    @Test
    fun aSessionWithADesignRoundTripsThroughTheSessionCodec() {
        val session = EditSession("content://x/1", "foto.jpg", EditState(design = DesignFixtures.rich()), 42L)
        val back = EditSessionCodec.decode("content://x/1", EditSessionCodec.encode(session))
        assertEquals(session, back)
    }
}
