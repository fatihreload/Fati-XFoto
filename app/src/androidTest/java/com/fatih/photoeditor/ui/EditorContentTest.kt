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
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.center
import androidx.compose.ui.test.height
import androidx.compose.ui.test.width
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.editor.EditorDocument
import com.fatih.photoeditor.data.LutInfo
import com.fatih.photoeditor.domain.lut.BuiltInLuts
import com.fatih.photoeditor.domain.model.AdjustmentKind
import com.fatih.photoeditor.domain.model.ColorGrading
import com.fatih.photoeditor.domain.model.EffectKind
import com.fatih.photoeditor.domain.model.Effects
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.HslBand
import com.fatih.photoeditor.domain.model.HslChannel
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.Wheel
import com.fatih.photoeditor.domain.model.WheelRange
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.engine.FilterThumbnails
import com.fatih.photoeditor.engine.SourceInfo
import com.fatih.photoeditor.ui.editor.EditorContent
import com.fatih.photoeditor.ui.editor.LutController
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
        lutMissing: Boolean = false,
        luts: LutController = LutController.None,
        thumbnails: FilterThumbnails? = null,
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
                            lutMissing = lutMissing,
                        ),
                        onAction = { document = document.reduce(it) },
                        onBack = {},
                        onRetry = {},
                        onExport = { exportClicks++ },
                        luts = luts,
                        filterThumbnails = thumbnails,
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

    // ---- Stage 3: colour grading ----------------------------------------------------

    private fun grading(): ColorGrading = latest!!.state.grading

    private fun openColour() {
        rule.onNodeWithText("Warna").performClick()
    }

    private fun builtInLuts() = LutController(
        choices = BuiltInLuts.ids.map { LutInfo(it, it, builtIn = true) },
    )

    @Test
    fun colourTabOpensOnTheHslSectionWithNothingToReset() {
        showPortrait()
        openColour()
        rule.onNodeWithContentDescription("Merah, Hue").assertExists()
        rule.onNodeWithContentDescription("Merah, Saturation").assertExists()
        rule.onNodeWithContentDescription("Merah, Luminance").assertExists()
        rule.onNodeWithText("Atur ulang bagian ini").assertIsNotEnabled()
        // Back to the transform tools.
        rule.onNodeWithText("Transform").performClick()
        rule.onNodeWithText("Putar kanan").assertIsEnabled()
    }

    @Test
    fun draggingAnHslSliderEditsTheGradingAndIsOneUndoStep() {
        showPortrait()
        openColour()
        rule.onNodeWithContentDescription("Merah, Saturation").performTouchInput { swipeRight() }

        assertTrue(
            "red saturation should have moved up",
            grading().hsl[HslBand.RED, HslChannel.SATURATION] > 50,
        )
        rule.onNodeWithContentDescription("Undo").assertIsEnabled()

        rule.onNodeWithContentDescription("Undo").performClick()
        assertTrue(grading().isNone)
        rule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
    }

    @Test
    fun anotherHslBandCanBePicked() {
        showPortrait()
        openColour()
        rule.onNodeWithText("Kuning").performClick()
        rule.onNodeWithContentDescription("Kuning, Hue").assertExists()
        rule.onNodeWithContentDescription("Merah, Hue").assertDoesNotExist()
    }

    @Test
    fun anEditedBandIsMarkedInTheList() {
        showPortrait()
        rule.runOnIdle {
            val edited = ColorGrading.None.copy(
                hsl = ColorGrading.None.hsl.with(HslBand.RED, HslChannel.HUE, 12),
            )
            send(EditAction.SetGrading(edited))
        }
        openColour()
        rule.onNodeWithText("Merah •").assertExists()
        rule.onNodeWithText("Kuning").assertExists()
    }

    @Test
    fun everySectionOpens() {
        showPortrait()
        openColour()

        rule.onNodeWithText("Kurva").performClick()
        rule.onNodeWithContentDescription("Editor kurva RGB, 2 titik").assertExists()

        rule.onNodeWithText("Roda").performClick()
        rule.onNodeWithContentDescription("Roda warna Bayangan. Seret untuk memilih warna.").assertExists()

        rule.onNodeWithText("Balance").performClick()
        rule.onNodeWithContentDescription("Bayangan, Cyan - Merah").assertExists()

        rule.onNodeWithText("LUT").performClick()
        rule.onNodeWithText("Tanpa LUT").assertExists()
        rule.onNodeWithText("Impor .cube").assertIsEnabled()

        rule.onNodeWithText("HSL").performClick()
        rule.onNodeWithContentDescription("Merah, Hue").assertExists()
    }

    @Test
    fun draggingOnTheCurveMakesAPointAndIsOneUndoStep() {
        showPortrait()
        openColour()
        rule.onNodeWithText("Kurva").performClick()
        rule.onNodeWithContentDescription("Editor kurva RGB, 2 titik").performTouchInput {
            // From the middle of the straight line, upwards: a third point appears there.
            swipe(start = center, end = Offset(center.x, center.y - 40f))
        }
        val master = grading().curves.master
        assertEquals(3, master.points.size)
        assertTrue("the new point should lie above the diagonal", master.points[1].y > master.points[1].x)

        rule.onNodeWithContentDescription("Undo").performClick()
        assertTrue(grading().curves.master.isIdentity)
    }

    @Test
    fun resetCurveRestoresAStraightLine() {
        showPortrait()
        rule.runOnIdle {
            val curved = ColorGrading.None.curves.master.insert(500, 700)
            send(EditAction.SetGrading(ColorGrading.None.copy(curves = ColorGrading.None.curves.copy(master = curved))))
        }
        openColour()
        rule.onNodeWithText("Kurva").performClick()
        rule.onNodeWithContentDescription("Editor kurva RGB, 3 titik").assertExists()
        rule.onNodeWithText("Atur ulang kurva ini").assertIsEnabled()
        rule.onNodeWithText("Atur ulang kurva ini").performClick()
        assertTrue(grading().curves.master.isIdentity)
    }

    @Test
    fun tappingTheWheelPicksAColourAndCommitsIt() {
        showPortrait()
        openColour()
        rule.onNodeWithText("Roda").performClick()
        rule.onNodeWithContentDescription("Roda warna Bayangan. Seret untuk memilih warna.").performTouchInput {
            // Four fifths of the way to the right edge: hue 0 (east), strongly saturated.
            click(Offset(width * 0.9f, height * 0.5f))
        }
        val shadows = grading().wheels.shadows
        assertTrue("saturation was ${shadows.saturation}", shadows.saturation in 60..100)
        // East is hue 0; a touch a pixel off the centre line may round to either side of it.
        assertTrue("hue was ${shadows.hue}", shadows.hue <= 3 || shadows.hue >= 357)
        rule.onNodeWithContentDescription("Undo").assertIsEnabled()
    }

    @Test
    fun resetOnTheWheelsClearsOnlyTheSelectedWheel() {
        showPortrait()
        rule.runOnIdle {
            val tinted = ColorGrading.None.wheels
                .with(WheelRange.SHADOWS, Wheel(200, 40, 0))
                .with(WheelRange.HIGHLIGHTS, Wheel(30, 50, 0))
            send(EditAction.SetGrading(ColorGrading.None.copy(wheels = tinted)))
        }
        openColour()
        rule.onNodeWithText("Roda").performClick()
        rule.onNodeWithText("Atur ulang bagian ini").performClick()
        assertTrue(grading().wheels.shadows.isNone)
        assertEquals(Wheel(30, 50, 0), grading().wheels.highlights)
    }

    @Test
    fun theBalanceSwitchTurnsLuminosityKeepingOff() {
        showPortrait()
        openColour()
        rule.onNodeWithText("Balance").performClick()
        assertTrue(grading().balance.preserveLuminosity)
        rule.onNodeWithContentDescription("Jaga kecerahan").performClick()
        assertEquals(false, grading().balance.preserveLuminosity)
        rule.onNodeWithContentDescription("Undo").assertIsEnabled()
    }

    @Test
    fun aBuiltInLookCanBeChosenTunedAndRemoved() {
        // The list comes from outside, like the real screen; the choice is stored by the editor.
        show(width = 360, height = 640, luts = builtInLuts())
        openColour()
        rule.onNodeWithText("LUT").performClick()
        rule.onNodeWithText("Intensitas").assertDoesNotExist()

        rule.onNodeWithText("Tanpa LUT").assertIsSelected()
        rule.onNodeWithText("Sinematik").performClick()
        assertEquals("builtin:cinematic", grading().lut?.id)
        assertEquals(100, grading().lut?.strength)
        rule.onNodeWithText("Sinematik").assertIsSelected()
        rule.onNodeWithText("Tanpa LUT").assertIsNotSelected()
        rule.onNodeWithText("Intensitas").assertExists()

        rule.onNodeWithContentDescription("Intensitas").performTouchInput { click(Offset(width * 0.5f, height * 0.5f)) }
        val strength = grading().lut!!.strength
        assertTrue("strength was $strength", strength in 30..70)

        rule.onNodeWithText("Tanpa LUT").performClick()
        assertEquals(null, grading().lut)
    }

    @Test
    fun theMissingLookBannerAppears() {
        val message = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.lut_missing)
        show(lutMissing = true)
        rule.onNodeWithText(message).assertExists()
    }

    @Test
    fun aMissingLookLeavesNoLookSelectedButKeepsTheStrengthControl() {
        show(width = 360, height = 640, luts = builtInLuts())
        rule.runOnIdle {
            send(EditAction.SetGrading(ColorGrading.None.copy(lut = LutSelection("u-gone", 80))))
        }
        openColour()
        rule.onNodeWithText("LUT").performClick()
        rule.onNodeWithText("Intensitas").assertExists()
        rule.onNodeWithText("Tanpa LUT").assertIsNotSelected()
        rule.onNodeWithText("Sinematik").assertIsNotSelected()
        assertEquals("u-gone", grading().lut?.id)
    }

    @Test
    fun colourTabIsHiddenWhileCropping() {
        showPortrait()
        rule.onNodeWithText("Warna").assertExists()
        rule.onNodeWithText("Crop").performClick()
        rule.onNodeWithText("Warna").assertDoesNotExist()
        rule.onNodeWithText("Batal").performClick()
        rule.onNodeWithText("Warna").assertExists()
    }

    @Test
    fun colourEditsAreIgnoredWhileCropping() {
        showPortrait()
        rule.onNodeWithText("Crop").performClick()
        rule.runOnIdle {
            send(EditAction.GradeLive(ColorGrading.None.copy(hsl = ColorGrading.None.hsl.with(HslBand.RED, HslChannel.HUE, 10))))
            send(EditAction.GradeCommit)
        }
        rule.waitForIdle()
        assertTrue(grading().isNone)
    }

    @Test
    fun landscapeColourPanelFillsTheSidePanel() {
        showLandscape()
        openColour()
        rule.onNodeWithContentDescription("Merah, Hue").assertExists()
        rule.onNodeWithText("Roda").performClick()
        rule.onNodeWithContentDescription("Roda warna Bayangan. Seret untuk memilih warna.").assertExists()
        rule.onNodeWithText("Kurva").performClick()
        rule.onNodeWithContentDescription("Editor kurva RGB, 2 titik").assertExists()
    }

    @Test
    fun aGradingAloneEnablesTheTopBarReset() {
        showPortrait()
        rule.onNodeWithContentDescription("Reset").assertIsNotEnabled()
        rule.runOnIdle {
            send(EditAction.SetGrading(ColorGrading.None.copy(lut = LutSelection("builtin:faded", 100))))
        }
        rule.onNodeWithContentDescription("Reset").assertIsEnabled()
        rule.onNodeWithContentDescription("Reset").performClick()
        assertTrue(latest!!.state.isOriginal)
    }

    // ---- Stage 4: filters and effects -----------------------------------------------------

    private fun effects(): Effects = latest!!.state.effects

    private fun filter(): FilterSelection? = latest!!.state.filter

    private fun openEffects() {
        rule.onNodeWithText("Efek").performClick()
    }

    @Test
    fun effectsTabOpensOnTheFilterSectionWithNoFilterChosen() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Tanpa filter").assertIsSelected()
        rule.onNodeWithText("Sinematik").assertIsNotSelected()
        // No strength control until a filter is chosen.
        rule.onNodeWithContentDescription("Intensitas filter").assertDoesNotExist()
        rule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        // Back to the transform tools.
        rule.onNodeWithText("Transform").performClick()
        rule.onNodeWithText("Putar kanan").assertIsEnabled()
    }

    @Test
    fun choosingAFilterIsOneUndoStepAndShowsItsStrength() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Sinematik").performClick()
        assertEquals(FilterSelection("cinematic", 100), filter())
        rule.onNodeWithText("Sinematik").assertIsSelected()
        rule.onNodeWithText("Tanpa filter").assertIsNotSelected()
        rule.onNodeWithContentDescription("Intensitas filter").assertExists()
        rule.onNodeWithContentDescription("Reset").assertIsEnabled()

        rule.onNodeWithContentDescription("Undo").performClick()
        assertEquals(null, filter())
        rule.onNodeWithText("Tanpa filter").assertIsSelected()
        rule.onNodeWithContentDescription("Intensitas filter").assertDoesNotExist()
    }

    @Test
    fun theNoFilterCardRemovesTheFilter() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Hangat").performClick()
        assertEquals("warm", filter()?.id)
        rule.onNodeWithText("Tanpa filter").performClick()
        assertEquals(null, filter())
    }

    @Test
    fun draggingTheStrengthIsOneUndoStep() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Dingin").performClick()
        rule.onNodeWithContentDescription("Intensitas filter").performTouchInput { swipeLeft() }
        assertTrue("strength ${filter()?.strength}", filter()!!.strength < 50)
        rule.onNodeWithContentDescription("Undo").performClick()
        assertEquals(FilterSelection("cool", 100), filter())
    }

    @Test
    fun anotherFilterKeepsTheStrengthAlreadyChosen() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Dingin").performClick()
        rule.runOnIdle {
            send(EditAction.FilterStrengthLive(40))
            send(EditAction.FilterStrengthCommit)
        }
        rule.onNodeWithText("Hangat").performClick()
        assertEquals(FilterSelection("warm", 40), filter())
    }

    @Test
    fun theFilterSectionIsMarkedWhenAFilterIsOn() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Filter").assertExists()
        rule.onNodeWithText("Hangat").performClick()
        rule.onNodeWithText("Filter •").assertExists()
    }

    @Test
    fun draggingADetailSliderEditsTheEffectsAndIsOneUndoStep() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Detail").performClick()
        rule.onNodeWithText("Atur ulang bagian ini").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Clarity").performTouchInput { swipeRight() }
        assertTrue("clarity ${effects()[EffectKind.CLARITY]}", effects()[EffectKind.CLARITY] > 50)
        rule.onNodeWithContentDescription("Undo").assertIsEnabled()
        rule.onNodeWithText("Atur ulang bagian ini").assertIsEnabled()

        rule.onNodeWithContentDescription("Undo").performClick()
        assertTrue(effects().isNone)
        rule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
    }

    @Test
    fun theDetailSectionHasAllFiveSliders() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Detail").performClick()
        for (name in listOf("Clarity", "Texture", "Dehaze", "Sharpness", "Noise reduction")) {
            rule.onNodeWithContentDescription(name).assertExists()
        }
    }

    @Test
    fun sharpnessAndNoiseReductionStartAtZeroAndGoUp() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Detail").performClick()
        rule.onNodeWithContentDescription("Sharpness").performTouchInput { swipeRight() }
        rule.onNodeWithContentDescription("Noise reduction").performTouchInput { swipeRight() }
        assertTrue(effects()[EffectKind.SHARPNESS] > 50)
        assertTrue(effects()[EffectKind.NOISE_REDUCTION] > 50)
    }

    @Test
    fun resetOnTheDetailSectionKeepsVignetteAndGrain() {
        showPortrait()
        openEffects()
        rule.runOnIdle {
            send(
                EditAction.SetEffects(
                    Effects.None
                        .with(EffectKind.CLARITY, 40)
                        .with(EffectKind.VIGNETTE, -30)
                        .with(EffectKind.GRAIN, 20),
                ),
            )
        }
        rule.onNodeWithText("Detail •").performClick()
        rule.onNodeWithText("Atur ulang bagian ini").performClick()
        assertEquals(0, effects()[EffectKind.CLARITY])
        assertEquals(-30, effects()[EffectKind.VIGNETTE])
        assertEquals(20, effects()[EffectKind.GRAIN])
    }

    @Test
    fun theVignetteSectionHasAmountMidpointAndFeather() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Vignette").performClick()
        rule.onNodeWithContentDescription("Jumlah vignette").assertExists()
        rule.onNodeWithContentDescription("Titik tengah vignette").assertExists()
        rule.onNodeWithContentDescription("Kelembutan vignette").assertExists()
        rule.onNodeWithContentDescription("Jumlah vignette").performTouchInput { swipeLeft() }
        assertTrue("vignette ${effects()[EffectKind.VIGNETTE]}", effects()[EffectKind.VIGNETTE] < -50)
    }

    @Test
    fun resetOnTheVignetteSectionRestoresTheShapeSlidersToTheirStart() {
        showPortrait()
        openEffects()
        rule.runOnIdle {
            send(
                EditAction.SetEffects(
                    Effects.None
                        .with(EffectKind.VIGNETTE, -60)
                        .with(EffectKind.VIGNETTE_MIDPOINT, 10)
                        .with(EffectKind.VIGNETTE_FEATHER, 90)
                        .with(EffectKind.GRAIN, 20),
                ),
            )
        }
        rule.onNodeWithText("Vignette •").performClick()
        rule.onNodeWithText("Atur ulang bagian ini").performClick()
        assertEquals(0, effects()[EffectKind.VIGNETTE])
        assertEquals(EffectKind.VIGNETTE_MIDPOINT.default, effects()[EffectKind.VIGNETTE_MIDPOINT])
        assertEquals(EffectKind.VIGNETTE_FEATHER.default, effects()[EffectKind.VIGNETTE_FEATHER])
        assertEquals(20, effects()[EffectKind.GRAIN])
    }

    @Test
    fun theGrainSectionHasAmountAndSize() {
        showPortrait()
        openEffects()
        rule.onNodeWithText("Grain").performClick()
        rule.onNodeWithContentDescription("Jumlah grain").performTouchInput { swipeRight() }
        rule.onNodeWithContentDescription("Ukuran grain").assertExists()
        assertTrue(effects()[EffectKind.GRAIN] > 50)
    }

    @Test
    fun anEffectAloneEnablesTheTopBarReset() {
        showPortrait()
        rule.onNodeWithContentDescription("Reset").assertIsNotEnabled()
        rule.runOnIdle { send(EditAction.SetEffects(Effects.None.with(EffectKind.GRAIN, 10))) }
        rule.onNodeWithContentDescription("Reset").assertIsEnabled()
        rule.onNodeWithContentDescription("Reset").performClick()
        assertTrue(latest!!.state.isOriginal)
    }

    @Test
    fun effectsTabIsHiddenWhileCropping() {
        showPortrait()
        rule.onNodeWithText("Efek").assertExists()
        rule.onNodeWithText("Crop").performClick()
        rule.onNodeWithText("Efek").assertDoesNotExist()
        rule.onNodeWithText("Batal").performClick()
        rule.onNodeWithText("Efek").assertExists()
    }

    @Test
    fun effectEditsAreIgnoredWhileCropping() {
        showPortrait()
        rule.onNodeWithText("Crop").performClick()
        rule.runOnIdle {
            send(EditAction.SetFilter(FilterSelection("bw", 100)))
            send(EditAction.EffectLive(EffectKind.CLARITY, 50))
            send(EditAction.EffectCommit)
        }
        rule.waitForIdle()
        assertEquals(null, filter())
        assertTrue(effects().isNone)
    }

    @Test
    fun allFourTabsFitTheLandscapeSidePanel() {
        showLandscape()
        for (name in listOf("Transform", "Sesuaikan", "Warna", "Efek")) rule.onNodeWithText(name).assertExists()
    }

    @Test
    fun landscapeEffectsPanelListsFiltersAndSections() {
        showLandscape()
        openEffects()
        rule.onNodeWithText("Tanpa filter").assertExists()
        rule.onNodeWithText("Makanan").performScrollTo().performClick()
        assertEquals("food", filter()?.id)
        rule.onNodeWithContentDescription("Intensitas filter").assertExists()
        rule.onNodeWithText("Detail").performClick()
        rule.onNodeWithContentDescription("Clarity").assertExists()
    }

    @Test
    fun theFilterStripWorksWithThumbnails() {
        val edge = 16
        val small = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
        val thumbnails = FilterThumbnails(
            small,
            com.fatih.photoeditor.domain.filter.FilterCatalog.all.associate { it.id to small },
        )
        show(width = 360, height = 640, thumbnails = thumbnails)
        openEffects()
        rule.onNodeWithText("Sinematik").performClick()
        assertEquals("cinematic", filter()?.id)
        rule.onNodeWithText("Sinematik").assertIsSelected()
    }

    @Test
    fun aSavedFilterAndEffectsShowWhenTheEditorOpens() {
        // The same document as after resuming an edit: the cards and sliders show what was saved.
        val saved = com.fatih.photoeditor.domain.model.EditState(
            effects = Effects.None.with(EffectKind.TEXTURE, 35),
            filter = FilterSelection("moody", 70),
        )
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        rule.setContent {
            PhotoEditorTheme {
                Box(modifier = Modifier.size(360.dp, 640.dp)) {
                    EditorContent(
                        state = EditorUiState.Ready(
                            preview = bitmap,
                            info = SourceInfo(40, 20, Orientation.Identity, "test.jpg"),
                            document = EditorDocument.open(40, 20, saved),
                        ),
                        onAction = {},
                        onBack = {},
                        onRetry = {},
                        onExport = {},
                    )
                }
            }
        }
        openEffects()
        rule.onNodeWithText("Moody").assertIsSelected()
        rule.onNodeWithContentDescription("Intensitas filter").assertExists()
        rule.onNodeWithText("Detail •").assertExists()
    }
}
