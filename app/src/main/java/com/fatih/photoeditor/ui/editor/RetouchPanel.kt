package com.fatih.photoeditor.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.fatih.photoeditor.ui.components.GlassButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.fatih.photoeditor.ui.components.GlassOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fatih.photoeditor.R
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.model.Retouch
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool

/**
 * What the Retus tab remembers: the chosen tool, the brush size and the strength (kept across
 * rotation), and where a copy comes from (not kept; it belongs to the way the photo is turned now).
 */
class RetouchSelection internal constructor(
    private val toolState: MutableIntState,
    private val sizeState: MutableIntState,
    private val strengthState: MutableIntState,
) {
    var tool: RetouchTool
        get() = RetouchTool.entries[toolState.intValue.coerceIn(0, RetouchTool.entries.lastIndex)]
        private set(value) { toolState.intValue = value.ordinal }

    /** Brush radius in thousandths of the photo's long side. */
    var sizePermille: Int
        get() = sizeState.intValue.coerceIn(MIN_SIZE, MAX_SIZE)
        set(value) { sizeState.intValue = value.coerceIn(MIN_SIZE, MAX_SIZE) }

    var strength: Int
        get() = strengthState.intValue.coerceIn(MIN_STRENGTH, 100)
        set(value) { strengthState.intValue = value.coerceIn(MIN_STRENGTH, 100) }

    val radius: Float get() = sizePermille / 1000f

    /** The next tap on the photo picks the source of a copy. */
    var choosingSource by mutableStateOf(false)

    /** A source picked by a tap, as a fraction of the turned picture, waiting for the first stroke. */
    var sourceAnchor by mutableStateOf<Offset?>(null)

    /** Once the first stroke is painted: how far the source lies from where it is painted, as fractions. */
    var sourceOffset by mutableStateOf<Offset?>(null)

    val hasSource: Boolean get() = sourceAnchor != null || sourceOffset != null

    /** A stroke was tried without a source. */
    var missingSourceTried by mutableStateOf(false)

    fun select(next: RetouchTool) {
        if (next == tool) return
        tool = next
        sizePermille = defaultSize(next)
        strength = defaultStrength(next)
        choosingSource = false
        missingSourceTried = false
    }

    fun clearSource() {
        choosingSource = false
        sourceAnchor = null
        sourceOffset = null
        missingSourceTried = false
    }

    companion object {
        const val MIN_SIZE = 5
        const val MAX_SIZE = 100
        const val MIN_STRENGTH = 5

        fun defaultSize(tool: RetouchTool): Int = when (tool) {
            RetouchTool.SMOOTH -> 40
            RetouchTool.ACNE -> 40
            RetouchTool.BLEMISH -> 15
            RetouchTool.WRINKLE -> 25
            RetouchTool.TEETH -> 15
            RetouchTool.EYES -> 20
            RetouchTool.FACE -> 30
            RetouchTool.CLONE -> 30
            RetouchTool.HEAL -> 25
            RetouchTool.ERASER -> 30
            RetouchTool.DODGE, RetouchTool.BURN -> 24
            RetouchTool.LIP_TINT, RetouchTool.BLUSH -> 18
            RetouchTool.SKIN_TONE -> 40
            RetouchTool.HAIR -> 35
            RetouchTool.BRIGHTEN -> 30
            RetouchTool.HIDE_FACE -> 35
            RetouchTool.PUSH, RetouchTool.TWIRL_CW, RetouchTool.TWIRL_CCW, RetouchTool.RESTORE -> 40
            RetouchTool.SHRINK, RetouchTool.GROW -> 40
        }

        fun defaultStrength(tool: RetouchTool): Int = when (tool) {
            RetouchTool.SMOOTH, RetouchTool.WRINKLE, RetouchTool.EYES, RetouchTool.FACE -> 60
            RetouchTool.ACNE -> 80
            RetouchTool.TEETH -> 70
            RetouchTool.BLEMISH, RetouchTool.CLONE, RetouchTool.HEAL, RetouchTool.ERASER -> 100
            RetouchTool.DODGE, RetouchTool.BURN -> 55
            RetouchTool.LIP_TINT, RetouchTool.BLUSH -> 45
            RetouchTool.SKIN_TONE, RetouchTool.HAIR -> 50
            RetouchTool.BRIGHTEN -> 50
            RetouchTool.HIDE_FACE -> 60
            RetouchTool.PUSH -> 60
            RetouchTool.TWIRL_CW, RetouchTool.TWIRL_CCW -> 50
            RetouchTool.RESTORE -> 100
            RetouchTool.SHRINK, RetouchTool.GROW -> 50
        }
    }
}

@Composable
fun rememberRetouchSelection(): RetouchSelection {
    val tool = rememberSaveable { mutableIntStateOf(RetouchTool.SMOOTH.ordinal) }
    val size = rememberSaveable { mutableIntStateOf(RetouchSelection.defaultSize(RetouchTool.SMOOTH)) }
    val strength = rememberSaveable { mutableIntStateOf(RetouchSelection.defaultStrength(RetouchTool.SMOOTH)) }
    return remember(tool, size, strength) { RetouchSelection(tool, size, strength) }
}

/**
 * What the retouching needs from the editor: how to add a stroke or the faces, and what to say.
 * [None] does nothing, for tests of the screen on its own.
 */
class RetouchController(
    val busy: Boolean = false,
    val message: RetouchMessage? = null,
    val onStroke: (RetouchTool, List<RetouchPoint>, Float, Int, RetouchPoint?) -> Unit = { _, _, _, _, _ -> },
    val onFaces: (Int) -> Unit = {},
    val onDismissMessage: () -> Unit = {},
) {
    companion object {
        val None = RetouchController()
    }
}

/** The Retus tab: tools, brush and strength, and the buttons the chosen tool needs. */
@Composable
fun RetouchPanel(
    selection: RetouchSelection,
    retouch: Retouch,
    controller: RetouchController,
    onAction: (EditAction) -> Unit,
    landscape: Boolean,
    maxHeight: Dp,
) {
    val sizing = if (landscape) Modifier.fillMaxSize() else Modifier.heightIn(max = maxHeight)
    val tool = selection.tool
    Column(modifier = sizing.verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 8.dp)) {
        ChipRow(
            items = RetouchTool.entries,
            selected = tool,
            label = { it.label() },
            onSelect = { selection.select(it) },
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Hint(stringResource(tool.hint()), Modifier.padding(top = 8.dp))
            if (tool != RetouchTool.FACE) {
                GradeSlider(
                    label = stringResource(R.string.retouch_size),
                    description = stringResource(R.string.retouch_size_description),
                    value = selection.sizePermille,
                    min = RetouchSelection.MIN_SIZE,
                    max = RetouchSelection.MAX_SIZE,
                    valueText = "%.1f%%".format(java.util.Locale.US, selection.sizePermille / 10f),
                    snapToZero = false,
                    onLive = { selection.sizePermille = it },
                    onFinish = {},
                )
            }
            if (tool != RetouchTool.RESTORE) {
                GradeSlider(
                    label = stringResource(R.string.retouch_strength),
                    description = stringResource(R.string.retouch_strength_description),
                    value = selection.strength,
                    min = RetouchSelection.MIN_STRENGTH,
                    max = 100,
                    valueText = selection.strength.toString(),
                    snapToZero = false,
                    onLive = { selection.strength = it },
                    onFinish = {},
                )
            }
            when (tool) {
                RetouchTool.CLONE, RetouchTool.HEAL -> SourceControls(selection)
                RetouchTool.FACE -> Button(
                    onClick = { controller.onFaces(selection.strength) },
                    enabled = !controller.busy,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Text(stringResource(R.string.retouch_detect_faces))
                }
                else -> Unit
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (retouch.isNone) {
                        stringResource(R.string.retouch_steps_none)
                    } else {
                        stringResource(R.string.retouch_steps, retouch.ops.size)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (controller.busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.retouch_working),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp),
                    )
                }
                TextButton(
                    onClick = { onAction(EditAction.ResetRetouch) },
                    enabled = !retouch.isNone,
                ) {
                    Text(stringResource(R.string.retouch_clear))
                }
            }
        }
    }
}

@Composable
private fun SourceControls(selection: RetouchSelection) {
    val status = when {
        selection.choosingSource -> R.string.retouch_choosing_source
        selection.hasSource -> R.string.retouch_source_ready
        selection.missingSourceTried -> R.string.retouch_source_missing
        else -> null
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(onClick = {
            selection.sourceAnchor = null
            selection.sourceOffset = null
            selection.missingSourceTried = false
            selection.choosingSource = true
        }) {
            Text(stringResource(R.string.retouch_pick_source))
        }
        if (status != null) {
            Text(
                text = stringResource(status),
                style = MaterialTheme.typography.labelMedium,
                color = if (selection.missingSourceTried && !selection.hasSource) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RetouchTool.label(): String = stringResource(
    when (this) {
        RetouchTool.SMOOTH -> R.string.retouch_tool_smooth
        RetouchTool.ACNE -> R.string.retouch_tool_acne
        RetouchTool.BLEMISH -> R.string.retouch_tool_blemish
        RetouchTool.WRINKLE -> R.string.retouch_tool_wrinkle
        RetouchTool.TEETH -> R.string.retouch_tool_teeth
        RetouchTool.EYES -> R.string.retouch_tool_eyes
        RetouchTool.FACE -> R.string.retouch_tool_face
        RetouchTool.CLONE -> R.string.retouch_tool_clone
        RetouchTool.HEAL -> R.string.retouch_tool_heal
        RetouchTool.ERASER -> R.string.retouch_tool_eraser
        RetouchTool.DODGE -> R.string.retouch_tool_dodge
        RetouchTool.BURN -> R.string.retouch_tool_burn
        RetouchTool.LIP_TINT -> R.string.retouch_tool_lip_tint
        RetouchTool.BLUSH -> R.string.retouch_tool_blush
        RetouchTool.SKIN_TONE -> R.string.retouch_tool_skin_tone
        RetouchTool.HAIR -> R.string.retouch_tool_hair
        RetouchTool.BRIGHTEN -> R.string.retouch_tool_brighten
        RetouchTool.HIDE_FACE -> R.string.retouch_tool_hide_face
        RetouchTool.SHRINK -> R.string.retouch_tool_shrink
        RetouchTool.GROW -> R.string.retouch_tool_grow
        RetouchTool.PUSH -> R.string.retouch_tool_push
        RetouchTool.TWIRL_CCW -> R.string.retouch_tool_twirl_ccw
        RetouchTool.TWIRL_CW -> R.string.retouch_tool_twirl_cw
        RetouchTool.RESTORE -> R.string.retouch_tool_restore
    },
)

private fun RetouchTool.hint(): Int = when (this) {
    RetouchTool.SMOOTH -> R.string.retouch_hint_smooth
    RetouchTool.ACNE -> R.string.retouch_hint_acne
    RetouchTool.BLEMISH -> R.string.retouch_hint_blemish
    RetouchTool.WRINKLE -> R.string.retouch_hint_wrinkle
    RetouchTool.TEETH -> R.string.retouch_hint_teeth
    RetouchTool.EYES -> R.string.retouch_hint_eyes
    RetouchTool.FACE -> R.string.retouch_hint_face
    RetouchTool.CLONE -> R.string.retouch_hint_clone
    RetouchTool.HEAL -> R.string.retouch_hint_heal
    RetouchTool.ERASER -> R.string.retouch_hint_eraser
    RetouchTool.DODGE -> R.string.retouch_hint_dodge
    RetouchTool.BURN -> R.string.retouch_hint_burn
    RetouchTool.LIP_TINT -> R.string.retouch_hint_lip_tint
    RetouchTool.BLUSH -> R.string.retouch_hint_blush
    RetouchTool.SKIN_TONE -> R.string.retouch_hint_skin_tone
    RetouchTool.HAIR -> R.string.retouch_hint_hair
    RetouchTool.BRIGHTEN -> R.string.retouch_hint_brighten
    RetouchTool.HIDE_FACE -> R.string.retouch_hint_hide_face
    RetouchTool.SHRINK -> R.string.retouch_hint_shrink
    RetouchTool.GROW -> R.string.retouch_hint_grow
    RetouchTool.PUSH -> R.string.retouch_hint_push
    RetouchTool.TWIRL_CCW -> R.string.retouch_hint_twirl_ccw
    RetouchTool.TWIRL_CW -> R.string.retouch_hint_twirl_cw
    RetouchTool.RESTORE -> R.string.retouch_hint_restore
}

/** The message for [RetouchMessage], shown in a dialog by the editor. */
@Composable
fun RetouchMessage.text(): String = stringResource(
    when (this) {
        RetouchMessage.NoFaceFound -> R.string.retouch_no_face
        RetouchMessage.LimitReached -> R.string.retouch_limit
        RetouchMessage.SameSpot -> R.string.retouch_same_spot
        RetouchMessage.OutOfMemory -> R.string.retouch_out_of_memory
    },
)
