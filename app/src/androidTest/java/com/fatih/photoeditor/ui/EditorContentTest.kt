package com.fatih.photoeditor.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.editor.EditorDocument
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.engine.SourceInfo
import com.fatih.photoeditor.ui.editor.EditorContent
import com.fatih.photoeditor.ui.editor.EditorUiState
import com.fatih.photoeditor.ui.theme.PhotoEditorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EditorContentTest {

    @get:Rule
    val rule = createComposeRule()

    private var exportClicks = 0
    private var latest: EditorDocument? = null
    private var send: (EditAction) -> Unit = {}

    /**
     * [width] x [height] in dp fixes the layout (portrait or landscape) whatever the
     * device is; without them the editor fills the screen as before.
     */
    private fun show(
        width: Int? = null,
        height: Int = 0,
        display: Bitmap? = null,
        warning: Boolean = false,
    ) {
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        val info = SourceInfo(40, 20, Orientation.Identity, "test.jpg")
        rule.setContent {
            var document by remember { mutableStateOf(EditorDocument.open(40, 20)) }
            latest = document
            send = { document = document.reduce(it) }
            PhotoEditorTheme {
                Box(
                    modifier = if (width == null) Modifier.fillMaxSize() else Modifier.size(width.dp, height.dp),
                ) {
                    EditorContent(
                        state = EditorUiState.Ready(
                            preview = bitmap,
                            info = info,
                            document = document,
                            display = display ?: bitmap,
                            previewWarning = warning,
                        ),
                        onAction = { document = document.reduce(it) },
                        onBack = {},
                        onRetry = {},
                        onExport = { exportClicks++ },
                    )
                }
            }
        }
    }

    private fun showPortrait() = show(width = 360, height = 640)

    private fun showLandscape() = show(width = 400, height = 300)

    /** A finished slider move: what the UI does when a finger is dragged and lifted. */
    private fun move(kind: AdjustmentKind, value: Int) {
        rule.runOnIdle {
            send(EditAction.AdjustLive(kind, value))
            send(EditAction.AdjustCommit)
        }
    }

    private fun adjustment(kind: AdjustmentKind): Int = latest!!.state.adjustments[kind]

    @Test
    fun rotateThenUndoThenRedo() {
        show()
        rule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Reset").assertIsNotEnabled()

        rule.onNodeWithText("Putar kanan").performClick()
        rule.onNodeWithContentDescription("Undo").assertIsEnabled()
        rule.onNodeWithContentDescription("Reset").assertIsEnabled()
        assertEquals(Orientation.RotateRight, latest?.state?.orientation)

        rule.onNodeWithContentDescription("Undo").performClick()
        assertEquals(Orientation.Identity, latest?.state?.orientation)
        rule.onNodeWithContentDescription("Redo").assertIsEnabled()
        rule.onNodeWithContentDescription("Redo").performClick()
        assertEquals(Orientation.RotateRight, latest?.state?.orientation)
    }

    @Test
    fun cropToolOpensAndCancelsWithoutChangingThePhoto() {
        show()
        rule.onNodeWithText("Crop").performClick()
        rule.onNodeWithText("Terapkan").assertIsEnabled()
        rule.onNodeWithText("Batal").performClick()
        rule.onNodeWithText("Putar kiri").assertIsEnabled()
        assertEquals(true, latest?.state?.isOriginal)
    }

    @Test
    fun squareCropIsApplied() {
        show()
        rule.onNodeWithText("Crop").performClick()
        rule.onNodeWithText("1:1").performClick()
        rule.onNodeWithText("Terapkan").performClick()
        val crop = latest!!.state.crop
        assertEquals(1f, (crop.width * 40f) / (crop.height * 20f), 0.01f)
    }

    @Test
    fun exportButtonIsWired() {
        show()
        rule.onNodeWithText("Export").performClick()
        assertEquals(1, exportClicks)
    }

    // ---- Stage 2: adjustments -------------------------------------------------------

    @Test
    fun adjustTabShowsTheFirstSliderAtZero() {
        showPortrait()
        rule.onNodeWithText("Sesuaikan").performClick()
        rule.onNodeWithContentDescription("Exposure").assertExists()
        rule.onNodeWithText("Atur ulang semua").assertIsNotEnabled()
        // Back to the transform tools.
        rule.onNodeWithText("Transform").performClick()
        rule.onNodeWithText("Putar kanan").assertIsEnabled()
    }

    @Test
    fun draggingASliderEditsThePhotoAndIsOneUndoStep() {
        showPortrait()
        rule.onNodeWithText("Sesuaikan").performClick()
        rule.onNodeWithContentDescription("Exposure").performTouchInput { swipeRight() }

        assertTrue("exposure should have moved up", adjustment(AdjustmentKind.EXPOSURE) > 50)
        rule.onNodeWithContentDescription("Undo").assertIsEnabled()

        rule.onNodeWithContentDescription("Undo").performClick()
        assertEquals(0, adjustment(AdjustmentKind.EXPOSURE))
        rule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
    }

    @Test
    fun anotherSliderCanBePicked() {
        showPortrait()
        rule.onNodeWithText("Sesuaikan").performClick()
        rule.onNodeWithText("Contrast").performClick()
        rule.onNodeWithContentDescription("Contrast").assertExists()
        rule.onNodeWithContentDescription("Exposure").assertDoesNotExist()
    }

    @Test
    fun theChipShowsTheValueInRealUnits() {
        showPortrait()
        move(AdjustmentKind.EXPOSURE, 50)
        rule.onNodeWithText("Sesuaikan").performClick()
        rule.onNodeWithText("Exposure +1.0 EV").assertExists()
        rule.onNodeWithText("+1.0 EV").assertExists()
    }

    @Test
    fun tappingTheValueResetsOnlyThatSlider() {
        showPortrait()
        move(AdjustmentKind.EXPOSURE, 50)
        move(AdjustmentKind.CONTRAST, 20)
        rule.onNodeWithText("Sesuaikan").performClick()

        rule.onNodeWithText("+1.0 EV").performClick()
        assertEquals(0, adjustment(AdjustmentKind.EXPOSURE))
        assertEquals(20, adjustment(AdjustmentKind.CONTRAST))
    }

    @Test
    fun resetAllIsOneUndoStepAndKeepsGeometry() {
        showPortrait()
        rule.onNodeWithText("Putar kanan").performClick()
        move(AdjustmentKind.EXPOSURE, 50)
        move(AdjustmentKind.CONTRAST, 20)
        rule.onNodeWithText("Sesuaikan").performClick()

        rule.onNodeWithText("Atur ulang semua").assertIsEnabled()
        rule.onNodeWithText("Atur ulang semua").performClick()
        assertTrue(latest!!.state.adjustments.isNone)
        assertEquals(Orientation.RotateRight, latest!!.state.orientation)

        rule.onNodeWithContentDescription("Undo").performClick()
        assertEquals(50, adjustment(AdjustmentKind.EXPOSURE))
        assertEquals(20, adjustment(AdjustmentKind.CONTRAST))
    }

    @Test
    fun anAdjustmentAloneEnablesTheTopBarReset() {
        showPortrait()
        rule.onNodeWithContentDescription("Reset").assertIsNotEnabled()
        move(AdjustmentKind.SATURATION, -40)
        rule.onNodeWithContentDescription("Reset").assertIsEnabled()
        rule.onNodeWithContentDescription("Reset").performClick()
        assertTrue(latest!!.state.isOriginal)
    }

    @Test
    fun tabsAreHiddenWhileCropping() {
        showPortrait()
        rule.onNodeWithText("Sesuaikan").assertExists()
        rule.onNodeWithText("Crop").performClick()
        rule.onNodeWithText("Sesuaikan").assertDoesNotExist()
        rule.onNodeWithText("Batal").performClick()
        rule.onNodeWithText("Sesuaikan").assertExists()
    }

    @Test
    fun landscapeListsEverySlider() {
        showLandscape()
        rule.onNodeWithText("Sesuaikan").performClick()
        for (name in listOf(
            "Exposure", "Brightness", "Contrast", "Highlights", "Shadows", "Whites",
            "Blacks", "Saturation", "Vibrance", "Temperature", "Tint",
        )) {
            rule.onNodeWithContentDescription(name).assertExists()
        }
    }

    @Test
    fun theWarningAppearsWhenThePreviewCouldNotBeAdjusted() {
        val message = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.adjust_preview_failed)
        show(warning = true)
        rule.onNodeWithText(message).assertExists()
    }

    @Test
    fun aReducedPictureDoesNotBreakThePreviewOrCropping() {
        // While a slider is dragged the picture drawn is smaller than the decoded preview.
        show(display = Bitmap.createBitmap(20, 10, Bitmap.Config.ARGB_8888))
        rule.onNodeWithText("Putar kanan").performClick()
        assertEquals(Orientation.RotateRight, latest?.state?.orientation)
        rule.onNodeWithText("Crop").performClick()
        rule.onNodeWithText("Terapkan").assertIsEnabled()
    }
}
