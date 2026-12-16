package com.fatih.photoeditor.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.height
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.width
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.editor.EditorDocument
import com.fatih.photoeditor.domain.model.Design
import com.fatih.photoeditor.domain.model.FrameStyle
import com.fatih.photoeditor.domain.model.ShapeElement
import com.fatih.photoeditor.domain.model.ShapeKind
import com.fatih.photoeditor.domain.model.StickerElement
import com.fatih.photoeditor.domain.model.WatermarkPosition
import com.fatih.photoeditor.engine.SourceInfo
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.ui.editor.EditorContent
import com.fatih.photoeditor.ui.editor.EditorUiState
import com.fatih.photoeditor.ui.theme.PhotoEditorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The Desain tab: its six sections, the buttons for a picked element, and drawing on the photo. */
class DesignTabTest {

    @get:Rule
    val rule = createComposeRule()

    private var latest: EditorDocument? = null

    private fun show(width: Int = 360, height: Int = 640) {
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        val info = SourceInfo(40, 20, Orientation.Identity, "test.jpg")
        rule.setContent {
            var document by remember { mutableStateOf(EditorDocument.open(40, 20)) }
            latest = document
            PhotoEditorTheme {
                Box(modifier = Modifier.size(width.dp, height.dp)) {
                    EditorContent(
                        state = EditorUiState.Ready(preview = bitmap, info = info, document = document, display = bitmap),
                        onAction = { document = document.reduce(it) },
                        onBack = {},
                        onRetry = {},
                        onExport = {},
                    )
                }
            }
        }
    }

    private fun string(id: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private val canvasDescription get() = string(R.string.design_canvas_description)

    private fun design(): Design = latest!!.state.design

    private fun tap(text: String) {
        val node = rule.onNodeWithText(text)
        node.performScrollTo()
        node.performClick()
    }

    private fun tapDescribed(description: String) {
        val node = rule.onNodeWithContentDescription(description)
        node.performScrollTo()
        node.performClick()
    }

    private fun openDesign() = tap("Desain")

    private fun drawAcross() {
        rule.onNodeWithContentDescription(canvasDescription).performTouchInput {
            swipe(Offset(width * 0.3f, height * 0.5f), Offset(width * 0.7f, height * 0.5f))
        }
        rule.waitForIdle()
    }

    // ---- the tab and the text section ------------------------------------------------------------

    @Test
    fun theTabOpensOnTheTextSection() {
        show()
        openDesign()
        rule.onNodeWithText("Tambah teks").assertExists()
        rule.onNodeWithText("Teks").assertExists()
        rule.onNodeWithText("Stiker").assertExists()
        rule.onNodeWithText("Bentuk").assertExists()
        rule.onNodeWithText("Gambar").assertExists()
        rule.onNodeWithText("Bingkai").assertExists()
        rule.onNodeWithText("Watermark").assertExists()
    }

    @Test
    fun textCannotBeAddedWhileItIsBlank() {
        show()
        openDesign()
        tap("Tambah teks")
        rule.onNodeWithText("Teks tidak boleh kosong.").assertExists()
        rule.onNodeWithText("Tambah").assertIsNotEnabled()
        tap("Batal")
        rule.onNodeWithText("Teks tidak boleh kosong.").assertDoesNotExist()
        assertTrue(design().isNone)
    }

    // ---- stickers and shapes, and what can be done with a picked element ----------------------------

    @Test
    fun aStickerIsAddedAndPicked() {
        show()
        openDesign()
        tap("Stiker")
        tapDescribed("Bintang")
        val sticker = design().placed.single() as StickerElement
        assertEquals("star", sticker.stickerId)
        // Picked at once: the buttons for it are there.
        rule.onNodeWithText("Gandakan").assertExists()
        rule.onNodeWithText("Balik").assertExists()
    }

    @Test
    fun deletingThePickedElementRemovesIt() {
        show()
        openDesign()
        tap("Stiker")
        tapDescribed("Bintang")
        tap("Hapus")
        assertTrue(design().isNone)
        rule.onNodeWithText("Gandakan").assertDoesNotExist()
    }

    @Test
    fun duplicatingAddsACopyAndPicksIt() {
        show()
        openDesign()
        tap("Stiker")
        tapDescribed("Bintang")
        tap("Gandakan")
        val placed = design().placed
        assertEquals(2, placed.size)
        assertEquals(placed[0].placement.size, placed[1].placement.size, 1e-6f)
        assertTrue(placed[1].placement.cx > placed[0].placement.cx)
    }

    @Test
    fun theOrderOfTwoElementsCanBeChanged() {
        show()
        openDesign()
        tap("Stiker")
        tapDescribed("Bintang")
        tapDescribed("Hati")
        assertEquals(listOf("star", "heart"), design().placed.map { (it as StickerElement).stickerId })
        // The heart is picked (it was added last): moving it down puts it under the star.
        tap("Turunkan")
        assertEquals(listOf("heart", "star"), design().placed.map { (it as StickerElement).stickerId })
    }

    @Test
    fun aShapeIsAdded() {
        show()
        openDesign()
        tap("Bentuk")
        tapDescribed("Elips")
        val shape = design().placed.single() as ShapeElement
        assertEquals(ShapeKind.ELLIPSE, shape.kind)
        assertTrue(shape.isValid)
    }

    @Test
    fun aShapeCanLoseItsFillOnlyIfItKeepsAnOutline() {
        show()
        openDesign()
        tap("Bentuk")
        tapDescribed("Persegi")
        // The first "no colour" button belongs to the fill, the second to the outline.
        val noFill = rule.onAllNodesWithContentDescription("Tanpa warna")[0]
        noFill.performScrollTo()
        noFill.performClick()
        val shape = design().placed.single() as ShapeElement
        assertNull(shape.fill)
        assertNotNull(shape.stroke)
        assertTrue("still visible", shape.isValid)
    }

    @Test
    fun leavingTheTabLetsGoOfThePickedElement() {
        show()
        openDesign()
        tap("Stiker")
        tapDescribed("Bintang")
        rule.onNodeWithText("Gandakan").assertExists()
        tap("Transform")
        openDesign()
        rule.onNodeWithText("Gandakan").assertDoesNotExist()
        assertEquals(1, design().placed.size)
    }

    @Test
    fun theDesignCanBeUndone() {
        show()
        openDesign()
        tap("Stiker")
        tapDescribed("Bintang")
        assertFalse(design().isNone)
        val document = latest!!
        assertTrue(document.history.canUndo)
        assertTrue(document.reduce(EditAction.Undo).state.design.isNone)
    }

    @Test
    fun clearingEverythingRemovesTheWholeDesign() {
        show()
        openDesign()
        tap("Stiker")
        tapDescribed("Bintang")
        tap("Bingkai")
        tap("Polaroid")
        tap("Hapus semua desain")
        assertTrue(design().isNone)
    }

    // ---- frame, border, watermark -----------------------------------------------------------------

    @Test
    fun aFrameCanBePickedAndTakenOff() {
        show()
        openDesign()
        tap("Bingkai")
        tap("Polaroid")
        assertEquals(FrameStyle.POLAROID, design().frame?.style)
        tap("Tanpa bingkai")
        assertNull(design().frame)
    }

    @Test
    fun aBorderIsValidFromTheStart() {
        show()
        openDesign()
        tap("Bingkai")
        tap("Garis tepi foto")
        val border = design().border
        assertNotNull(border)
        assertTrue(border!!.isValid)
        tap("Garis tepi foto")
        assertNull(design().border)
    }

    @Test
    fun theWatermarkHasAPlaceAndCanBeTiled() {
        show()
        openDesign()
        tap("Watermark")
        tap("Watermark teks")
        val mark = design().watermark
        assertNotNull(mark)
        assertEquals(WatermarkPosition.BOTTOM_RIGHT, mark!!.position)

        tapDescribed("Kiri atas")
        assertEquals(WatermarkPosition.TOP_LEFT, design().watermark!!.position)

        // Repeated over the whole photo, a single place means nothing: the grid goes away.
        tap("Ulangi memenuhi foto")
        assertTrue(design().watermark!!.tiled)
        rule.onNodeWithContentDescription("Kiri atas").assertDoesNotExist()

        tap("Watermark teks")
        assertNull(design().watermark)
    }

    // ---- drawing --------------------------------------------------------------------------------------

    @Test
    fun dragginginTheDrawSectionAddsALine() {
        show()
        openDesign()
        tap("Gambar")
        drawAcross()
        assertEquals(1, design().strokes.size)
        drawAcross()
        assertEquals(2, design().strokes.size)
    }

    @Test
    fun theEraserTakesAWholeLineAway() {
        show()
        openDesign()
        tap("Gambar")
        drawAcross()
        assertEquals(1, design().strokes.size)
        tap("Penghapus")
        drawAcross()
        assertTrue(design().strokes.isEmpty())
    }

    @Test
    fun draggingOutsideTheDrawSectionDoesNotDraw() {
        show()
        openDesign()
        drawAcross()
        assertTrue(design().isNone)
    }

    @Test
    fun clearingTheDrawingKeepsTheOtherElements() {
        show()
        openDesign()
        tap("Stiker")
        tapDescribed("Bintang")
        tap("Gambar")
        drawAcross()
        assertEquals(1, design().strokes.size)
        tap("Hapus semua gambar")
        assertTrue(design().strokes.isEmpty())
        assertEquals(1, design().placed.size)
    }

    // ---- landscape ------------------------------------------------------------------------------------

    @Test
    fun theTabWorksInLandscapeToo() {
        show(width = 800, height = 400)
        openDesign()
        tap("Stiker")
        tapDescribed("Bintang")
        assertEquals(1, design().placed.size)
        rule.onNodeWithText("Gandakan").assertExists()
    }
}
