package com.fatih.photoeditor.domain.design

import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.FontFamily
import com.fatih.photoeditor.domain.model.Placement
import com.fatih.photoeditor.domain.model.TextAlign
import com.fatih.photoeditor.domain.model.TextElement
import com.fatih.photoeditor.domain.session.EditStateCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSettingsTest {

    private fun text(t: String = "Halo") = TextElement("E1", Placement(0.5f, 0.5f, 0.1f), t)

    @Test
    fun spacingAndLimitsAreChecked() {
        assertTrue(text().copy(letterSpacing = 0.3f, lineSpacing = 1.6f).isValid)
        assertFalse(text().copy(letterSpacing = 0.9f).isValid)
        assertFalse(text().copy(letterSpacing = -0.5f).isValid)
        assertFalse(text().copy(lineSpacing = 0.2f).isValid)
        assertFalse(text().copy(lineSpacing = 9f).isValid)
        assertFalse(text().copy(letterSpacing = Float.NaN).isValid)
    }

    @Test
    fun uppercaseShowsCapitalsAndKeepsTheTypedText() {
        val e = text("halo dunia").copy(uppercase = true)
        assertEquals("HALO DUNIA", e.shown)
        assertEquals("halo dunia", e.text)
        assertEquals("halo dunia", text("halo dunia").shown)
    }

    @Test
    fun letterSpacingWidensTheTextAndLineSpacingTheBlock() {
        val plain = TextLayout.measure("abcd", FontFamily.SANS, false, false, TextAlign.CENTER, 100f, FixedMeasurer)
        val spaced = TextLayout.measure("abcd", FontFamily.SANS, false, false, TextAlign.CENTER, 100f, FixedMeasurer, letterSpacing = 0.2f)
        assertEquals(plain.width + 4 * 0.2f * 100f, spaced.width, 0.001f)
        val tall = TextLayout.measure("a\nb", FontFamily.SANS, false, false, TextAlign.CENTER, 100f, FixedMeasurer, lineSpacing = 2f)
        val normal = TextLayout.measure("a\nb", FontFamily.SANS, false, false, TextAlign.CENTER, 100f, FixedMeasurer)
        assertEquals(normal.height / TextLayout.LINE_SPACING * 2f, tall.height, 0.001f)
    }

    @Test
    fun theSceneCarriesTheSettingsToEveryTextOperation() {
        val design = Design.None.added(text().copy(underline = true, strikethrough = true, letterSpacing = 0.15f, uppercase = true))
        val ops = DesignScene.build(design, 800, 600, FixedMeasurer).filterIsInstance<TextOp>()
        assertTrue(ops.isNotEmpty())
        for (op in ops) {
            assertEquals("HALO", op.text)
            assertEquals(0.15f, op.letterSpacing, 0f)
            assertTrue(op.underline)
            assertTrue(op.strikethrough)
        }
    }

    @Test
    fun theNewSettingsSurviveSaving() {
        val e = text("Satu\nDua").copy(
            uppercase = true, underline = true, strikethrough = true, letterSpacing = 0.25f, lineSpacing = 1.5f,
        )
        val state = EditState(design = Design.None.added(e))
        val back = EditStateCodec.decode(EditStateCodec.encode(state))
        assertNotNull(back)
        val text = back!!.design.elements.filterIsInstance<TextElement>().single()
        assertTrue(text.uppercase && text.underline && text.strikethrough)
        assertEquals(0.25f, text.letterSpacing, 0f)
        assertEquals(1.5f, text.lineSpacing, 0f)
    }

    @Test
    fun plainTextIsSavedInTheOldShortForm() {
        val state = EditState(design = Design.None.added(text()))
        val saved = EditStateCodec.encode(state)
        assertFalse(saved.contains("1.18"))
        val text = EditStateCodec.decode(saved)!!.design.elements.filterIsInstance<TextElement>().single()
        assertEquals(TextElement.DEFAULT_LINE_SPACING, text.lineSpacing, 0f)
        assertFalse(text.uppercase)
    }

    @Test
    fun everyStyleIsValidAndKeepsTheWordsAndPlace() {
        val original = text("Tetap").copy(placement = Placement(0.3f, 0.7f, 0.12f, 20f, 80), align = TextAlign.LEFT, strikethrough = true)
        val ids = TextStyles.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (style in TextStyles.all) {
            val styled = style.applyTo(original)
            assertTrue(style.id, styled.isValid)
            assertEquals("Tetap", styled.text)
            assertEquals(original.placement, styled.placement)
            assertEquals(TextAlign.LEFT, styled.align)
            assertTrue(styled.strikethrough)
            assertEquals(style.font, styled.font)
        }
    }
}
