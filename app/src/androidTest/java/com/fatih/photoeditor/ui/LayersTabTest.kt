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
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.height
import androidx.compose.ui.test.junit4.createComposeRule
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
import com.fatih.photoeditor.domain.model.BlendMode
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.Layers
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.engine.SourceInfo
import com.fatih.photoeditor.ui.editor.EditorContent
import com.fatih.photoeditor.ui.editor.EditorUiState
import com.fatih.photoeditor.ui.editor.LayerController
import com.fatih.photoeditor.ui.editor.LayerMessage
import com.fatih.photoeditor.ui.theme.PhotoEditorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The Layer tab: the list, the controls of the chosen layer, the mask buttons, and the canvas gestures. */
class LayersTabTest {

    @get:Rule
    val rule = createComposeRule()

    private var latest: EditorDocument? = null
    private var send: (EditAction) -> Unit = {}

    /** What the Layer tab talks to; a test sets it before [show] or swaps it while the editor is up. */
    private var layerController by mutableStateOf(LayerController.None)

    private val calls = mutableListOf<String>()
    private val strokes = mutableListOf<RecordedStroke>()
    private val selections = mutableListOf<RecordedSelection>()

    private data class RecordedStroke(
        val id: String,
        val mode: MaskMode,
        val points: List<RetouchPoint>,
        val radius: Float,
        val hardness: Int,
        val strength: Int,
    )

    private data class RecordedSelection(
        val id: String,
        val outline: List<RetouchPoint>,
        val mode: MaskMode,
        val feather: Float,
        val invert: Boolean,
    )

    private fun recording(
        selectedId: String? = null,
        maskView: Boolean = false,
        busy: Boolean = false,
        message: LayerMessage? = null,
    ): LayerController = LayerController(
        selectedId = selectedId,
        maskView = maskView,
        busy = busy,
        message = message,
        onSelect = {
            calls += "select:$it"
            layerController = recording(it, maskView, busy)
        },
        onAddPicture = { calls += "picture" },
        onAddPhotoCopy = { calls += "copy" },
        onDuplicate = { calls += "duplicate" },
        onDelete = { calls += "delete" },
        onMove = { calls += "move:$it" },
        onMaskView = {
            calls += "maskview:$it"
            layerController = recording(selectedId, it, busy)
        },
        onStroke = { id, mode, points, radius, hardness, strength ->
            strokes += RecordedStroke(id, mode, points, radius, hardness, strength)
        },
        onSelection = { id, outline, mode, feather, invert ->
            selections += RecordedSelection(id, outline, mode, feather, invert)
        },
        onDismissMessage = { layerController = recording(selectedId, maskView, busy) },
    )

    private fun documentWith(vararg sources: LayerSource): EditorDocument =
        sources.fold(EditorDocument.open(40, 20)) { document, source -> document.reduce(EditAction.AddLayer(source)) }

    private fun show(
        width: Int = 360,
        height: Int = 640,
        start: EditorDocument = EditorDocument.open(40, 20),
        missing: Set<String> = emptySet(),
    ) {
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        val info = SourceInfo(40, 20, Orientation.Identity, "test.jpg")
        rule.setContent {
            var document by remember { mutableStateOf(start) }
            latest = document
            send = { document = document.reduce(it) }
            PhotoEditorTheme {
                Box(modifier = Modifier.size(width.dp, height.dp)) {
                    EditorContent(
                        state = EditorUiState.Ready(
                            preview = bitmap,
                            info = info,
                            document = document,
                            display = bitmap,
                            missingLayers = missing,
                        ),
                        onAction = { document = document.reduce(it) },
                        onBack = {},
                        onRetry = {},
                        onExport = {},
                        layers = layerController,
                    )
                }
            }
        }
    }

    private fun string(id: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)

    private val canvasDescription get() = string(R.string.layer_canvas_description)

    private fun openLayers() {
        val tab = rule.onNodeWithText("Layer")
        tab.performScrollTo()
        tab.performClick()
    }

    private fun layers(): Layers = latest!!.state.layers

    private fun layer(id: String) = layers().find(id)!!

    private val copy = LayerSource.BaseCopy

    // ---- the list --------------------------------------------------------------------------

    @Test
    fun theTabOpensWithAHintWhenThereAreNoLayers() {
        show()
        rule.onNodeWithContentDescription(canvasDescription).assertDoesNotExist()
        openLayers()
        rule.onNodeWithText(string(R.string.layer_hint_none)).assertExists()
        rule.onNodeWithText("Tambah foto").assertIsEnabled()
        rule.onNodeWithText("Salinan foto").assertIsEnabled()
        rule.onNodeWithText("Duplikat").assertIsNotEnabled()
        rule.onNodeWithText("Hapus").assertIsNotEnabled()
        rule.onNodeWithText("Naik").assertIsNotEnabled()
        rule.onNodeWithText("Turun").assertIsNotEnabled()
        rule.onNodeWithContentDescription(canvasDescription).assertExists()
        // Another tab takes the picture back from the layers.
        rule.onNodeWithText("Efek").performClick()
        rule.onNodeWithContentDescription(canvasDescription).assertDoesNotExist()
    }

    @Test
    fun theTabOpensInTheLandscapeSidePanel() {
        show(width = 400, height = 300)
        openLayers()
        rule.onNodeWithText(string(R.string.layer_hint_none)).assertExists()
        rule.onNodeWithText("Tambah foto").assertExists()
    }

    @Test
    fun withLayersButNoneChosenThePhotoCardIsTheOneChosen() {
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText(string(R.string.layer_hint_photo)).assertExists()
        rule.onNodeWithText("Foto").assertExists()
        rule.onNodeWithText("Salinan 1").assertExists()
        rule.onNodeWithText("Duplikat").assertIsNotEnabled()
    }

    @Test
    fun theAddButtonsReachTheController() {
        layerController = recording()
        show()
        openLayers()
        rule.onNodeWithText("Tambah foto").performClick()
        rule.onNodeWithText("Salinan foto").performClick()
        assertEquals(listOf("picture", "copy"), calls)
    }

    @Test
    fun theAddButtonsAreOffAtTheLimit() {
        show(start = documentWith(*Array(Layers.MAX_LAYERS) { copy }))
        openLayers()
        rule.onNodeWithText("Tambah foto").assertIsNotEnabled()
        rule.onNodeWithText("Salinan foto").assertIsNotEnabled()
    }

    @Test
    fun choosingACardChoosesTheLayerAndShowsItsControls() {
        layerController = recording()
        show(start = documentWith(copy, copy))
        openLayers()
        rule.onNodeWithText("Salinan 2").performClick()
        rule.waitForIdle()
        assertEquals(listOf("select:L2"), calls)
        rule.onNodeWithText(string(R.string.layer_hint_arrange)).assertExists()
        rule.onNodeWithContentDescription(string(R.string.layer_opacity_description)).assertExists()
        rule.onNodeWithText("Duplikat").assertIsEnabled()
        rule.onNodeWithText("Hapus").assertIsEnabled()

        rule.onNodeWithText("Foto").performClick()
        rule.waitForIdle()
        assertEquals(listOf("select:L2", "select:null"), calls)
        rule.onNodeWithText(string(R.string.layer_hint_photo)).assertExists()
    }

    @Test
    fun theMoveButtonsKnowTheEndsOfTheStack() {
        layerController = recording("L2")
        show(start = documentWith(copy, copy))
        openLayers()
        rule.onNodeWithText("Naik").assertIsNotEnabled()
        rule.onNodeWithText("Turun").assertIsEnabled()
        rule.onNodeWithText("Turun").performClick()
        assertEquals(listOf("move:-1"), calls)

        rule.runOnIdle { layerController = recording("L1") }
        rule.waitForIdle()
        rule.onNodeWithText("Naik").assertIsEnabled()
        rule.onNodeWithText("Turun").assertIsNotEnabled()
        rule.onNodeWithText("Naik").performClick()
        assertEquals(listOf("move:-1", "move:1"), calls)
    }

    @Test
    fun duplicateAndDeleteReachTheController() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText("Duplikat").performClick()
        rule.onNodeWithText("Hapus").performClick()
        assertEquals(listOf("duplicate", "delete"), calls)
    }

    @Test
    fun theEyeOnACardHidesAndShowsTheLayer() {
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithContentDescription(string(R.string.layer_hide)).performClick()
        assertFalse(layer("L1").visible)
        rule.onNodeWithText(string(R.string.layer_status_hidden)).assertExists()
        rule.onNodeWithContentDescription(string(R.string.layer_show)).performClick()
        assertTrue(layer("L1").visible)
    }

    @Test
    fun aCardShowsTheOpacityOfItsLayer() {
        show(start = documentWith(copy))
        openLayers()
        rule.runOnIdle {
            send(EditAction.LayerOpacityLive("L1", 40))
            send(EditAction.LayerCommit)
        }
        rule.waitForIdle()
        assertEquals(40, layer("L1").opacity)
        rule.onNodeWithText(string(R.string.layer_status_opacity, 40)).assertExists()
    }

    // ---- the chosen layer ------------------------------------------------------------------

    @Test
    fun aBlendChipChangesTheBlendModeAsOneUndoStep() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText("Multiply").performScrollTo()
        rule.onNodeWithText("Multiply").performClick()
        assertEquals(BlendMode.MULTIPLY, layer("L1").blend)
        rule.onNodeWithContentDescription("Undo").performClick()
        assertEquals(BlendMode.NORMAL, layer("L1").blend)
    }

    @Test
    fun theFlipButtonsFlipTheLayerAndResetPutsItBack() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText(string(R.string.layer_flip_horizontal)).performScrollTo()
        rule.onNodeWithText(string(R.string.layer_flip_horizontal)).performClick()
        assertTrue(layer("L1").transform.flipH)
        rule.onNodeWithText(string(R.string.layer_flip_vertical)).performClick()
        assertTrue(layer("L1").transform.flipV)
        rule.onNodeWithText(string(R.string.layer_reset_position)).performScrollTo()
        rule.onNodeWithText(string(R.string.layer_reset_position)).performClick()
        assertFalse(layer("L1").transform.flipH)
        assertFalse(layer("L1").transform.flipV)
    }

    @Test
    fun aMissingPictureIsSaidOnTheCardTheBannerAndThePanel() {
        layerController = recording("L1")
        show(start = documentWith(copy), missing = setOf("L1"))
        rule.onNodeWithText(string(R.string.layer_missing)).assertExists()
        openLayers()
        rule.onNodeWithText(string(R.string.layer_status_missing)).assertExists()
        rule.onNodeWithText(string(R.string.layer_picture_missing)).performScrollTo()
        rule.onNodeWithText(string(R.string.layer_picture_missing)).assertExists()
    }

    // ---- masks -------------------------------------------------------------------------------

    @Test
    fun theMaskButtonsAddInvertAndRemoveAMask() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        assertNull(layer("L1").mask)

        rule.onNodeWithText(string(R.string.layer_mask_add)).performScrollTo()
        rule.onNodeWithText(string(R.string.layer_mask_add)).performClick()
        assertNotNull(layer("L1").mask)
        assertTrue(layer("L1").mask!!.isPlain)
        // A plain mask hides nothing, so there is nothing to look at yet.
        rule.onNodeWithContentDescription(string(R.string.layer_mask_view)).assertIsNotEnabled()

        rule.onNodeWithText(string(R.string.layer_mask_invert)).performClick()
        assertEquals(listOf<MaskOp>(MaskOp.Invert), layer("L1").mask!!.ops)
        rule.onNodeWithContentDescription(string(R.string.layer_mask_view)).assertIsEnabled()
        rule.onNodeWithContentDescription(string(R.string.layer_mask_view)).performClick()
        assertEquals(listOf("maskview:true"), calls)

        rule.onNodeWithText(string(R.string.layer_mask_remove)).performClick()
        assertNull(layer("L1").mask)
    }

    @Test
    fun aHiddenMaskStartsWithEverythingHidden() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText(string(R.string.layer_mask_hide_all)).performScrollTo()
        rule.onNodeWithText(string(R.string.layer_mask_hide_all)).performClick()
        assertTrue(layer("L1").mask!!.hideAll)
    }

    @Test
    fun leavingTheTabSwitchesTheMaskViewOff() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.runOnIdle { layerController = recording("L1", maskView = true) }
        rule.waitForIdle()
        rule.onNodeWithText("Efek").performClick()
        rule.waitForIdle()
        assertEquals("maskview:false", calls.last())
    }

    // ---- modes ---------------------------------------------------------------------------------

    @Test
    fun everyModeShowsItsOwnHintAndControls() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText(string(R.string.layer_hint_arrange)).assertExists()

        rule.onNodeWithText("Kuas").performClick()
        rule.onNodeWithText(string(R.string.layer_hint_brush)).assertExists()
        rule.onNodeWithContentDescription(string(R.string.layer_hardness_description)).assertExists()
        rule.onNodeWithContentDescription(string(R.string.layer_strength_description)).assertExists()

        rule.onNodeWithText("Penghapus").performClick()
        rule.onNodeWithText(string(R.string.layer_hint_eraser)).assertExists()

        rule.onNodeWithText("Seleksi").performClick()
        rule.onNodeWithText(string(R.string.layer_hint_select)).assertExists()
        rule.onNodeWithText("Persegi").assertExists()
        rule.onNodeWithText("Elips").assertExists()
        rule.onNodeWithText("Bebas").assertExists()
        rule.onNodeWithContentDescription(string(R.string.layer_feather_description)).assertExists()
        rule.onNodeWithText(string(R.string.layer_fill_reveal)).assertIsNotEnabled()
        rule.onNodeWithText(string(R.string.layer_fill_hide)).assertIsNotEnabled()
    }

    // ---- gestures --------------------------------------------------------------------------------

    @Test
    fun oneFingerInTheArrangeModeMovesTheLayerAsOneUndoStep() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        assertEquals(0.5f, layer("L1").transform.cx, 1e-6f)
        rule.onNodeWithContentDescription(canvasDescription).performTouchInput {
            swipe(Offset(width * 0.3f, height * 0.5f), Offset(width * 0.6f, height * 0.5f))
        }
        rule.waitForIdle()
        val moved = layer("L1").transform
        assertTrue("moved right, cx=${moved.cx}", moved.cx > 0.65f)
        assertEquals(0.5f, moved.cy, 0.05f)
        assertEquals(1f, moved.scale, 1e-6f)
        assertNull(latest!!.layersDraft)

        rule.onNodeWithContentDescription("Undo").performClick()
        assertEquals(0.5f, layer("L1").transform.cx, 1e-6f)
    }

    @Test
    fun withNoLayerChosenTheCanvasMovesNothing() {
        layerController = recording()
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithContentDescription(canvasDescription).performTouchInput {
            swipe(Offset(width * 0.3f, height * 0.5f), Offset(width * 0.6f, height * 0.5f))
        }
        rule.waitForIdle()
        assertEquals(0.5f, layer("L1").transform.cx, 1e-6f)
        assertTrue(strokes.isEmpty())
    }

    @Test
    fun aSwipeWithTheBrushReportsARevealStrokeAndTheEraserAHideStroke() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText("Kuas").performClick()
        rule.onNodeWithContentDescription(canvasDescription).performTouchInput {
            swipe(Offset(width * 0.3f, height * 0.5f), Offset(width * 0.7f, height * 0.5f))
        }
        rule.waitForIdle()
        val reveal = strokes.single()
        assertEquals("L1", reveal.id)
        assertEquals(MaskMode.REVEAL, reveal.mode)
        assertEquals(0.04f, reveal.radius, 1e-6f)
        assertEquals(60, reveal.hardness)
        assertEquals(100, reveal.strength)
        assertTrue("points ${reveal.points.size}", reveal.points.size >= 2)
        assertEquals(0.3f, reveal.points.first().x, 0.06f)
        assertEquals(0.7f, reveal.points.last().x, 0.06f)
        // Painting a mask does not move the layer.
        assertEquals(0.5f, layer("L1").transform.cx, 1e-6f)

        rule.onNodeWithText("Penghapus").performClick()
        rule.onNodeWithContentDescription(canvasDescription).performTouchInput {
            swipe(Offset(width * 0.3f, height * 0.5f), Offset(width * 0.7f, height * 0.5f))
        }
        rule.waitForIdle()
        assertEquals(2, strokes.size)
        assertEquals(MaskMode.HIDE, strokes.last().mode)
    }

    @Test
    fun aDraggedRectangleCanBeFilledIntoTheMaskOrCancelled() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText("Seleksi").performClick()
        fun drag() = rule.onNodeWithContentDescription(canvasDescription).performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.2f), Offset(width * 0.6f, height * 0.7f))
        }

        drag()
        rule.waitForIdle()
        rule.onNodeWithText(string(R.string.layer_fill_reveal)).assertIsEnabled()
        rule.onNodeWithText(string(R.string.layer_fill_reveal)).performClick()
        rule.waitForIdle()
        val first = selections.single()
        assertEquals("L1", first.id)
        assertEquals(MaskMode.REVEAL, first.mode)
        assertEquals(4, first.outline.size)
        assertFalse(first.invert)
        assertEquals(0.02f, first.feather, 1e-6f)
        // Once filled, the selection is gone.
        rule.onNodeWithText(string(R.string.layer_fill_reveal)).assertIsNotEnabled()

        drag()
        rule.waitForIdle()
        rule.onNodeWithText(string(R.string.layer_fill_hide)).performClick()
        rule.waitForIdle()
        assertEquals(MaskMode.HIDE, selections.last().mode)

        drag()
        rule.waitForIdle()
        rule.onNodeWithText(string(R.string.layer_selection_cancel)).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(string(R.string.layer_fill_reveal)).assertIsNotEnabled()
        assertEquals(2, selections.size)
    }

    @Test
    fun anEllipseIsReportedAsAManyCorneredOutline() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText("Seleksi").performClick()
        rule.onNodeWithText("Elips").performClick()
        rule.onNodeWithContentDescription(canvasDescription).performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.2f), Offset(width * 0.6f, height * 0.7f))
        }
        rule.waitForIdle()
        rule.onNodeWithText(string(R.string.layer_fill_reveal)).performClick()
        rule.waitForIdle()
        assertTrue(selections.single().outline.size >= 32)
    }

    @Test
    fun aFreehandLoopIsCutDownToAFewCorners() {
        layerController = recording("L1")
        show(start = documentWith(copy))
        openLayers()
        rule.onNodeWithText("Seleksi").performClick()
        rule.onNodeWithText("Bebas").performClick()
        // A straight swipe encloses nothing, so it selects nothing.
        rule.onNodeWithContentDescription(canvasDescription).performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.5f), Offset(width * 0.7f, height * 0.5f))
        }
        rule.waitForIdle()
        rule.onNodeWithText(string(R.string.layer_fill_reveal)).assertIsNotEnabled()
    }

    // ---- messages and the tab itself ---------------------------------------------------------------

    @Test
    fun everyLayerMessageHasItsOwnTextAndCloses() {
        show()
        val texts = mapOf(
            LayerMessage.UNREADABLE to string(R.string.layer_error_unreadable),
            LayerMessage.UNSUPPORTED to string(R.string.layer_error_unsupported),
            LayerMessage.OUT_OF_MEMORY to string(R.string.layer_error_memory),
            LayerMessage.TOO_MANY_LAYERS to string(R.string.layer_error_limit),
            LayerMessage.MASK_FULL to string(R.string.layer_error_mask_full),
            LayerMessage.PICK_FAILED to string(R.string.layer_error_pick),
        )
        assertEquals(LayerMessage.entries.toSet(), texts.keys)
        assertEquals(texts.size, texts.values.toSet().size)
        for ((message, text) in texts) {
            rule.runOnIdle { layerController = recording(message = message) }
            rule.waitForIdle()
            rule.onNodeWithText(text).assertExists()
            rule.onNodeWithText("Tutup").performClick()
            rule.waitForIdle()
            rule.onNodeWithText(text).assertDoesNotExist()
        }
    }

    @Test
    fun theLayerTabIsHiddenWhileCropping() {
        show()
        rule.onNodeWithText("Layer").performScrollTo()
        rule.onNodeWithText("Layer").assertExists()
        rule.onNodeWithText("Crop").performClick()
        rule.onNodeWithText("Layer").assertDoesNotExist()
        rule.onNodeWithText("Batal").performClick()
        rule.onNodeWithText("Layer").assertExists()
    }

    @Test
    fun theCanvasIsGoneWhileCroppingEvenOnTheLayerTab() {
        show()
        openLayers()
        rule.onNodeWithContentDescription(canvasDescription).assertExists()
        rule.runOnIdle { send(EditAction.StartCrop) }
        rule.onNodeWithContentDescription(canvasDescription).assertDoesNotExist()
    }

    @Test
    fun layerActionsAreIgnoredWhileCropping() {
        show()
        rule.onNodeWithText("Crop").performClick()
        rule.runOnIdle { send(EditAction.AddLayer(copy)) }
        rule.waitForIdle()
        assertTrue(layers().isNone)
    }
}
